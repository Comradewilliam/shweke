# Product Requirements & Technical Architecture: Offline Emergency SMS App

**Target Platform:** Android 13+ (API 33+, Dual SIM)  
**Framework:** Flutter (UI & State) + Native Kotlin (SMS, Offline GPS, Home Screen Widget)  
**Distribution:** Local sideloaded APK (private, non-Play Store)  
**Connectivity:** 100% offline (cellular voice/SMS + satellite GPS only; zero internet or third-party SMS APIs)

---

## 1. Product Overview & Goals

This application enables a user who experiences frequent emergencies to notify up to five trusted contacts with a single quick interaction—directly from their own phone number and SIM card, without needing mobile data, Wi-Fi, or external SMS gateways.

### Core Design Principles
- **Zero-delay alert delivery:** Never hold an emergency SMS hostage waiting for a slow indoor GPS fix. Send the distress message immediately, then automatically follow up with exact GPS coordinates as soon as satellites lock.
- **Zero internet dependency:** No Firebase, no Google Play Services location dependency, no external SMS APIs, and no map tiles required on the sender's device.
- **Accidental-trigger protection:** Require a deliberate double-tap (both in-app and on the home screen widget) so pocket presses do not fire false alarms.
- **Transparent reliability:** Show exact per-recipient carrier dispatch results (`Sent` / `Failed`) with one-tap retry and Dual SIM fallback.

---

## 2. Functional Requirements (PRD)

### 2.1 First-Time Setup (Onboarding)
When the app is launched for the first time (no contacts configured yet), it walks the user through four quick steps:
1. **Permissions Setup:** Request runtime permissions (`SEND_SMS`, `ACCESS_FINE_LOCATION`, `READ_PHONE_STATE`, `POST_NOTIFICATIONS`) with plain-language explanations and a shortcut to Android App Info for Android 13+ Restricted Settings if blocked.
2. **Emergency Contacts (1 to 5):**
   - Pick contacts directly from the phone's address book via the system Contacts Picker, or type a phone number manually.
   - Enforce a maximum of **5 contacts**.
   - Normalize numbers (strip spaces/hyphens, preserve leading `+` country code) and block duplicates.
3. **Custom Emergency Message:**
   - Pre-filled editable default message, e.g.: `"Hey, I am in this location and I have an emergency. Please call or come help me."`
   - Live character and SMS-segment indicator (e.g., `84 / 160 chars • 1 SMS`) so the user knows how many carrier SMS units each alert consumes.
4. **SIM Card Selection (Dual SIM):**
   - Detect active SIM cards (e.g., `SIM 1`, `SIM 2` with carrier label) and let the user select the primary SIM for emergency SMS.
   - Optional toggle: **Auto-fallback to secondary SIM** if the primary SIM fails to send.

### 2.2 Home Screen (Main App)
- Large, high-contrast **EMERGENCY SOS** button centered on screen.
- **Double-Tap Safeguard:**
  - **Tap 1:** Button shifts to an armed state (`"TAP AGAIN TO SEND SOS"`), triggers a short haptic vibration, and starts a **3-second arming window**. If no second tap occurs within 3 seconds, it resets safely to idle.
  - **Tap 2 (within 3 seconds):** Immediately starts the Two-Phase Emergency Dispatch and navigates to the **Live Dispatch Status Screen**.
- Quick status strip at the top showing: active contact count (`5 contacts ready`), selected SIM (`SIM 1`), and GPS hardware toggle status (with a 1-tap prompt if system Location is turned off).
- Top-right **Settings** icon to edit contacts, message text, or SIM preference at any time.

### 2.3 Home Screen Widget
- Native Android widget (2×2 or 2×1) placed on the phone's launcher home screen for instant access without opening the app first.
- Mirrors the same **Double-Tap Safeguard**:
  - **Tap 1:** Widget switches to an armed visual state (`"TAP AGAIN TO SEND"`) for 3 seconds (auto-resets via a scheduled `AlarmManager` / `Handler` reset if not confirmed).
  - **Tap 2 (within 3 seconds):** Starts the Android Foreground Emergency Service directly and opens the app's **Live Dispatch Status Screen** so the user can see confirmation.

### 2.4 Two-Phase Emergency Dispatch (Offline GPS + SMS)
When triggered, the app executes two coordinated phases:

| Phase | Timing | Content Sent | Behavior |
| :--- | :--- | :--- | :--- |
| **Phase 1: Immediate Alert SMS** | Immediately (0s delay) | Custom emergency message + note `(Locating GPS — coordinates will follow shortly)` (or cached coordinates if `< 2 min` old) | Dispatched immediately to all saved contacts via `SmsManager`. Never blocked by GPS cold start. |
| **Phase 2: GPS Location SMS** | Automatically once GPS locks (max 90s timeout) | `"Emergency Location Update (HH:mm): Lat <lat>, Lng <lng> https://maps.google.com/?q=<lat>,<lng> (Accuracy: ~<X>m)"` | Acquired via offline satellite `LocationManager.GPS_PROVIDER` inside a Foreground Service. Once a fix meets accuracy (`<= 30m`) or the best fix is captured before timeout, automatically sends SMS #2 to all saved contacts. |

- **Timeout fallback:** If the user is deep indoors and no new GPS satellite fix arrives within 90 seconds, the app sends the **last known cached location** (if any exists) clearly labeled with its original timestamp, or reports `"GPS unavailable indoors"` on the status screen with a manual **Retry GPS** button.
- **Offline Maps link generation:** The Google Maps URL (`https://maps.google.com/?q=LAT,LNG`) is just a formatted text string—generating and sending it requires zero internet on the friend's phone, and recipients can tap it directly.

### 2.5 Live Dispatch Status Screen & Retry
After triggering, the app displays a clear, real-time status screen:
- **GPS Acquisition Banner:** Shows `Acquiring satellite GPS...`, `GPS Locked (±12m) — Location SMS sent`, or `GPS Timed Out` with a manual **Update & Resend Location** button.
- **Per-Recipient Status List (up to 5 rows):** Each contact displays Phase 1 (Alert) and Phase 2 (Location) status badges:
  - `Sending...`
  - `Sent ✓` (confirmed by carrier `RESULT_OK` broadcast)
  - `Failed ✗` (with reason: *No Service*, *Radio Off*, *Carrier/Balance Error*)
- **Recovery Actions:**
  - **Retry Failed:** Re-attempts only failed recipients.
  - **Switch SIM & Retry:** Immediately retries failed messages on the other SIM slot (Dual SIM resilience).

### 2.6 Local Alert History (Optional Lightweight Log)
- Stores the last 20 emergency events locally (24-hour timestamp, recipients reached, coordinates captured) so the user or you can verify past incidents and troubleshoot carrier/GPS issues.

---

## 3. Technical Architecture

### 3.1 Why Native Kotlin + Flutter (Instead of `pub.dev` SMS Plugins)
Most Flutter SMS packages on `pub.dev` are unmaintained, lack proper Android 13–15 `PendingIntent.FLAG_IMMUTABLE` handling, fail on Dual SIM `subscriptionId` routing, or break under newer Android Gradle Plugin versions. Keeping Flutter strictly for UI/state and writing ~150 lines of clean native Kotlin gives full control over:
- `SmsManager.createForSubscriptionId(subId)` for Dual SIM.
- `divideMessage()` + `sendMultipartTextMessage()` for long or Unicode messages.
- Reliable `BroadcastReceiver` callbacks for real carrier `SENT` status per recipient.
- Native `LocationManager` (zero Google Play Services dependency) running inside an Android 14+-compliant `foregroundServiceType="location"` service.
- Native `AppWidgetProvider` for the double-tap home screen widget.

### 3.2 High-Level Component Map

| Layer | Responsibility | Key Technology |
| :--- | :--- | :--- |
| **Flutter UI & State** | Onboarding, Contact management, Message editor, Double-tap SOS screen, Live Status screen | Flutter (Dart), `shared_preferences`, `flutter_native_contact_picker` (or native `ACTION_PICK`) |
| **Platform Bridge** | Bidirectional communication between Dart and Kotlin | `MethodChannel` (commands) + `EventChannel` (live SMS & GPS status streams) |
| **Native SMS Engine** | Dual SIM enumeration, multipart SMS dispatch, carrier `SENT` result tracking | Kotlin `SmsManager`, `SubscriptionManager`, `BroadcastReceiver` |
| **Native Offline GPS Service** | Satellite-only GPS lock surviving screen-off / backgrounding | Kotlin `ForegroundService` (`location`), `LocationManager.GPS_PROVIDER`, `WakeLock` |
| **Native Home Widget** | 2-tap armed home screen SOS trigger | Kotlin `AppWidgetProvider`, `RemoteViews`, `PendingIntent` |

### 3.3 Proposed Flutter & Android Folder Structure

```text
emergency_sms_app/
├── lib/
│   ├── main.dart
│   ├── models/
│   │   ├── emergency_contact.dart
│   │   ├── app_config.dart
│   │   ├── sim_card_info.dart
│   │   └── dispatch_status.dart
│   ├── services/
│   │   ├── storage_service.dart        # Local JSON via shared_preferences
│   │   └── native_bridge_service.dart  # MethodChannel & EventChannel wrapper
│   ├── screens/
│   │   ├── onboarding_screen.dart
│   │   ├── home_sos_screen.dart        # Double-tap SOS button
│   │   ├── dispatch_status_screen.dart # Per-recipient Sent/Failed + Retry
│   │   └── settings_screen.dart        # Contacts (max 5), message, SIM picker
│   └── widgets/
│       └── double_tap_sos_button.dart
└── android/app/src/main/kotlin/com/sosalert/app/
    ├── MainActivity.kt                 # Registers MethodChannel & EventChannel
    ├── sms/
    │   ├── DualSimHelper.kt            # Queries SubscriptionManager
    │   └── SmsDispatcher.kt            # Multipart SmsManager + SENT receiver
    ├── location/
    │   └── EmergencyForegroundService.kt # Offline GPS lock + Phase 2 dispatch
    └── widget/
        └── SosHomeWidgetProvider.kt    # Double-tap Home Screen Widget
```

### 3.4 Platform Channel Contract

#### `MethodChannel("com.sosalert.app/emergency")`
| Method | Arguments | Return Value |
| :--- | :--- | :--- |
| `getActiveSims` | none | `List<Map>` (`subscriptionId`, `slotIndex`, `displayName`, `carrierName`) |
| `checkPermissions` | none | `Map<String, bool>` (`sms`, `location`, `phoneState`, `notifications`, `gpsEnabled`) |
| `triggerEmergency` | `contacts: List<String>`, `message: String`, `subscriptionId: Int`, `fallbackSubId: Int?` | `String` (`sessionId`) |
| `retrySms` | `sessionId: String`, `phase: Int`, `phoneNumbers: List<String>`, `text: String`, `subscriptionId: Int` | `bool` |
| `cancelGpsSearch` | `sessionId: String` | `bool` |
| `syncWidgetConfig` | `isConfigured: Bool`, `contactsCount: Int` | `bool` |

#### `EventChannel("com.sosalert.app/dispatch_events")`
Streams structured JSON maps to Flutter in real time:
- **SMS Event:** `{ "type": "sms_status", "sessionId": "...", "phase": 1, "phone": "+255...", "status": "sent" | "failed", "errorCode": 0, "errorMessage": "OK" }`
- **GPS Event:** `{ "type": "gps_status", "sessionId": "...", "status": "searching" | "locked" | "timeout" | "disabled", "lat": -4.8769, "lng": 29.6267, "accuracy": 14.5, "timestamp": "14:32" }`

### 3.5 Required `AndroidManifest.xml` Configuration

```xml
<!-- Core offline permissions -->
<uses-permission android:name="android.permission.SEND_SMS" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.READ_PHONE_STATE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<!-- Required for background/screen-off GPS lock on Android 13/14+ -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
<uses-permission android:name="android.permission.WAKE_LOCK" />

<!-- Hardware declarations -->
<uses-feature android:name="android.hardware.telephony" android:required="true" />
<uses-feature android:name="android.hardware.location.gps" android:required="true" />
```

Inside `<application>`:
```xml
<service
    android:name=".location.EmergencyForegroundService"
    android:enabled="true"
    android:exported="false"
    android:foregroundServiceType="location" />

<receiver
    android:name=".widget.SosHomeWidgetProvider"
    android:exported="true">
    <intent-filter>
        <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
        <action android:name="com.sosalert.app.ACTION_WIDGET_TAP" />
    </intent-filter>
    <meta-data
        android:name="android.appwidget.provider"
        android:resource="@xml/sos_widget_info" />
</receiver>
```

*Note on Contact Picker:* Using Android's built-in `Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)` lets the user pick up to 5 phone numbers from their Contacts app **without even needing the `READ_CONTACTS` permission**.

### 3.6 Local Data Schema

```json
{
  "contacts": [
    { "id": "c1", "name": "William", "phone": "+255712000001" },
    { "id": "c2", "name": "Dad", "phone": "+255712000002" }
  ],
  "emergencyMessage": "Hey, I am in this location and I have an emergency. Please help.",
  "primarySimSubscriptionId": 1,
  "autoFallbackToSecondarySim": true,
  "gpsTimeoutSeconds": 90
}
```

---

## 4. Edge Cases & Android 13+ Sideloading Checklist

### Key Failure Modes Handled
| Edge Case | Mitigation Strategy |
| :--- | :--- |
| **SMS > 160 chars or Swahili/Unicode > 70 chars** | Always call `smsManager.divideMessage(text)` and `sendMultipartTextMessage(...)`. |
| **Zero airtime / expired SMS bundle** | Carrier returns failure in `SENT` `PendingIntent` → UI marks contact `Failed ✗` and offers `Switch SIM & Retry`. |
| **Phone's Location toggle is OFF** | Phase 1 SMS still sends immediately; Status screen displays a prominent warning banner with a 1-tap button to open Location settings. |
| **Screen locked while waiting for GPS** | `EmergencyForegroundService` with `FOREGROUND_SERVICE_LOCATION` + partial `WakeLock` (auto-released at 90s) keeps GPS active until lock or timeout. |
| **Widget tapped while app is terminated** | `SosHomeWidgetProvider` reads saved contacts directly from `FlutterSharedPreferences` XML on disk and starts `EmergencyForegroundService` natively without needing Flutter to boot first. |

### One-Time Device Setup (When Installing the APK on His Phone)
1. Build release APK from your Windows CMD terminal: `flutter build apk --release`
2. Transfer `build\app\outputs\flutter-apk\app-release.apk` to his phone and install it (enable **Install unknown apps** for Files/Chrome if prompted).
3. **Unlock Android 13+ Restricted Settings (critical for sideloaded SMS apps):**
   - Open **Settings → Apps → Emergency SMS App**.
   - Tap the **three-dot menu (⋮)** in the top-right corner → tap **Allow restricted settings** (confirm with his PIN/fingerprint).
4. Open the app, grant **SMS**, **Location (Allow all the time or While using the app)**, **Phone**, and **Notifications** permissions.
5. In **Settings → Apps → Emergency SMS App → Battery**, set to **Unrestricted** so Android does not throttle the GPS foreground service.
6. Add the **Emergency SOS Widget** to his primary home screen.
7. Run one live test (with airplane mode off and mobile data **turned off**) to verify both Phase 1 and Phase 2 SMS arrive on your phone.

---

## 5. Implementation Roadmap

1. **Milestone 1 — Project Scaffold & Local Config:** Initialize Flutter project, configure `AndroidManifest.xml`, build Onboarding, Contact Picker (max 5), Custom Message Editor, and local persistence.
2. **Milestone 2 — Native Dual SIM SMS Engine:** Implement `DualSimHelper.kt` and `SmsDispatcher.kt` with multipart support and carrier `SENT` status streaming via `EventChannel`.
3. **Milestone 3 — Offline GPS Service & Two-Phase Dispatch:** Implement `EmergencyForegroundService.kt` using `LocationManager.GPS_PROVIDER`, wire up Phase 1 → Phase 2 dispatch, and build the Live Dispatch Status & Retry screen.
4. **Milestone 4 — Double-Tap Home Screen Widget:** Implement `SosHomeWidgetProvider.kt` with 3-second arming state and direct service launch from cold start.
5. **Milestone 5 — Offline Field Testing:** Test on a real Dual SIM Android 13+ device with mobile data & Wi-Fi completely disabled (both outdoors and indoors) before handing the phone over.
