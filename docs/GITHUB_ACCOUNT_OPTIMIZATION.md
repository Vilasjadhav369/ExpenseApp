# GitHub Account & Profile Optimization Guide

Because AI Studio syncs **this project repository** to your GitHub account (and cannot directly edit your separate GitHub user profile settings or other repositories), follow these 4 quick steps after pushing to make your overall GitHub profile stand out to recruiters and collaborators.

---

## 1. Create Your Special GitHub Profile Repository (`<your-username>/<your-username>`)
1. On GitHub, create a **public** repository named **exactly your GitHub username** (e.g., `vilasjadhav/vilasjadhav`) and check **Add a README file**.
2. Paste and customize the template below into that repository's `README.md`:

```markdown
### Hi, I'm Vilas Jadhav

Android & Kotlin Developer building **privacy-first, offline-capable mobile apps** with Jetpack Compose, Clean Architecture, and modern Material 3 UX.

---

### Featured Project: RupeeLedger
An **100% offline** Android personal expense tracker, shared-bill splitter, people IOU ledger, and budget manager built in Kotlin & Jetpack Compose.
- **Zero network access** (`PBKDF2` PIN vault, Biometric unlock, `AES-256-GCM` encrypted backups)
- **Exact `Long` paise financial arithmetic** + smart offline daily spend pace analytics
- **Apple-inspired Alabaster & Emerald UI** with Vico charts, WorkManager reminders & SAF auto-backups

---

### Core Tech Stack
- **Mobile:** Kotlin, Jetpack Compose, Material Design 3, Navigation Compose, WorkManager
- **Architecture & Data:** MVVM, StateFlow, Room Database, DataStore Preferences, KSP
- **Security:** Android Keystore, `EncryptedSharedPreferences`, `BiometricPrompt`, `AES-256-GCM`, `PBKDF2`
- **Testing & CI:** JUnit4, Robolectric, GitHub Actions CI/CD

---

### Connect
- Email: vilasjadhav8849@gmail.com
```

---

## 2. Optimize Repository Settings on GitHub (Takes 60 Seconds)
Once you push **RupeeLedger** to GitHub:
1. **About Sidebar (Top-Right Gear Icon):**
   - **Description:** `100% offline Android expense tracker, shared-bill splitter, people IOU ledger & budget manager in Kotlin & Jetpack Compose.`
   - **Topics:** `android`, `kotlin`, `jetpack-compose`, `material3`, `room-database`, `offline-first`, `personal-finance`, `expense-tracker`, `mvvm`, `clean-architecture`, `aes-gcm`
2. **Pin RupeeLedger** on your GitHub Profile (`Customize your pins` -> select `RupeeLedger`).
3. **Create Official Version Release `v1.0.0`:**
   - Either push tag `v1.0.0` (`git tag v1.0.0 && git push origin v1.0.0`) so `.github/workflows/android-ci.yml` automatically builds, tests, and attaches `app-debug.apk` to the GitHub **Releases** tab—or attach `releases/RupeeLedger-debug.apk` manually on GitHub Releases!
4. **Update Profile Bio & Links:**
   - Add your location, headline (`Android & Kotlin Engineer | Jetpack Compose | Offline-First Apps`), and contact email in **Settings -> Profile**.
