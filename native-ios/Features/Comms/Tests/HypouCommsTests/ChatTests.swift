import XCTest
@testable import HypouComms
final class ChatTests: XCTestCase {
    func testValidationUsesScalarLimitWithoutStrippingInternalSpaces() throws {
        let c = UUID()
        XCTAssertThrowsError(try ChatDraft(conversation:c, text:" \n\u{200B}\u{FEFF}"))
        XCTAssertThrowsError(try ChatDraft(conversation:c, text:String(repeating:"é",count:4001)))
        XCTAssertEqual(try ChatDraft(conversation:c, text:" \nlívia  oi\n").content,"lívia  oi")
    }
    func testDuplicateRetryHasSingleReceiptAndNoCrossConversationWrites() async throws {
        let service = FixtureChatService()
        let list = await service.conversations(before:nil)
        let thread = try XCTUnwrap(list.first).id
        let draft = try ChatDraft(conversation:thread, text:"Oi")
        do { _ = try await service.send(draft); XCTFail("terms") } catch { XCTAssertEqual(error as? CommsError, .forbidden) }
        await service.acceptTerms()
        let a = try await service.send(draft), b = try await service.send(draft)
        XCTAssertEqual(a,b)
        let rows = try await service.messages(in:thread, before:nil)
        XCTAssertEqual(rows.count,1)
        let conflict = try ChatDraft(conversation:thread,text:"Mudou",requestID:draft.requestID)
        do { _ = try await service.send(conflict); XCTFail("conflict") } catch { XCTAssertEqual(error as? CommsError,.invalidReceipt) }
        do { _ = try await service.messages(in:UUID(),before:nil); XCTFail("scope") } catch { XCTAssertEqual(error as? CommsError,.forbidden) }
    }
    func testTimelineIgnoresForeignRowsAndAppliesDeletions() {
        let thread = UUID(), id = UUID()
        func row(_ id: UUID, _ c: UUID, _ t: String, _ deleted: String? = nil) -> ChatMessage {
            .init(id:id,conversation_id:c,sender_id:UUID(),content:"hidden after deletion",message_type:"text",created_at:t,deleted_at:deleted,request_id:nil)
        }
        var timeline = MessageTimeline()
        let a = row(id,thread,"2026-02-03T14:02:10.123001+00:00")
        let b = row(UUID(),thread,"2026-02-03T14:02:10.123002+00:00")
        timeline.merge([b,a,a,row(UUID(),UUID(),a.created_at)],conversation:thread)
        XCTAssertEqual(timeline.rows.map(\.id),[id,b.id])
        timeline.merge([row(id,thread,a.created_at,"now")],conversation:thread)
        XCTAssertEqual(timeline.rows.first?.displayText,"Mensagem excluída")
    }
    func testNotificationRequiresTrustedKindAndUUID() {
        let id = UUID()
        for kind in ["message","call","missed_call"] { XCTAssertEqual(ChatNotification.conversation(type:kind,data:["conversation_id":id.uuidString]),id) }
        XCTAssertNil(ChatNotification.conversation(type:"proposal",data:["conversation_id":id.uuidString]))
        XCTAssertNil(ChatNotification.conversation(type:"message",data:["conversation_id":"https://example.invalid"]))
    }
}
