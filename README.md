# RupeeLedger

> **100% Offline, Privacy-First Personal Expense Tracker, Shared-Bill Splitter, People IOU Ledger & Monthly Budget Manager in Indian Rupees (`₹`)**

[![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-0A7B52?style=flat-square&logo=android&logoColor=white)](releases/RupeeLedger-debug.apk)
[![Language](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Privacy](https://img.shields.io/badge/Network%20Access-Zero%20(100%25%20Offline)-14834C?style=flat-square)](#privacy--security-architecture)
[![Download APK](https://img.shields.io/badge/Download-Debug%20APK%20(22%20MB)-0C523B?style=flat-square&logo=android&logoColor=white)](releases/RupeeLedger-debug.apk)

---

## Download APK

Grab the pre-built Android APK directly from this repository:

- **[Download `RupeeLedger-debug.apk`](releases/RupeeLedger-debug.apk)** (`minSdk 24` / Android 7.0+, `targetSdk 36`)
- Or check the **Actions / Releases** tabs for automated CI builds on every push and tagged release (`v*`).

---

## Why RupeeLedger?

Most finance apps blur together personal spending, friend IOUs, and pocket money/allowances while uploading sensitive data to the cloud. **RupeeLedger** keeps every financial stream cleanly separated, calculated in exact integer **paise** (`Long`, zero floating-point rounding bugs), and locked strictly on your device with **zero `INTERNET` permission**.

---

## Key Features

### Dashboard, Cash Flow & Smart Daily Pace
- **Apple Wallet Hero Card:** Live monthly **Remaining Balance** (`Received - My Spend`), glassmorphic inflow vs. spend tiles, and overall monthly budget progress strip.
- **Interactive Month Switcher:** Step across historical months or jump straight back to `"This Month"`.
- **100% Offline Spend Pace & Insights (`SpendAnalyticsEngine`):**
  - **Daily Average**, **Safe-to-Spend / Day**, and **Month-End Spend Projection**.
  - Same-day-to-date Month-over-Month (`vs Last Mo`) comparison.
  - Dual-track pace progress bar comparing % budget/inflow used against % month elapsed.
  - Insight pills: Savings Rate, top payment method (`UPI`, `Cash`, `Card`, `Bank`), top category increase, zero-spend days, and peak spend day of week.

### Fast Daily Expense Logging & Bill Splitting
- **One-Tap Quick Repeat Templates (`QuickRepeatEngine`):** Frequently logged everyday expenses appear directly on Home and Add Expense for instant 1-tap pre-fill.
- **Offline Smart Category Matching (`AutoCategoryMatcher`):** Typing notes like *"Swiggy dinner"*, *"Uber metro"*, *"PG rent"*, or *"Jio recharge"* auto-selects the matching category.
- **Custom Numeric Keypad & Date-Grouped Feed:** Built-in keypad, always-visible Expenses quick filter chips (`All`, `This Month`, `Last 7d`, `Shared`, `Filters`), and swipe-to-delete with Undo.
- **Deterministic Shared-Bill Splitter (`SplitCalculator`):** Split by **Equal**, **Exact ₹**, or **Percentage (basis points)** with exact paise remainder handling. Only your share affects personal budgets while net friend balances update atomically.

### People IOU Ledger & Money Received
- **Strict Accounting Isolation:** Lending/borrowing and settlements live in `ledger_entries` (never inflating personal spend); non-repayable inflows (`Parents`, `Allowance`, `Stipend`, `Gift`, `Refund`, `Other`) live in `money_received`.
- **One-Tap Settlement:** Running per-person ledger history with pre-filled exact payoff amounts and optional due dates.

### Budgets, Auto-Rollover & Rich Reports
- **Auto-Rollover & Copy Prior Month:** Automatically carries budget limits into new months (toggleable in Settings) or copies limits on demand.
- **Reports Tab:** **Saved %** Cash Flow summary, Vico M3 **6-Month Spending Trend**, **Weekly Spend Rhythm (W1–W5)** bar chart, **Payment Mix & Solo vs. Shared Ratio**, **Top 3 Largest Expenses**, and category donut breakdown.

### Recurring Reminders & Local Backups
- **Recurring Schedules (`RecurringReminderWorker`):** Monthly (`1..28`) and weekly reminders for rent, mess fees, bills, or expected allowances with one-tap `Log`, `Edit`, or `Skip`.
- **Encrypted Snapshot & CSV Export (`BackupService`):** Export/restore password-protected `.rlbak` snapshots (`AES-256-GCM` + `PBKDF2WithHmacSHA256`), export Expenses & Money Received CSVs, or schedule **Weekly Auto-Backup** to any SAF folder via `WorkManager`.

---

## Privacy & Security Architecture

- **Zero Network Access:** `AndroidManifest.xml` intentionally omits `INTERNET` and `ACCESS_NETWORK_STATE`.
- **App Lock (`PinManager` & `PinCrypto`):** 4–6 digit PIN hashed with salted `PBKDF2WithHmacSHA256` (120,000 iterations), stored inside `EncryptedSharedPreferences` (`MasterKey` AES256-GCM), backed by a one-time recovery code (`RL-XXXX-XXXX-XXXX`) and escalating brute-force lockouts (`30s -> 60s -> 120s -> 300s`).
- **Biometric & Screen Privacy:** Fingerprint/Face unlock (`BiometricPrompt`), configurable auto-lock delay (`0s / 30s / 1m / 5m`), and `FLAG_SECURE` screenshot blocking.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Language** | Kotlin `2.4`, Coroutines & `StateFlow` |
| **UI & Design** | Jetpack Compose, Material Design 3, Apple Alabaster & Emerald theme (`#F2F2F7` / `#0A7B52`), bundled Plus Jakarta Sans / Inter / JetBrains Mono (`tnum`) |
| **Navigation** | Navigation Compose with `@Serializable` type-safe routes |
| **Database & Prefs** | Room (`v2`, 8 tables, foreign-key integrity) & Jetpack DataStore Preferences |
| **Charts** | Vico Compose M3 & custom Compose Canvas charts |
| **Security & Crypto** | `androidx.security:security-crypto`, `androidx.biometric`, Java `PBKDF2WithHmacSHA256` & `AES/GCM/NoPadding` |
| **Background Jobs** | WorkManager (`RecurringReminderWorker`, `WeeklyBackupWorker`) + SAF `DocumentFile` |

---

## Project Structure

```text
├── releases/
│   └── RupeeLedger-debug.apk      # Pre-built installable APK
├── app/src/main/java/com/example/
│   ├── domain/                    # Pure Kotlin financial engines (Long paise only, zero Float/Double)
│   ├── data/
│   │   ├── db/                    # Room v2 entities, DAOs, migrations & seed categories
│   │   └── repository/            # LedgerRepository & PreferencesRepository (DataStore)
│   ├── security/                  # PBKDF2 PinCrypto, PinManager vault, BiometricHelper
│   ├── backup/                    # AES-256-GCM backup, CSV export & WorkManager workers
│   └── ui/                        # Jetpack Compose MVVM screens, ViewModels & Apple-styled components
└── app/src/test/java/com/example/ # Pure-JVM domain, security & backup unit test suites
```

---

## Build & Run Tests Locally

```bash
# Run pure-JVM domain, security & backup unit tests
./gradlew :app:testDebugUnitTest \
  --tests "com.example.QuickRepeatAndAutoCategoryTest" \
  --tests "com.example.SpendAnalyticsEngineTest" \
  --tests "com.example.BudgetCalculatorTest" \
  --tests "com.example.CashFlowCalculatorTest" \
  --tests "com.example.SplitCalculatorTest" \
  --tests "com.example.LedgerServiceTest" \
  --tests "com.example.ExpenseFilterEngineTest" \
  --tests "com.example.PaymentDateTimeUtilsTest" \
  --tests "com.example.RecurringScheduleEngineTest" \
  --tests "com.example.BackupPayloadCompatibilityTest" \
  --tests "com.example.PinManagerTest"

# Build the debug APK
./gradlew :app:assembleDebug
```

---

## Contributing & Security

- Read [`CONTRIBUTING.md`](CONTRIBUTING.md) before opening a pull request.
- Review [`SECURITY.md`](SECURITY.md) for cryptographic specifications and vulnerability reporting.
