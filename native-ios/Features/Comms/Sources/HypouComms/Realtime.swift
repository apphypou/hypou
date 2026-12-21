import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

enum RealtimeInvalidations {
    static func stream(service: SupabaseChatService, conversation: UUID) -> AsyncStream<Void> {
        AsyncStream(bufferingPolicy: .bufferingNewest(1)) { events in
            let task = Task {
                defer { events.finish() }
                var delay: UInt64 = 1
                while !Task.isCancelled {
                    do { try await listen(service, conversation, events) }
                    catch CommsError.unauthenticated { break }
                    catch { /* A reconnect always invalidates the canonical page. */ }
                    if Task.isCancelled { break }
                    do { try await Task.sleep(nanoseconds: delay * 1_000_000_000) } catch { break }
                    delay = min(16, delay * 2)
                }
            }
            events.onTermination = { _ in task.cancel() }
        }
    }
    static func listen(_ service: SupabaseChatService, _ id: UUID, _ events: AsyncStream<Void>.Continuation) async throws {
        var c = URLComponents(url: service.base.appendingPathComponent("realtime/v1/websocket"), resolvingAgainstBaseURL: false)!
        c.scheme = "wss"; c.queryItems = [.init(name:"apikey", value:service.key), .init(name:"vsn", value:"1.0.0")]
        guard let url = c.url else { throw CommsError.invalidConfiguration }
        let initialToken = try await service.token(), topic = "realtime:messages:" + id.uuidString
        let ws = service.session.webSocketTask(with: url)
        try await withTaskCancellationHandler {
            ws.resume(); defer { ws.cancel(with: .goingAway, reason: nil) }
            func write(_ topic: String, _ event: String, _ ref: String, _ payload: [String: Any]) async throws {
                let data = try JSONSerialization.data(withJSONObject: ["topic":topic,"event":event,"ref":ref,"payload":payload])
                try await ws.send(.string(String(decoding: data, as: UTF8.self)))
            }
            try await write(topic, "phx_join", "1", ["access_token":initialToken,"config":["broadcast":["self":false,"ack":false],"presence":["key":""],"postgres_changes":[["event":"*","schema":"public","table":"messages","filter":"conversation_id=eq." + id.uuidString]]]])
            let heartbeat = Task {
                var ref = 2
                do {
                    var token = initialToken
                    while !Task.isCancelled {
                        try await Task.sleep(nanoseconds: 20_000_000_000)
                        let current = try await service.token()
                        if current != token { try await write(topic, "access_token", String(ref), ["access_token":current]); token = current; ref += 1 }
                        try await write("phoenix", "heartbeat", String(ref), [:]); ref += 1
                    }
                } catch { ws.cancel(with: .goingAway, reason: nil) }
            }
            defer { heartbeat.cancel() }
            while !Task.isCancelled {
                let incoming = try await ws.receive()
                let bytes: Data
                switch incoming { case .string(let s): bytes = Data(s.utf8); case .data(let d): bytes = d; @unknown default: continue }
                guard let frame = try JSONSerialization.jsonObject(with: bytes) as? [String: Any],
                      frame["topic"] as? String == topic, let event = frame["event"] as? String else { continue }
                if event == "phx_reply", frame["ref"] as? String == "1" {
                    guard (frame["payload"] as? [String: Any])?["status"] as? String == "ok" else { throw CommsError.unavailable }
                    events.yield(())
                } else if event == "postgres_changes" { events.yield(()) }
                else if event == "phx_close" || event == "phx_error" { throw CommsError.unavailable }
            }
        } onCancel: { ws.cancel(with: .goingAway, reason: nil) }
    }
}
