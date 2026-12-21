import Foundation

/// Mirrors the contact routes actually shipped in the source snapshot. It is not a ticket API.
public enum HypouSupportContact:String,CaseIterable,Identifiable,Sendable {
    case general,privacy,account
    public var id:String{rawValue}
    public static let address="hypouapp@gmail.com"
    public var title:String{switch self{case .general:return "Dúvidas e suporte";case .privacy:return "Privacidade e dados";case .account:return "Exclusão de conta ou dados"}}
    public var guidance:String{switch self{
    case .general:return "O atendimento do Hypou é por e-mail. Você pode revisar a mensagem antes de enviá-la."
    case .privacy:return "Para questões sobre seus dados pessoais, entre em contato com o encarregado de proteção de dados do Hypou."
    case .account:return "Use o e-mail cadastrado e informe se quer excluir a conta inteira ou apenas dados específicos. Se usou o e-mail privado da Apple ou perdeu o acesso, informe isso para confirmar a titularidade. Nunca envie senha, código de acesso ou documento por iniciativa própria."
    }}
    public var mailURL:URL {
        var c=URLComponents();c.scheme="mailto";c.path=Self.address
        // The only prefilled subject in the legacy contact links. No device ID, account,
        // message body, attachments or implicit recipients are ever added.
        if self == .account {c.queryItems=[URLQueryItem(name:"subject",value:"Solicitação de exclusão - Hypou")]}
        return c.url!
    }
}
public enum ChatReportReceipt:Equatable,Sendable {case matching,none,different}
public enum ChatReportIssue:Error,Equatable,Sendable {case differentPending,uncertain}
/// A receipt lookup is read-only, even for a POST whose response never reached the client.
public protocol ChatReportReconciliation:ChatAdministrationTransport {
    func checkReport(_ thread:UUID,reason:String,description:String) async throws ->ChatReportReceipt
}
/// One modal owns one explicit submission. Verification never transitions back to a write action.
/// A new report always requires closing and deliberately starting a new form.
public struct ChatReportProgress:Equatable,Sendable {
    public enum Stage:Equatable,Sendable {case editing,writing,uncertain,checking,different,missing,denied,accepted}
    public private(set) var stage:Stage = .editing
    public init(){}
    public mutating func beginWrite()->Bool{guard stage == .editing else{return false};stage = .writing;return true}
    public mutating func beginCheck()->Bool{guard stage == .uncertain || stage == .missing else{return false};stage = .checking;return true}
    public mutating func resolve(_ receipt:ChatReportReceipt){
        guard stage == .writing || stage == .checking else{return}
        switch receipt{case .matching:stage = .accepted;case .different:stage = .different;case .none:stage = .missing}
    }
    public mutating func deny(){guard stage == .writing || stage == .checking else{return};stage = .denied}
    public mutating func unknown(){guard stage == .writing || stage == .checking else{return};stage = .uncertain}
    public var feedback:String{switch stage {
    case .editing:return "";case .writing:return "Enviando denúncia…";case .checking:return "Verificando o envio…"
    case .uncertain:return "O envio não foi confirmado. Verificar consulta a denúncia sem reenviá-la."
    case .different:return "Já existe uma denúncia em análise para este usuário. Os novos detalhes não foram enviados."
    case .missing:return "Nenhuma denúncia pendente foi encontrada. Esta verificação não envia uma nova denúncia."
    case .denied:return "Você não tem acesso a esta ação.";case .accepted:return "Denúncia enviada para análise."
    }}
}
