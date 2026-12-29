package app.hypou.account

/** Only a known shared draft phase can expose choices or the exact next operation. No UI
 * copy turns a pending/unknown write into a confirmed preference or silently retries it. */
internal class InterestSettingsPresentation(val showChoices:Boolean,val editEnabled:Boolean,
    val retryLoad:Boolean,val submitLabel:String?,val submitEnabled:Boolean)
internal fun interestSettingsPresentation(draft:InterestDraft?,busy:Boolean):InterestSettingsPresentation {
    val phase=draft?.phase
    val show=phase in setOf("CLEAN","DIRTY","VERIFY")
    val editable=phase in setOf("CLEAN","DIRTY")
    val label=when(phase){"DIRTY"->"Salvar interesses";"VERIFY"->"Verificar seleção";else->null}
    return InterestSettingsPresentation(show,editable&&!busy,phase=="LOAD"&&!busy,label,label!=null&&!busy)
}
