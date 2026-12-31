package app.hypou.account

/** A transport failure can permit local-only sign-out, never a remote success claim. */
internal enum class AndroidLogoutRemote { GLOBAL_CONFIRMED, RETRYABLE_TRANSPORT_BEFORE_RESPONSE_OBSERVED, UNCONFIRMED }
internal enum class AndroidLogoutReceipt { GLOBAL_CONFIRMED, LOCAL_ONLY }
internal const val ANDROID_LOGOUT_LOCAL_ONLY="Sessão encerrada neste aparelho. Não foi possível confirmar a saída nos outros dispositivos."
internal const val ANDROID_LOGOUT_GLOBAL="Sessão encerrada."
internal fun androidLogoutConfirmation(receipt:AndroidLogoutReceipt)=when(receipt){
    AndroidLogoutReceipt.GLOBAL_CONFIRMED->ANDROID_LOGOUT_GLOBAL
    AndroidLogoutReceipt.LOCAL_ONLY->ANDROID_LOGOUT_LOCAL_ONLY
}
