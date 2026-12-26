#if os(iOS)
import SwiftUI
import HypouShared
import HypouComms

/// A1 supplies an account-scoped source of *invalidations*, never raw caller/room data from a push.
/// The initializer performs no network/SDK work. A nil config leaves calling disabled.
@MainActor public struct CommsCallConfiguration {
    let account:UUID, signal:CallSignaling
    let supportsVideo:Bool
    let foreground:()->Bool
    let makeRoom:()throws->any IOSRoomPort, checkMember:()async throws->Void, changes:(UUID)->AsyncStream<Void>
    public init(account:UUID,signal:CallSignaling,makeRoom:@escaping()throws->any IOSRoomPort,
                checkMember:@escaping()async throws->Void,changes:@escaping(UUID)->AsyncStream<Void>,supportsVideo:Bool=false,foreground:@escaping()->Bool={false}) {
        self.account=account;self.signal=signal;self.foreground=foreground;self.supportsVideo=supportsVideo;self.makeRoom=makeRoom;self.checkMember=checkMember;self.changes=changes
    }
}
@MainActor final class IOSCallScreenModel:ObservableObject {
    @Published var showing=false
    @Published private(set) var panel=CallPanelSnapshot(title:"Chamada",detail:"")
    let config:CommsCallConfiguration?
    var available:Bool {config != nil}
    var videoAvailable:Bool {config?.supportsVideo == true}
    private var epoch=UUID(), flow:NativeCallFlow?, room:(any IOSRoomPort)?
    private var timer:Task<Void,Never>?, observation:Task<Void,Never>?, pending:CallMutation?, occupied=false
    private var mediaAllowed=false
    private var connecting=false,busy=false,notice="",video=false,joined=false
    init(_ config:CommsCallConfiguration?){self.config=config}
    private var now:Int64 {Int64(ProcessInfo.processInfo.systemUptime*1000)}
    private func valid(_ token:UUID) async throws {
        guard let config, token==epoch else{throw CancellationError()};try await config.checkMember()
        try Task.checkCancellation();guard token==epoch else{throw CancellationError()}
    }
    // Membership checks can suspend. The local capture barrier must survive those suspensions and
    // cannot reopen on foreground: only a new explicit call creates a fresh media lifetime.
    private func mediaCurrent(_ token:UUID) async throws {
        guard mediaAllowed, config?.foreground() == true else{throw CancellationError()}
        try await valid(token)
        guard mediaAllowed, config?.foreground() == true else{throw CancellationError()}
    }
    private func revokeMedia() {mediaAllowed=false;localAccepted=false}
    private func open(video:Bool)->UUID? {
        guard available,config?.foreground() == true,!occupied else{return nil};occupied=true;epoch=UUID();busy=true;notice="";pending=nil;joined=false
        mediaAllowed=true;self.video=video;showing=true;paint();return epoch
    }
    func begin(thread:UUID,video:Bool) async {
        guard !video || videoAvailable,let c=config,let stamp=open(video:video) else{return}
        do {
            let r=try c.makeRoom();room=r
            // No remote ring on a denied microphone/camera prompt.
            try await mediaCurrent(stamp);try await r.authorize(video:video);try await mediaCurrent(stamp)
            let t=try await c.signal.start(conversation:thread.uuidString.lowercased(),kind:video ? .video:.audio)
            try await valid(stamp)
            install(NativeCallRow(call:t.call,status:.ringing),stamp:stamp)
            busy=false;paint();try await connect(t,stamp:stamp)
        }catch{if epoch==stamp{notice=flow==nil ? "Não foi possível iniciar. Confira a permissão e a conversa antes de tentar de novo.":"Mídia indisponível. Você pode encerrar a chamada."}}
        if epoch==stamp{busy=false;paint()}
    }
    func incoming(id:UUID) async {
        guard let c=config,let stamp=open(video:false) else{return}
        do {
            try await valid(stamp);let row=try await c.signal.fetch(id:id.uuidString.lowercased());try await valid(stamp)
            guard row.status == .ringing, row.call.callee.caseInsensitiveCompare(c.account.uuidString) == .orderedSame else {detach();return}
            video=row.call.kind == .video;room=try c.makeRoom();install(row,stamp:stamp)
        }catch{if epoch==stamp{detach()};return}
        if epoch==stamp{busy=false;paint()}
    }
    private func install(_ row:NativeCallRow, stamp:UUID) {
        guard let c=config, let id=UUID(uuidString:row.call.id) else{return}
        flow=NativeCallFlow(owner:c.account.uuidString.lowercased(),initial:row,nowMs:now)
        observation=Task{[weak self] in
            for await _ in c.changes(id) {guard !Task.isCancelled,let self,self.epoch==stamp else{return};await self.refresh()}
        }
        timer=Task{[weak self] in
            while !Task.isCancelled{
                do{try await Task.sleep(nanoseconds:500_000_000)}catch{return}
                guard let self,self.epoch==stamp else{return}
                if !self.busy,let m=self.flow?.timeout(nowMs:self.now){await self.write(m)}
            }
        }
        paint()
    }
    private func connect(_ ticket:NativeRoomTicket,stamp:UUID) async throws {
        guard let r=room,let f=flow,!connecting,!joined else{return}
        func roomCurrent() async throws {
            try await mediaCurrent(stamp)
            guard f.phase != .finished && f.phase != .detached else{throw CancellationError()}
        }
        try await roomCurrent();connecting=true;defer{if epoch==stamp{connecting=false}}
        do{
            try await r.connect(endpoint:ticket.endpoint,token:ticket.token,video:video,requireCurrent:{try await roomCurrent()}){[weak self] event in
                guard let self,self.epoch==stamp else{return};self.event(event,f)
            }
            try await roomCurrent();joined=true
        }catch{await r.close();throw error}
    }
    private func event(_ event:IOSRoomEvent,_ f:NativeCallFlow) {
        switch event {
        case .peerArrived(let id): _=f.peerJoined(session:f.call.id,peer:id)
        case .videoChanged:break
        case .reconnecting:f.reconnecting()
        case .peerLeft(let id):if id.caseInsensitiveCompare(f.isCaller ? f.call.callee:f.call.caller) == .orderedSame {queueEnd(f)}
        case .disconnected:if f.phase != .finished && f.phase != .detached {notice="Conexão de mídia encerrada.";queueEnd(f)}
        }
        paint()
    }
    private func queueEnd(_ source:NativeCallFlow) {
        let stamp=epoch
        Task{[weak self] in
            guard let self,self.epoch==stamp,let active=self.flow,
                  let command=active.hangUpFor(source:source) else{return}
            await self.write(command)
        }
    }
    func accept() async {
        guard !busy,!video || videoAvailable,let r=room,let f=flow else{return};let stamp=epoch
        busy=true;paint()
        do{
            try await mediaCurrent(stamp);try await r.authorize(video:video);try await mediaCurrent(stamp)
            if let cmd=f.accept(){localAccepted=true;await write(cmd)}
        }catch{if epoch==stamp{notice="Permita o microfone e, para vídeo, a câmera antes de atender."}}
        if epoch==stamp {busy=false;paint()}
    }
    func decline() async {guard !busy,let m=flow?.decline() else{return};await write(m)}
    func end() async {guard let m=flow?.hangUp() else{return};await write(m)}
    private func write(_ m:CallMutation) async {
        guard let c=config,let f=flow,f.ownsPending(command:m) else{return};let stamp=epoch;busy=true;pending=m;paint()
        // Immediately stop local capture on an explicit end; HTTP uncertainty never keeps a mic open.
        if m.desired != .accepted {revokeMedia();await room?.close()}
        do {
            try await valid(stamp)
            guard self.flow === f, f.ownsPending(command:m) else{throw CancellationError()}
            let r=try await c.signal.apply(command:m);try await valid(stamp)
            guard self.flow === f else{return}
            _=f.reconcile(command:m,row:r,nowMs:now);pending=nil;notice=""
            await applyState(r,stamp:stamp)
        }catch{if epoch==stamp && f.phase != .finished{notice="Estado ainda não confirmado. Verifique antes de repetir."}}
        if epoch==stamp{busy=false;paint()}
    }
    func refresh() async {
        guard let f=flow,let c=config else{return};let stamp=epoch
        do{
            try await valid(stamp);let r=try await c.signal.fetch(id:f.call.id);try await valid(stamp)
            if let m=pending, !busy {_=f.reconcile(command:m,row:r,nowMs:now);pending=nil}
            else{_=f.received(row:r,nowMs:now)}
            notice="";await applyState(r,stamp:stamp)
        }catch{if epoch==stamp{notice="Não foi possível verificar a chamada."}}
        if epoch==stamp{paint()}
    }
    private func applyState(_ row:NativeCallRow,stamp:UUID) async {
        guard let f=flow,let c=config else{return}
        if f.phase == .finished {revokeMedia();timer?.cancel();observation?.cancel();pending=nil;await room?.close();return}
        // Only connect callee after explicit local acceptance/permission, not from remote status alone.
        if !mediaAllowed, f.phase == .accepted, pending == nil, let command=f.hangUp(){await write(command);return}
        if !f.isCaller, f.phase == .accepted, mediaAllowed, localAccepted, !connecting, !joined {
            do {let t=try await c.signal.joinAccepted(row:row);try await valid(stamp);try await connect(t,stamp:stamp)}
            catch {if epoch==stamp{notice="Não foi possível conectar a mídia. Você pode encerrar."}}
        }
    }
    var videoView:AnyView? {
        guard video, let f=flow, f.phase == .connected || f.phase == .reconnecting, let provider=room as? any IOSRoomVideo else{return nil}
        return provider.remoteVideo(peer:f.isCaller ? f.call.callee:f.call.caller)
    }
    func background() {
        guard occupied else{return}
        // No background-call entitlement is assumed. Stop capture synchronously from app perspective;
        // an authorized conditional end can proceed without keeping the room alive.
        revokeMedia();let old=room;Task{await old?.close()}
        if let f=flow,let command=f.hangUp(){Task{await write(command)}}
        else if flow==nil {detach()}
    }
    private(set) var micOn=true,cameraOn=true
    func toggle(_ camera:Bool) async {
        guard !busy,let r=room,let f=flow,f.phase == .connected,(!camera || video) else{return}
        let stamp=epoch;busy=true;paint()
        func trackCurrent() async throws {
            try await mediaCurrent(stamp)
            guard self.flow === f, f.phase == .connected else{throw CancellationError()}
        }
        do{
            try await trackCurrent()
            if camera {let enabled = !cameraOn;try await r.setCamera(enabled,requireCurrent:{try await trackCurrent()});try await trackCurrent();cameraOn=enabled}
            else {let enabled = !micOn;try await r.setMicrophone(enabled,requireCurrent:{try await trackCurrent()});try await trackCurrent();micOn=enabled}
        }catch{if epoch==stamp{notice="Não foi possível alterar a mídia."}}
        if epoch==stamp{busy=false;paint()}
    }
    private var localAccepted=false
    func detach() {
        revokeMedia();epoch=UUID();timer?.cancel();observation?.cancel();timer=nil;observation=nil;flow?.logout();flow=nil
        let old=room;room=nil;Task{await old?.close()};occupied=false;connecting=false;joined=false
        busy=false;localAccepted=false;micOn=true;cameraOn=true;pending=nil;showing=false
    }
    private func paint() {
        var p=CallPanelSnapshot(title:"Preparando chamada",detail:notice.isEmpty ? "Aguarde a confirmação.":notice,video:video)
        p.busy=busy
        guard let f=flow else {p.allowClose = !busy;panel=p;return}
        switch f.phase {
        case .ringing:p.title=f.isCaller ? "Chamando…":"Chamada recebida";p.allowAccept = !f.isCaller && (!video || videoAvailable);p.allowDecline = !f.isCaller;p.allowEnd=f.isCaller
        case .accepted:p.title="Aguardando conexão";p.allowEnd=true
        case .connected:p.title="Em chamada";p.allowEnd=true;p.micLabel=micOn ? "Silenciar":"Ativar microfone";if video{p.cameraLabel=cameraOn ? "Desligar câmera":"Ligar câmera"}
        case .reconnecting:p.title="Reconectando…";p.allowEnd=true
        case .finished:p.title=f.finalStatus == .missed ? "Chamada perdida":(f.finalStatus == .declined ? "Chamada recusada":"Chamada encerrada");p.allowClose=true
        default:p.title="Chamada encerrada";p.allowClose=true
        }
        if f.phase == .ringing && video && !videoAvailable {p.detail="Vídeo indisponível nesta versão."}
        else if notice.isEmpty{p.detail=video ? "Chamada de vídeo":"Chamada de voz"}
        if pending != nil {p.allowAccept=false;p.allowDecline=false;p.allowEnd=false;p.allowVerify=true}
        panel=p
    }
}
#endif
