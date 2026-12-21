<div align="center">
  <img src="logo.jpeg" alt="DHARURA App Icon" width="140" style="border-radius: 28px;" />
  <h1>DHARURA</h1>
  <p><strong>100% Offline Dual-SIM Emergency SMS &amp; Satellite GPS Alert App for Android</strong></p>
  <p><em>Zero internet. Zero cloud. Zero delay. Built natively in Kotlin &amp; Jetpack Compose.</em></p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024--37)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android" />
    <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/Connectivity-100%25%20Offline-F25C3B?style=for-the-badge" alt="100% Offline" />
    <img src="https://img.shields.io/badge/Languages-English%20%7C%20Kiswahili-4DC98B?style=for-the-badge" alt="Bilingual EN/SW" />
  </p>
</div>

---

## Overview

**DHARURA** (*"Emergency"* in Kiswahili) is a privacy-first, native Android emergency response application built for situations where mobile data, Wi-Fi, and cloud services cannot be trusted.

With a deliberate **3-second double-tap**—either inside the app or directly from the **Home Screen Widget**—DHARURA dispatches an immediate distress SMS to up to **5 trusted contacts** directly from the device's own SIM card, while simultaneously acquiring an offline satellite GPS lock in a foreground service and automatically sending a follow-up SMS with exact coordinates and a tappable Google Maps link.

### Core Design Principles

- **Zero-Delay Alerting:** Never blocks an emergency SMS waiting for a slow indoor GPS fix. Phase 1 fires instantly; Phase 2 follows automatically once satellites lock.
- **Strictly Offline by Design:** Declares **no `INTERNET` permission**. No Firebase, no Google Play Services Location dependency, no external SMS gateways, and no map tile downloads.
- **Accidental-Trigger Protection:** Requires two deliberate taps within a 3-second arming window (with haptic feedback and visual countdown) both in-app and on the Home Screen Widget.
- **Dual-SIM Carrier Resilience:** Tracks per-recipient, per-part carrier delivery callbacks (`RESULT_OK` vs. `NO_SERVICE`, `RADIO_OFF`, `CARRIER_OR_BALANCE`) with automatic secondary SIM failover and one-tap manual retry.

---

## Two-Phase Emergency Dispatch Flow

```mermaid
flowchart TD
    A["Tap 1 (In-App SOS or Home Widget)"] --> B["Armed State (3s Countdown + Haptic)"]
    B -- "No 2nd tap in 3s" --> C["Auto-Reset to Idle"]
    B -- "Tap 2 within 3s" --> D["Start EmergencyForegroundService"]

    D --> E["Phase 1: Immediate SMS (0s Delay)"]
    D --> F["Offline Satellite GPS (LocationManager.GPS_PROVIDER)"]

    E --> E1["Send via Primary SIM (SmsManager)"]
    E1 --> E2{"Carrier Callback"}
    E2 -- "RESULT_OK (All Parts)" --> E3["Marked Sent"]
    E2 -- "Carrier / Signal Failure" --> E4{"Auto-Fallback SIM Enabled?"}
    E4 -- "Yes & SIM 2 Ready" --> E5["Auto-Retry on Alternate SIM"]
    E4 -- "No / Still Failed" --> E6["Show Failure Reason + Manual Retry / Switch SIM"]

    F --> F1{"Fix <= 30m or 90s Timeout"}
    F1 -- "Satellite Lock / Best Fix" --> G["Phase 2: Send Location SMS + Maps URL"]
    F1 -- "Timeout (Indoors)" --> F2{"Cached Location Available?"}
    F2 -- "Yes" --> G
    F2 -- "No" --> F3["Report Timed Out + Manual Retry GPS"]
```

---

## Key Features

| Feature | Details |
| :--- | :--- |
| **Double-Tap SOS Beacon** | High-contrast circular SOS beacon with a 3-second arming window, live countdown, and haptic confirmation to prevent pocket triggers. |
| **Native 2×2 Home Screen Widget** | Mirrors the 3-second double-tap safeguard right on the launcher. Uses a synchronous `SharedPreferences` contact mirror so cold-start SOS launches immediately without waiting for database init. |
| **Two-Phase Offline Dispatch** | **Phase 1** sends immediately (including cached GPS if `< 2 min` old). **Phase 2** sends exact coordinates (`Lat`, `Lng`, accuracy in meters, timestamp, and `https://maps.google.com/?q=LAT,LNG`) as soon as offline GPS locks. |
| **Foreground GPS Service** | Runs `LocationManager.GPS_PROVIDER` inside a `foregroundServiceType="location"` service with a bounded `PARTIAL_WAKE_LOCK` so GPS acquisition survives screen-off. |
| **Dual SIM & Auto-Failover** | Detects active SIM slots via `SubscriptionManager`, lets users choose a Primary SIM, automatically fails over to the alternate SIM on carrier errors, and exposes one-tap **Retry Failed** & **Switch SIM & Retry**. |
| **Bilingual UI (EN / SW)** | Instant one-tap switch between **English** and **Kiswahili** across all screens, default emergency messages, SMS templates, and widget prompts. |
| **Live SMS Segment Counter** | Real-time GSM-7 (`160` / `153`) vs. Unicode UCS-2 (`70` / `67`) segment calculator so users know exact carrier SMS unit cost while editing their message. |
| **Safe Dry-Run Test Mode** | Full end-to-end simulation of double-tap arming, live dispatch tracking, and GPS locking that **never invokes `SmsManager`** and consumes zero airtime. |
| **Local Alert History** | Stores the last **20** live and dry-run alerts locally in Room (`dharura_offline.db`) with timestamps, delivery counts, and copyable coordinates. |
| **4-Step Guided Onboarding** | Walks first-time users through Permissions (with Android 13+ Restricted Settings shortcut), Contacts (1–5 via system picker or manual input), Custom Message, and SIM setup. |

---

## Architecture & Project Structure

DHARURA uses a clean, single-module native Android architecture with manual dependency wiring in `DharuraApplication`, reactive `StateFlow` UI state, and Room + `SharedPreferences` local persistence.

```text
app/src/main/java/co/tz/shwekelela/
├── DharuraApplication.kt         # Manual DI root (DB, ConfigPrefs, DualSimHelper, Coordinator)
├── MainActivity.kt               # Responsive Compose shell (NavigationBar / NavigationRail)
├── data/
│   ├── DharuraRepository.kt      # Contact cap (5), normalization, dedup, widget mirror, history
│   └── local/
│       ├── ConfigPrefs.kt        # Synchronous SharedPreferences + JSON contact mirror for widget
│       ├── DharuraDatabase.kt    # Room database (dharura_offline.db)
│       ├── DharuraDaos.kt        # Contact & AlertHistory DAOs (auto-pruned to 20 records)
│       └── Entities.kt           # Room entity definitions
├── dispatch/
│   └── DispatchCoordinator.kt    # Two-phase state machine, multipart tracking, SIM auto-fallback
├── domain/
│   ├── MessageFormatter.kt       # Bilingual Phase 1 & Phase 2 SMS + offline Google Maps URL
│   ├── PhoneNumberNormalizer.kt  # Formatting cleanup, 7–16 digit validation, duplicate checks
│   └── SmsSegmentCalculator.kt   # GSM-7 vs. UCS-2 multi-segment SMS calculator
├── model/
│   └── Models.kt                 # Domain models, sealed status states, AppConfig
├── service/
│   └── EmergencyForegroundService.kt  # Offline GPS Foreground Service + WakeLock + timeout logic
├── sms/
│   ├── DualSimHelper.kt          # SubscriptionManager SIM detection & permission/GPS snapshots
│   ├── SmsDispatcher.kt          # Multipart SmsManager per subscriptionId + error mapping
│   └── SmsSentReceiver.kt        # BroadcastReceiver for carrier delivery result codes
├── ui/
│   ├── DharuraViewModel.kt       # Arming countdown, reactive state, user actions
│   ├── i18n/DharuraStrings.kt    # Complete English & Kiswahili string catalog
│   ├── theme/                    # Warm Espresso & Signal Coral Material 3 theme + bundled fonts
│   └── screens/                  # Onboarding, HomeSos, DispatchStatus, History, Settings
└── widget/
    └── SosHomeWidgetProvider.kt  # Native 2×2 AppWidgetProvider with 3s double-tap safeguard
```

---

## Permissions & Privacy

DHARURA requests only the minimal hardware permissions required for offline SMS and satellite GPS.

| Permission | Purpose |
| :--- | :--- |
| `SEND_SMS` | Dispatches emergency alerts directly via the device's cellular SIM (`SmsManager`). |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Acquires offline satellite GPS coordinates via `LocationManager.GPS_PROVIDER`. |
| `READ_PHONE_STATE` | Detects active Dual SIM slots and carrier labels via `SubscriptionManager`. |
| `POST_NOTIFICATIONS` | Displays the live foreground dispatch notification on Android 13+. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | Keeps satellite GPS acquisition running reliably even if the screen turns off. |
| `WAKE_LOCK` / `VIBRATE` | Bounded partial wake lock during GPS search and tactile feedback for double-tap arming. |

- **No `INTERNET` permission:** All contacts, messages, and alert history remain strictly on-device.
- **No `READ_CONTACTS` permission:** Contacts are selected via the Android system Contacts Picker or entered manually.

---

## Tech Stack

- **Language:** Kotlin `2.4.21` (JVM Target 11)
- **UI:** Jetpack Compose (BOM `2026.06.01`), Material 3, Navigation Compose `2.8.9`, Custom Typography (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`)
- **Persistence:** Room `2.7.0` (with KSP `2.3.14`) + `SharedPreferences`
- **Concurrency:** Kotlin Coroutines & `StateFlow`
- **Testing:** JUnit 4, Kotlinx Coroutines Test, Robolectric `4.16.1`, Jetpack Compose UI Test
- **Android SDK:** `minSdk = 24` · `compileSdk = 37` · `targetSdk = 37` · `applicationId = co.tz.shwekelela`

---

## Getting Started

### Prerequisites

- **JDK 17+** (Gradle 9.3.1 toolchain)
- **Android Studio** (Meerkat / Narwhal or newer with Android SDK 37 installed)

### Build & Run

```bash
# Clone the repository
git clone https://github.com/Comradewilliam/shweke.git
cd shweke

# Run unit, Robolectric, and Compose UI tests
./gradlew testDebugUnitTest

# Assemble debug APK
./gradlew assembleDebug
```

#### Release APK Signing

The `release` build type reads keystore credentials from environment variables:

```bash
export KEYSTORE_PATH="/path/to/my-upload-key.jks"
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"

./gradlew assembleRelease
```

### Sideloading on Android 13+ (Restricted Settings)

Because DHARURA is distributed as a sideloaded APK and requests `SEND_SMS`, Android 13+ may initially grey out SMS permissions:
1. Install the APK and open **DHARURA**.
2. If SMS permission is restricted, tap the in-app **App Info** shortcut (or open **Settings → Apps → DHARURA**).
3. Tap the top-right **⋮** menu → **Allow restricted settings**, then return to DHARURA and grant permissions.
4. Run a **Dry-Run Test** from the Home screen to verify double-tap arming and satellite GPS locking without spending airtime.

---

## Testing

The repository includes automated tests covering domain logic, Room/dispatch integration, and Compose UI flows:

- **`DharuraDomainUnitTest`** — Phone normalization, duplicate detection, GSM-7 vs. Unicode SMS segment boundaries, and bilingual Phase 1/2 message formatting.
- **`DharuraRobolectricTest`** — 5-contact limit & widget mirror sync, 20-item history pruning, two-phase dispatch + Dual SIM auto-fallback, and verification that Dry-Run mode never touches `SmsManager`.
- **`DharuraUiCujTest`** — Swahili onboarding flow with manual contact entry and Home SOS double-tap confirmation safeguard.

---

## Documentation

For the full product requirements and design specification, see [emergency_sms_prd_and_tech_spec.md](emergency_sms_prd_and_tech_spec.md).
