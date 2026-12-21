import Foundation

/// UI lifetime is narrower than sign-in lifetime: cancel a new media side effect if someone
/// leaves the screen during upload, or leaves and returns to the same conversation UUID.
@MainActor public final class IOSChatPresentation {
    public struct Ticket: Equatable, Sendable {
        fileprivate let epoch: UUID
        public let conversation: UUID
    }
    private var epoch = UUID(), thread: UUID?, visible = true
    public init() {}
    public func open(_ thread: UUID?) { self.thread = thread; epoch = UUID() }
    public func setVisible(_ value: Bool) {
        guard visible != value else { return }
        visible = value; epoch = UUID()
    }
    public func ticket(for thread: UUID) -> Ticket? {
        guard visible, self.thread == thread else { return nil }
        return Ticket(epoch: epoch, conversation: thread)
    }
    public func allows(_ ticket: Ticket) -> Bool {
        visible && ticket.epoch == epoch && ticket.conversation == thread
    }
    /// A successful transport reply is not carte blanche to empty a composer. The KMP reducer
    /// may already have accepted this request through realtime and the user typed a new draft.
    public static func resolvesComposer(request: String, pendingBeforeMerge: String?, pendingAfterMerge: String?) -> Bool {
        guard let pendingBeforeMerge else { return false }
        return pendingBeforeMerge.caseInsensitiveCompare(request) == .orderedSame && pendingAfterMerge == nil
    }
}
