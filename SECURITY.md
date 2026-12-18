# Security Policy

## Local-First Threat Model
RupeeLedger is engineered to keep 100% of user financial data strictly on the device:

1. **Zero Network Footprint:** No `INTERNET` permission is declared in `AndroidManifest.xml`.
2. **Exact Integer Arithmetic:** Financial values use `Long` paise and integer basis points (`0..10000`) exclusively across domain, persistence, security, and backup layers.
3. **PIN & Vault Protection:**
   - 4–6 digit PINs and 12-character one-time recovery codes (`RL-XXXX-XXXX-XXXX`) are hashed using `PBKDF2WithHmacSHA256` (120,000 iterations, 16-byte random salt) and verified in constant time.
   - Stored in `EncryptedSharedPreferences` backed by Android Keystore (`AES256-GCM` MasterKey).
   - Brute-force protection enforces escalating lockouts after 5 consecutive failed attempts (`30s -> 60s -> 120s -> 300s`).
4. **Encrypted Backups (`.rlbak`):**
   - Encrypted using `AES/GCM/NoPadding` (256-bit key derived via `PBKDF2WithHmacSHA256` with 120,000 iterations, 16-byte salt, 12-byte IV, 128-bit GCM auth tag).

## Reporting a Vulnerability
If you discover a security issue, please open a private security advisory on GitHub or avoid posting sensitive exploit details in public issues until patched.
