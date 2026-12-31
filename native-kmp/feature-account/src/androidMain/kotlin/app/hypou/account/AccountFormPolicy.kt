package app.hypou.account

/** Android presentation only. Session/ownership/receipt checks still belong to the shared controller. */
internal fun AccountSnapshot.hostOwner(): String? =
    profile?.takeIf { it.onboarded && it.userId == userId }?.userId

/** Keep too-long pastes invalid rather than silently submitting the wrong six digits. */
internal fun normalizedOtp(text: String) = text.filterNot { it.isWhitespace() || it == '-' }
internal fun AccountPage.canSubmit(f: AccountFields): Boolean = when (this) {
    AccountPage.LOGIN -> f.email.isNotBlank() && f.password.isNotEmpty()
    AccountPage.REGISTER -> f.email.isNotBlank() && f.password.isNotEmpty() && f.password == f.confirm && f.accepted
    AccountPage.SIGNUP_CODE, AccountPage.RECOVERY_CODE -> f.code.length == 6 && f.code.all { it in '0'..'9' }
    AccountPage.RECOVER -> f.email.isNotBlank()
    AccountPage.RESET_PASSWORD, AccountPage.CHANGE_PASSWORD -> f.password.isNotEmpty() && f.password == f.confirm
    AccountPage.EDIT_PROFILE -> f.name.trim().length in 1..80 && f.bio.length <= 500
    AccountPage.INTERESTS -> f.interests.isNotEmpty()
    AccountPage.DELETE_CONFIRM -> f.accepted
    AccountPage.LOAD_PROFILE -> true
    AccountPage.HOME -> false
}

internal fun AccountPage.submitLabel() = when (this) {
    AccountPage.LOGIN -> "Entrar"
    AccountPage.REGISTER -> "Criar conta"
    AccountPage.SIGNUP_CODE, AccountPage.RECOVERY_CODE -> "Confirmar"
    AccountPage.RECOVER -> "Enviar código"
    AccountPage.RESET_PASSWORD, AccountPage.CHANGE_PASSWORD -> "Salvar nova senha"
    AccountPage.LOAD_PROFILE -> "Tentar novamente"
    AccountPage.EDIT_PROFILE -> "Salvar perfil"
    AccountPage.INTERESTS -> "Salvar interesses"
    AccountPage.DELETE_CONFIRM -> "Excluir minha conta"
    AccountPage.HOME -> ""
}

/** UI actor only. Captured account-action authority cannot rearm after pause→resume or
 * removal of the exact confirmation form, even for the same owner. */
internal class AndroidAccountActionFormLease {
    private var generation:Any?=Any()
    fun capture():Any?=generation
    fun current(ticket:Any?)=ticket!=null && generation===ticket
    fun advance(){if(generation!=null)generation=Any()}
    fun retire(){generation=null}
}
