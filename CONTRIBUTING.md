# Contributing to RupeeLedger

Thank you for helping improve **RupeeLedger**!

## Core Engineering Invariants
1. **No `Float` or `Double` in Financial Logic:** Every monetary calculation in `domain/`, `data/`, `security/`, and `backup/` must use `Long` paise (and `Int` basis points for percentages).
2. **Strict Stream Isolation:** Keep Expenses (`mySharePaise`), People IOUs (`ledger_entries`), and Money Received (`money_received`) strictly separate.
3. **100% Offline Privacy:** Do not add internet permissions, remote telemetry SDKs, or external analytics.
4. **Accessibility & Touch Targets:** Maintain a minimum `48.dp` touch target (`Modifier.minimumInteractiveComponentSize()`) and `contentDescription` on all interactive controls.
5. **Material 3 & Theme Tokens:** Always pull colors and typography from `MaterialTheme.colorScheme` and `LocalLedgerColors`.

## Submitting Changes
1. Run the pure-JVM test suite (`./gradlew :app:testDebugUnitTest --tests ...`) and `./gradlew :app:assembleDebug`.
2. Add unit tests under `app/src/test/java/com/example/` for any new domain engine or calculation rule.
3. Open a Pull Request describing the user-facing improvement and verification steps.
