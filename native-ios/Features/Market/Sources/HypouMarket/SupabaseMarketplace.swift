import Foundation

/// A1 supplies an authenticated, origin-locked transport for the current account.
/// No token, production host, or current user is baked into this package.
public struct MarketRequest {
    public let method: String, path: String
    public let query: [URLQueryItem], headers: [String:String], body: Data?
}
public typealias MarketTransport = (MarketRequest) async throws -> Data
public actor SupabaseMarketplace: MarketplaceService {
    let user: UUID, origin: URL, send: MarketTransport
    public init(user: UUID, origin: URL, send: @escaping MarketTransport) throws {
        guard origin.scheme == "https", origin.host != nil, origin.user == nil, origin.password == nil, origin.query == nil, origin.fragment == nil, ["","/"].contains(origin.path) else { throw MarketError("Origem inválida.") }
        self.user=user; self.origin=origin; self.send=send
    }
    private func id(_ uuid: UUID) -> String { uuid.uuidString.lowercased() }
    private func call(_ method: String, _ path: String, _ q: [String:String] = [:], _ json: [String:Any]? = nil, _ headers: [String:String] = [:]) async throws -> Data {
        let body = try json.map { try JSONSerialization.data(withJSONObject: $0) }
        return try await send(.init(method: method, path: path, query: q.map { URLQueryItem(name:$0.key,value:$0.value) }, headers: ["Content-Type":"application/json"].merging(headers){_,b in b}, body: body))
    }
    private func rows(_ data: Data) throws -> [[String:Any]] {
        guard let values = try JSONSerialization.jsonObject(with: data) as? [[String:Any]] else { throw MarketError("Resposta de lista inválida.") }; return values
    }
    private func object(_ data: Data) throws -> [String:Any] {
        guard let value = try JSONSerialization.jsonObject(with: data) as? [String:Any] else { throw MarketError("Resposta inválida.") }; return value
    }
    private let items = "rest/v1/items", matches = "rest/v1/matches", images = "rest/v1/item_images"
    public func wishes() async throws -> [TradeWish] {
        let data=try await call("GET","rest/v1/wishlist_items",["select":"id,name,details,updated_at","user_id":"eq."+id(user),"order":"created_at.desc,id.desc"])
        return try rows(data).map { r in
            guard let s=r["id"] as? String, let uid=UUID(uuidString:s), let name=r["name"] as? String, let version=r["updated_at"] as? String else { throw MarketError("Desejo inválido.") }
            var w=TradeWish(); w.id=uid; w.name=name; w.version=version; w.details=r["details"] as? String ?? ""; return w
        }
    }
    public func saveWish(_ wish: TradeWish) async throws {
        try wish.validate(); let name=wish.name.trimmingCharacters(in:.whitespacesAndNewlines), detail=wish.details.trimmingCharacters(in:.whitespacesAndNewlines)
        var q: [String:String] = [:], body: [String:Any]=["name":name,"details":detail.isEmpty ? NSNull() as Any : detail as Any]
        if let version=wish.version { q=["id":"eq."+id(wish.id),"user_id":"eq."+id(user),"updated_at":"eq."+version] }
        else { body["id"]=id(wish.id); body["user_id"]=id(user) }
        do {
            let data=try await call(wish.version == nil ? "POST":"PATCH","rest/v1/wishlist_items",q,body,["Prefer":"return=representation"])
            guard try rows(data).count==1 else { throw MarketError("Este desejo mudou. Recarregue antes de editar.") }
        } catch {
            let original=error
            guard let data=try? await call("GET","rest/v1/wishlist_items",["id":"eq."+id(wish.id),"user_id":"eq."+id(user),"select":"name,details"]),
                  let saved=try? rows(data).first, saved["name"] as? String==name, (saved["details"] as? String ?? "")==detail else { throw original }
        }
    }
    public func listings() async throws -> [ListingDraft] {
        let data = try await call("GET",items,["select":"id,name,category,condition,description,location,market_value,stock_quantity,margin_up,margin_down,item_images(id,image_url,position)","user_id":"eq."+id(user),"deleted_at":"is.null","status":"neq.deleted","order":"created_at.desc"])
        return try rows(data).map { r in
            guard let s=r["id"] as? String, let uid=UUID(uuidString:s), let name=r["name"] as? String, let cents=r["market_value"] as? Int else { throw MarketError("Anúncio inválido.") }
            var d=ListingDraft(); d.id=uid; d.isEdit=true; d.name=name; d.priceCents=cents
            d.category=r["category"] as? String ?? ""; d.description=r["description"] as? String ?? ""; d.location=r["location"] as? String ?? ""
            d.condition=ListingCondition(rawValue:r["condition"] as? String ?? "") ?? .used
            d.stock=r["stock_quantity"] as? Int ?? 1; d.marginUp=r["margin_up"] as? Int ?? 15; d.marginDown=r["margin_down"] as? Int ?? 10
            d.photos = try (r["item_images"] as? [[String:Any]] ?? []).sorted { ($0["position"] as? Int ?? 0) < ($1["position"] as? Int ?? 0) }.map { p in
                guard let s=p["id"] as? String, let pid=UUID(uuidString:s), let url=p["image_url"] as? String else { throw MarketError("Foto inválida.") }
                return .init(id:pid,remoteURL:url)
            }; return d
        }
    }
    public func trades() async throws -> [Trade] {
        let uid=id(user)
        let data = try await call("GET",matches,["select":"id,status,user_a_id,user_b_id,confirmed_by_a,confirmed_by_b,item_a:items!matches_item_a_id_fkey(name),item_b:items!matches_item_b_id_fkey(name)","or":"(user_a_id.eq."+uid+",user_b_id.eq."+uid+")","order":"created_at.desc,id.desc","limit":"30"])
        return try rows(data).map { r in
            guard let s=r["id"] as? String, let mid=UUID(uuidString:s), let status=r["status"] as? String,
                  let a=r["user_a_id"] as? String, let b=r["user_b_id"] as? String, a.lowercased()==uid || b.lowercased()==uid else { throw MarketError("Negociação inválida.") }
            let sideA=a.lowercased()==uid, mine=r[sideA ? "item_a":"item_b"] as? [String:Any], theirs=r[sideA ? "item_b":"item_a"] as? [String:Any]
            return Trade(id:mid,title:(mine?["name"] as? String ?? "Dinheiro")+" ↔ "+(theirs?["name"] as? String ?? "Dinheiro"),status:status,sideA:sideA,confirmedA:r["confirmed_by_a"] as? Bool ?? false,confirmedB:r["confirmed_by_b"] as? Bool ?? false)
        }
    }
    public func review(_ draft: ListingDraft) async throws -> PriceReview {
        try draft.validate()
        let data = try await call("POST","functions/v1/validate-item-price",[:],["name":draft.name,"category":draft.category,"condition":draft.condition.rawValue,"value_cents":draft.priceCents,"ai_consent_version":"2026-09-27"])
        let r = try object(data)
        guard r["unavailable"] as? Bool != true, let valid=r["valid"] as? Bool else { return .init(warning:"Não conseguimos validar o preço. Confirma o valor?") }
        return .init(warning:valid ? nil : (r["reason"] as? String ?? "Confirma o valor fora da faixa sugerida?"))
    }
    private func owned(_ draft: ListingDraft) -> [String:String] {
        ["id":"eq."+id(draft.id),"user_id":"eq."+id(user),"deleted_at":"is.null","status":"neq.deleted"]
    }
    public func save(_ draft: ListingDraft) async throws -> ListingResult {
        try draft.validate()
        var payload: [String:Any] = ["name":draft.name.trimmingCharacters(in:.whitespacesAndNewlines),"description":draft.description.trimmingCharacters(in:.whitespacesAndNewlines),"location":draft.location.trimmingCharacters(in:.whitespacesAndNewlines),"category":draft.category,"condition":draft.condition.rawValue,"stock_quantity":draft.stock,"market_value":draft.priceCents,"margin_up":draft.marginUp,"margin_down":draft.marginDown,"status":"pending_moderation"]
        let repr=["Prefer":"return=representation"]
        if !draft.isEdit {
            payload["id"]=id(draft.id); payload["user_id"]=id(user)
            do { _ = try await call("POST",items,[:],payload,repr) }
            catch {
                let original = error
                guard let data=try? await call("GET",items,owned(draft).merging(["select":"id"]){_,b in b}), let read=try? rows(data), read.count==1 else { throw original }
                // Stable client UUID permits a retry after a lost insert reply. Never assume a failed write was committed.
                payload.removeValue(forKey:"id"); payload.removeValue(forKey:"user_id")
                let updated=try await call("PATCH",items,owned(draft),payload,repr)
                guard try rows(updated).count==1 else { throw original }
            }
        } else {
            let changed = try await call("PATCH",items,owned(draft),payload,repr)
            guard try rows(changed).count==1 else { throw MarketError("Este anúncio não está mais disponível.") }
        }
        for (pos,photo) in draft.photos.enumerated() where photo.jpeg != nil { try await upload(photo, draft:draft, position:pos) }
        let d=try await call("POST","functions/v1/moderate-item",[:],["item_id":id(draft.id),"ai_consent_version":"2026-09-27"])
        let result=try object(d); guard let approved=result["approved"] as? Bool, let reason=result["reason"] as? String else { throw MarketError("Resposta de moderação inválida.") }
        if result["queued"] as? Bool==true { return .queued }; return approved ? .approved : .rejected(reason)
    }
    private func upload(_ photo: ListingPhoto, draft: ListingDraft, position: Int) async throws {
        guard let bytes = photo.jpeg else { return }
        let key = "item-images/"+id(user)+"/"+id(draft.id)+"/"+id(photo.id)+".jpg"
        let url = origin.appendingPathComponent("functions/v1/item-media/"+key).absoluteString
        let filter = ["item_id":"eq."+id(draft.id),"image_url":"eq."+url,"select":"id"]
        if try rows(await call("GET",images,filter)).count==1 { return }
        do {
            _ = try await send(.init(method:"POST",path:"storage/v1/object/"+key,query:[],headers:["Content-Type":"image/jpeg","x-upsert":"false"],body:bytes))
        } catch {
            let original = error
            // Only continue if Storage confirms that this draft's exact stable object already exists.
            guard (try? await call("GET","storage/v1/object/info/authenticated/"+key)) != nil else { throw original }
        }
        if draft.isEdit {
            _ = try await call("POST","rest/v1/rpc/append_item_image",[:],["p_item_id":id(draft.id),"p_image_url":url,"p_focal_x":50,"p_focal_y":50,"p_focal_scale":1])
        } else {
            _ = try await call("POST",images,[:],["item_id":id(draft.id),"image_url":url,"position":position,"focal_x":50,"focal_y":50,"focal_scale":1])
        }
    }
    public func offer(_ offer: MarketOffer) async throws -> UUID {
        let args: [String:Any] = ["p_request_id":id(offer.requestID),"p_my_item_ids":offer.lines.map { id($0.id) },"p_quantities":offer.lines.map(\.quantity),"p_their_item_id":id(offer.target),"p_cash_amount_cents":offer.cash]
        func receipt(_ data: Data) throws -> UUID {
            guard let uid=try? JSONDecoder().decode(UUID.self,from:data) else { throw MarketError("Proposta sem comprovante.") }; return uid
        }
        do { return try receipt(await call("POST","rest/v1/rpc/create_proposal_with_receipt",[:],args)) }
        catch {
            let original=error
            if let data=try? await call("POST","rest/v1/rpc/get_proposal_submission_receipt",[:],["p_request_id":id(offer.requestID)]), let found=try? receipt(data) { return found }
            throw original
        }
    }
    public func act(_ action: TradeAction, on trade: Trade) async throws {
        guard trade.actions.contains(action) else { throw MarketError("Esta ação não está disponível.") }
        let response=try await call("POST","rest/v1/rpc/"+action.rawValue,[:],["p_match_id":id(trade.id)])
        guard let result=try? JSONSerialization.jsonObject(with:response,options:.fragmentsAllowed), !(result is NSNull), !(result as? Bool == false) else { throw MarketError("A negociação não foi alterada.") }
    }
}
