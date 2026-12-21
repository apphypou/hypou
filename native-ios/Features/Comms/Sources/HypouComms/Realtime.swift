import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

enum RealtimeInvalidations {
    static func stream(service: SupabaseChatService, scope: ChatRealtimeScope) -> AsyncStream<Void> {
        AsyncStream(bufferingPolicy: .bufferingNewest(1)) { events in
            let task = Task {
                defer { events.finish() }
                var delay: UInt64 = 1
                while !Task.isCancelled {
                    do { try await listen(service, scope, events) }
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
    static func listen(_ service: SupabaseChatService, _ scope: ChatRealtimeScope, _ events: AsyncStream<Void>.Continuation) async throws {
        var c = URLComponents(url: service.base.appendingPathComponent("realtime/v1/websocket"), resolvingAgainstBaseURL: false)!
        c.scheme = "wss"; c.queryItems = [.init(name:"apikey", value:service.key), .init(name:"vsn", value:"1.0.0")]
        guard let url = c.url else { throw CommsError.invalidConfiguration }
        let initialToken = try await service.token(), topic = scope.topic
        let ws = service.session.webSocketTask(with: url)
        try await withTaskCancellationHandler {
            ws.resume(); defer { ws.cancel(with: .goingAway, reason: nil) }
            func write(_ topic: String, _ event: String, _ ref: String, _ payload: [String: Any]) async throws {
                let data = try JSONSerialization.data(withJSONObject: ["topic":topic,"event":event,"ref":ref,"payload":payload])
                try await ws.send(.string(String(decoding: data, as: UTF8.self)))
            }
            try await write(topic, "phx_join", "1", ["access_token":initialToken,"config":["broadcast":["self":false,"ack":false],"presence":["key":""],"postgres_changes":scope.subscriptions]])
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
            var frames=ChatRealtimeFrames(scope)
            while !Task.isCancelled {
                let incoming = try await ws.receive()
                let bytes: Data
                switch incoming { case .string(let s): bytes = Data(s.utf8); case .data(let d): bytes = d; @unknown default: continue }
                switch frames.consume(bytes) {
                case .ignore:continue
                case .reconnect:throw CommsError.unavailable
                case .invalidated:
                    // A socket may briefly outlive the signed-in view. Do not notify a former
                    // member's UI even if the old server subscription still emits a final frame.
                    _ = try await service.token();try Task.checkCancellation();events.yield(())
                }
            }
        } onCancel: { ws.cancel(with: .goingAway, reason: nil) }
    }
}
