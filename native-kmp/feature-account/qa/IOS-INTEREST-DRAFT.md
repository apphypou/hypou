# Recovering an unsaved interests selection (iOS)

The settings view owns an immutable KMP draft for one account and one sheet. Nothing is persisted. Closing the sheet or replacing its owner starts a fresh load. Under the original React baseline (Configuracoes.tsx, 839519f7) the categories draft remains available on a save error.

**Before:** pinned e860a174 source + a local JVM probe reproducing the SwiftUI assignment `selected=Set(r.interests)`. Failed write and failed readback: result not ready; selection unexpectedly empty after one write. The new negative assertion expected [Livros, Moda] and failed; 23 unrelated settings cases passed. This is not a run of SwiftUI itself.

**After:** Kotlin 2.2.20/JUnit 4.13.2, five account suites, **66/66**. After an uncertain receipt, a separate explicit “Verificar salvamento” only reads. If saved, it acknowledges the same set, no new write; if different, it preserves the proposed set, unlocks editing, and only a subsequent explicit Save can issue another POST after fresh preflight. Interrupted verification retains both choices, and verification cannot edit the set. A stale draft from account A cannot make a write or expose its selected values under B; opening B starts clean. No credentials, backend writes, Actions or device tests. Linking and foreground interaction still require the Apple staging gate.
