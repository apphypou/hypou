# iOS settings: privacy of blocked people

Source: Configuracoes.tsx at 839519f793dbe1bbe12760b76f4c18b2fba9138f, blocked query is enabled only when the user's blocked dialog is open. At parent 3d1c4e1, iOS opened the full settings bridge, loading blocked identities after the interests result. A failing interests request hid the list, and unrelated changes refetched it.

The iOS panel now opens a separate native list on explicit navigation. Its state clears on exit and ignores stale completions. Saving or checking categories and updating an avatar do not read blocked names. Unblocking confirms the target's absence on a scoped re-read; a retry after ambiguous readback can refresh the list but does not automatically replay the delete. Android code and the original aggregate interface are unchanged.

Offline proof: Kotlin 2.2.20 with JUnit 4.13.2 ran AccountHttpTest, AccountTest, AccountOtpOwnerTest, AccountWorkflowIsolationTest and SettingsLinksTest: 64/64. The two new tests assert the precise remote path sequence for interest reads and writes, a mismatched stored selection, blocked-list recovery after categories fail, target remaining after nominal successful deletion, and zero requests from a stale identity. No production call or mutation, no real credentials, and no UI or Xcode build claimed.
