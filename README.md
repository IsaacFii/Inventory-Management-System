# Shop Inventory Management System — Android (Java, v1.0)

Offline-first Android mobile application built in **Java 17** with **MVVM + Repository**, **Room (SQLite)**, **CameraX + ML Kit On-Device OCR**, **SpeechRecognizer & TextToSpeech**, and **MPAndroidChart**.

## How to Open & Run in Android Studio

1. Open **Android Studio**.
2. Click **Open** and select this folder: `Inventory Management System`.
3. Wait for Gradle Sync to finish (configured with Gradle 9.6.0, AGP 9.5.3, and `gradle/libs.versions.toml`).
4. Connect an Android device (Android 7.0 / API 24+) or start an Android Emulator.
5. Click the green **Run (`app`)** button.

### First-Time Login Credentials
* **Username:** `admin`
* **Password:** `admin1`
* On first sign-in, the app automatically enforces a mandatory **Update Admin Credentials** screen before opening the dashboard.

## Project Structure (Beginner Map)

All source code lives under `app/src/main/java/com/shopims/app/`:

* **`ShopImsApplication.java`** — App entry point holding shared Room database, repositories, and session manager.
* **`data/local/`** — Room SQLite database (`AppDatabase.java`), DAOs (`dao/`), and table entities (`entity/`).
* **`data/repository/`** — Clean business-logic repositories (`AuthRepository`, `InventoryRepository`, `SalesRepository`, `ReturnRepository`).
* **`domain/classifier/`** — Offline OCR text normalization, knowledge-base matching, and look-alike twin detection (`SmartClassifier`, `ClassificationResult`).
* **`domain/security/`** — Salted PBKDF2 password hashing (`PasswordHasher`) and encrypted session storage (`SessionManager`).
* **`hardware/`** — Reusable native device wrappers (`CameraOcrHelper`, `VoiceInputHelper`, `AudioFeedbackManager`).
* **`ui/`** — Activities, Fragments, ViewModels, and Adapters organized by screen:
  * `auth/` — `LoginActivity`, `ForcePasswordChangeActivity`
  * `home/` — `HomeDashboardFragment`, `HomeViewModel`
  * `inventory/` — `InventoryFragment`, `AddEditItemActivity`, `LookAlikeDisambiguationDialog`
  * `sales/` — `QuickSellHasteActivity`, `CheckoutBottomSheet`, `SalesAnalyticsFragment`, `AnnualChartFragment`
  * `returns/` — `ReturnedGoodsFragment`, `LogReturnActivity`
  * `admin/` — `AdminDashboardActivity`, `UserManagementActivity`, `RulesSetupActivity`

## Key Features Implemented (v1.0)

* **RBAC & Staff Accountability:** Default `admin/admin1` forced rotation, Admin-only User Management / Rules / Weekly-Monthly-Yearly Analytics, and visible attending staff names on every sale.
* **Smart Camera OCR & Flexible Categories:** Supports Groups, Models, and Uncategorized items; look-alike warning badges and visual disambiguation picker; mandatory Standard Price (`> 0.00`).
* **Haste-Mode Checkout & Price Override:** Live CameraX + ML Kit OCR selling with speaker TTS + haptic feedback, `"Sold at Standard Price?"` checkbox, and dynamic discounted price calculator.
* **Returned Goods Quarantine:** 4 structured return reasons, automatic red `NOT WORKING / DEFECTIVE` quarantine flag (never restocked), one-tap restock for verified refunds/exchanges, and voice-dictated custom reasons for `Others`.
* **End-of-Year Graphical Analytics & Backup:** MPAndroidChart Busiest Months (peak month highlighted gold) and Quarterly Profitability charts, plus one-tap SQLite database backup and CSV sales export.
