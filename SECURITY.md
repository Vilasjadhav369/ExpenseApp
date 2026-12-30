# Security Policy

## Local-First Threat Model
RupeeLedger keeps 100% of user financial data strictly on the device:

1. **Zero Network Footprint:** No `INTERNET` or `ACCESS_NETWORK_STATE` permission is declared in `AndroidManifest.xml`, and `android:allowBackup="false"` disables OS cloud backup.
2. **Database at Rest (Important Limitation):** The local Room database (`rupee_ledger.db`) is **not encrypted at rest** (no SQLCipher). Android app sandboxing protects data from other normal apps; the PIN/biometric lock provides **casual in-app access protection** rather than cryptographic defense against a rooted device or physical disk extraction.
3. **Screen & Notification Privacy:**
   - `FLAG_SECURE` defaults **ON** in all builds (including debug) to block screenshots and recents previews.
   - Recurring reminder notifications hide amounts and rule titles on the lock screen by default (`VISIBILITY_PRIVATE`, toggleable in Settings).
4. **Exact Integer Arithmetic:** Financial values use `Long` paise and integer basis points (`0..10000`) exclusively across domain, persistence, security, and backup layers.
5. **PIN, Recovery & Vault Protection:**
   - 4–6 digit PINs and 12-character one-time recovery codes (`RL-XXXX-XXXX-XXXX`) are hashed using `PBKDF2WithHmacSHA256` (120,000 iterations, 16-byte random salt) and verified in constant time.
   - Stored in `EncryptedSharedPreferences` backed by Android Keystore (`AES256-GCM` MasterKey).
   - If the encrypted vault fails to open, RupeeLedger **never** silently wipes the vault or falls back to plaintext storage; it enters a degraded read-only warning state requiring explicit user action to reset.
   - Brute-force protection enforces escalating lockouts after 5 consecutive failed attempts (`30s -> 60s -> 120s -> 300s`) for **both** PIN and recovery-code verification.
   - Copying a recovery code marks the clip sensitive (`EXTRA_IS_SENSITIVE`) and automatically clears the clipboard after 60 seconds.
6. **Encrypted Backups (`.rlbak`):**
   - New exports use **format v2**: compact Base64 encoding, `AES/GCM/NoPadding` (256-bit key derived via `PBKDF2WithHmacSHA256`, 120,000 iterations, 16-byte salt, 12-byte IV, 128-bit GCM auth tag).
   - New export and auto-backup passphrases require at least **10 characters**; legacy v1 hex backups (`6+` characters) remain readable on import.
   - Decrypt enforces bounded KDF iterations (`10,000..600,000`) and validates algorithm/KDF identifiers to prevent DoS or parameter downgrade.
   - Imports are two-step: semantic validation (`BackupValidator`) checks schema version, ID/name/budget uniqueness, foreign keys, amounts, and enums before showing a summary confirmation dialog, saving a pre-import snapshot, and offering one-tap Undo restore.
   - Weekly auto-backups prune old snapshots keeping the latest 8 and record status/errors in Settings.
7. **CSV Export Safety:** Leading `=`, `+`, `-`, `@`, `\t`, and `\r` characters are prefixed with `'` to neutralize spreadsheet formula injection.

## Reporting a Vulnerability
If you discover a security issue, please open a private security advisory on GitHub or avoid posting sensitive exploit details in public issues until patched.
