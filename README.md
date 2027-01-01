# Gen4 Spinning — Android Controller App

Kotlin + Jetpack Compose Android app for monitoring and controlling Gen4 spinning machines over Bluetooth Classic (RFCOMM SPP).

---

## Supported Machines

| Machine | Key Features |
|---|---|
| **Draw Frame (DF)** | Delivery speed, draft, length limit, ramp times, creel tension factor; AL sensor state; Auto-Leveller settings + calibration (opcode 0x11–0x16) |
| **Flyer Frame** | 13 settings (spindle speed, draft, TPI, RTF, layers, lift geometry); live left/right lift position; gearbox teach-in; front/back cut counts |
| **Carding (Blow Card)** | 8 settings (delivery speed, card feed ratio, cylinder/beater speeds, beater feed, AF feed RPM, suction RPM); duct + coiler sensor display; Internal Parameters dialog (derived motor RPMs); production length kept on screen through pause/error |
| **Ring Doubler** | 8 settings (yarn count, spindle speed, TPI, package geometry); live doff-percent weight; output yarn diameter auto-calculation |

All 4 machines share: live run-state display, motor carousel telemetry (RPM / current / temperatures / power / output metres), motor diagnostics (open-loop + closed-loop), PID editing, CSV logging, and RTF toggle.

---

## Architecture

```
MVVM — ViewModel + StateFlow + SharedFlow + Coroutines
BT layer  : BtSessionRepository (RFCOMM SPP, reconnect watchdog, RX/TX coroutines)
Protocol  : FrameCodec (build/parse TLV frames) + per-machine Protocol objects
UI        : Jetpack Compose + Material3, one Dashboard per machine (4-tab bottom nav)
Logging   : MachineLogger — CSV file per session, 1 s snapshot interval
```

- **Min SDK:** 26 (Android 8.0) | **Target SDK:** 34 | **Compile SDK:** 35
- **Package:** `com.gen4.spinning`
- **Language:** Kotlin

---

## Project Structure

```
app/src/main/kotlin/com/gen4/spinning/
│
├── Gen4SpinningApp.kt          — Application class; creates BtSessionRepository
├── MainActivity.kt             — Permission requests; sealed Screen nav; AppNavHost
│
├── core/
│   ├── bt/
│   │   ├── BtFrame.kt          — BtFrame + Tlv data classes; frame constants
│   │   ├── ConnectionState.kt  — 5-state sealed class (live states carry their machine) + timeout constants
│   │   ├── FrameCodec.kt       — build() / parse() TLV frames
│   │   ├── FrameStreamParser.kt — Cuts the RX stream into frames; recovers after damaged data
│   │   └── BtSessionRepository.kt — Full BT session: connect, reconnect watchdog, RX/TX loops
│   ├── protocol/
│   │   ├── DfProtocol.kt       — TLV type constants for Draw Frame
│   │   ├── CardingProtocol.kt  — TLV type constants for Carding
│   │   ├── FlyerProtocol.kt    — TLV type constants for Flyer
│   │   └── RingProtocol.kt     — TLV type constants for Ring Doubler
│   └── logging/
│       ├── MachineLogger.kt    — CSV log file writer
│       └── LogPagePoller.kt    — Collects all motors for the log while keeping the visible page live
│
├── ui/
│   ├── theme/
│   │   ├── Color.kt            — SpinColors palette
│   │   └── Theme.kt            — Gen4SpinningTheme (Material3)
│   ├── components/
│   │   ├── SharedComponents.kt — GradientAppBar, StatusBox, SensorIndicator,
│   │   │                         FieldInput, SaveBanner, SettingsToolbar, DisconnectedScreen
│   │   ├── DashboardBackHandler.kt — Back on a dashboard: close drawer / go to Status / press twice to exit
│   │   └── DiagnosisControls.kt — Target RPM slider + typed box and Run Time slider, shared by the
│   │                             Carding / Draw Frame / Flyer Tests screens
│   └── screens/
│       ├── SplashScreen.kt     — Logo splash, 2 s
│       ├── SelectMachineScreen.kt — 2-column machine tile grid + drawer (Log Files / Firmware Update / Exit)
│       ├── BluetoothScreen.kt  — BT enable toggle + open device list
│       ├── SelectDeviceScreen.kt — Bonded device list
│       ├── LogsScreen.kt       — Browse and open CSV log files
│       ├── FirmwareUpdateScreen.kt — Choose firmware, update mode, choose Bluetooth, Install
│       └── FirmwareViewModel.kt — Loads the file, connects to the board, runs the update
│
├── machines/
│   ├── carding/
│   │   ├── CardingViewModel.kt — Settings (8 fields), RunState (incl. last production length), frame dispatch, logFetchJob
│   │   ├── CardingDashboard.kt — 4-tab nav (Status / Settings / Tests / Options)
│   │   ├── CardingStatusScreen.kt — Live status: speed, sensors, carousel; Pause Length / Current Length on pause/error
│   │   ├── CardingCarousel.kt  — 9-page HorizontalPager motor telemetry
│   │   ├── CardingSettingsScreen.kt — 8 FieldInput widgets + Internal Parameters dialog
│   │   ├── CardingTestsScreen.kt — Motor / Control / Direction dropdowns + shared RPM / run-time controls
│   │   └── CardingOptionsScreen.kt — CSV log toggle + Reset Length Counter
│   │
│   ├── df/
│   │   ├── DfViewModel.kt      — Settings (6 fields), RunState + AL state, logFetchJob
│   │   ├── DfDashboard.kt      — 4-tab nav
│   │   ├── DfStatusScreen.kt   — Speed, length, AL sensor state, carousel
│   │   ├── DfCarousel.kt       — 4-page carousel (Production, FrontRoller, BackRoller, Creel)
│   │   ├── DfSettingsScreen.kt — 6 FieldInput widgets
│   │   ├── DfAlSettingsScreen.kt — Kp, Sliver thresholds, target g/m; AL GET/SAVE + calibration
│   │   ├── DfTestsScreen.kt    — Motor diagnosis (shared RPM / run-time controls)
│   │   └── DfOptionsScreen.kt  — AL toggle + calibration + RTF + log
│   │
│   ├── flyer/
│   │   ├── FlyerViewModel.kt   — Settings (13 fields), RunState (lift L/R, layers, cut counts)
│   │   ├── FlyerDashboard.kt   — 4-tab nav
│   │   ├── FlyerStatusScreen.kt — Lift bar animation, layers, cut counts, carousel
│   │   ├── FlyerCarousel.kt    — 10-page carousel (all motors + production)
│   │   ├── FlyerSettingsScreen.kt — 13 FieldInput widgets + Reset Length button
│   │   ├── FlyerTestsScreen.kt — Motors: shared RPM / run-time controls; Lift motors: LiftCommand + BedDistance slider
│   │   └── FlyerOptionsScreen.kt — Gearbox teach-in + RTF (send/receive show "Settings saved successfully" / "Settings received") + log
│   │
│   └── ring/
│       ├── RingViewModel.kt    — Settings (8 fields), RunState (weight/doff%), calcOutputYarnDia()
│       ├── RingDashboard.kt    — 4-tab nav
│       ├── RingStatusScreen.kt — Doff percent, carousel
│       ├── RingCarousel.kt     — 5-page carousel (Production, Calender, LiftLeft, LiftRight)
│       ├── RingSettingsScreen.kt — 8 FieldInput widgets
│       ├── RingTestsScreen.kt  — Lift motors: LiftCommand + BedDistance slider
│       └── RingOptionsScreen.kt — RTF + log
│
└── shared/
    └── PidScreen.kt            — Kp / Ki / FF / SO PID editor (all 4 machines)
```

---

## Firmware Update over Bluetooth (branch `OTA`, under test)

Menu > **Firmware Update** on the Select Machine screen. Draw Frame mainboard only for now.

- **The board needs the GEN4 bootloader first**, programmed once with ST-Link. The bootloader and the PC tool
  (`gen4_ota.py`, makes the signed `.g4fw` files) are in the separate GEN4_OTA kit, not in this repo.
- **Update mode:** switch off, hold RED, switch on, keep holding until the amber lamp blinks.
- **Firmware file:** "Choose file" on the phone, or a list from a server once `MANIFEST_URL` in
  `core/ota/FirmwareServer.kt` is set to the HTTPS address of `manifest.json`.
- The board checks the signature, machine and hardware version before erasing anything. If the update breaks off
  after that, the board stays in update mode: press Install again.
- Code: `core/ota/` (`FirmwarePackage` file format, `OtaClient` bootloader protocol, `FirmwareServer` downloads).
- Never put the signing key (`signing_key.pem`) in Git.

---

## Bluetooth Protocol

**Transport:** Bluetooth Classic RFCOMM SPP  
**UUID:** `00001101-0000-1000-8000-00805F9B34FB`

### Frame Structure
```
7E [LL] [INFO] [SS] [CC] [TLV…] 7E
│   │    │      │    │    └─ zero or more TLV fields
│   │    │      │    └─ ATTR_COUNT (informational)
│   │    │      └─ SUBSTATE — context depends on opcode
│   │    └─ INFO — opcode byte
│   └─ LENGTH — hex-char count of body (INFO through EOF inclusive)
└─ SOF/EOF = 0x7E
```

### TLV Encoding
Each TLV is `[TYPE 1 byte][WIRELEN 1 byte][VALUE WL bytes]`.  
WIRELEN is the **hex-char count** of the value (02 = 1 byte, 04 = 2 bytes, 08 = 4 bytes).

| Data type | WireLen | Example |
|---|---|---|
| UInt8 / Compact | `02` | `0B 02 01` |
| UInt16 | `04` | `80 04 00 50` |
| Float (IEEE 754) | `08` | `70 08 42 A0 00 00` |

### Key Opcodes

| Opcode | Name | Direction |
|---|---|---|
| `0x01` | Settings From App | App → Board |
| `0x02` | Settings To App | Board → App |
| `0x03` | Request Settings | App → Board |
| `0x04` | Diagnostics start/stop | App → Board |
| `0x05` | Diagnosis Response (live) | Board → App |
| `0x06` | Machine State (heartbeat) | Board → App |
| `0x07` | Carousel Request / Response | Both |
| `0x08` | Gearbox Command | App → Board |
| `0x09` | Gearbox Response | Board → App |
| `0x0A` | Reset Length / Reset Grams | App → Board |
| `0x0B` | RTF Toggle | App → Board |
| `0x0C` | CSV Log Control | App → Board |
| `0x0D` | PID Request | App → Board |
| `0x0E` | PID Response | Board → App |
| `0x0F` | PID Update | App → Board |
| `0x11` | AL Save (DF) / Reset Cuts (Flyer) | App → Board |
| `0x12` | AL Response | Board → App |
| `0x13` | AL GET | App → Board |
| `0x15` | AL Calibration Result | Board → App |
| `0x16` | Auto Leveller Toggle | App → Board |
| `0x99` | Paired From Phone | App → Board |

Full protocol reference (all TLVs, all machines) is documented in `Gen4_HMI_BT_Protocol.xlsx`.

### Connection Handshake
1. App detects `OK+CONN` string in RX stream → connected state
2. App sends **Paired From Phone** (`7E 08 99 00 00 7E`) — wait ~2 s
3. App sends **Request Settings** (`7E 08 03 00 00 7E`)
4. Board replies with opcode `0x02` containing all current EEPROM settings

### Session Rules
- One link at a time, and it belongs to the machine it was opened for. Another machine's screen never uses it; choosing another machine closes the old link first.
- Each session has its own TX queue, so commands for one machine cannot reach the next. Frames are sent at least 50 ms apart because the boards parse one frame per UART burst.
- Entering or leaving a dashboard clears the whole navigation history, so no old dashboard stays alive in the background.
- 3 s of silence → Reconnecting, 15 s → Lost.

### Machine Substates (opcode 0x06 SS field)
| Value | State |
|---|---|
| `0x00` | Idle |
| `0x01` | Running |
| `0x02` | Pause (includes pause-reason TLVs) |
| `0x03` | Error (includes error-source + reason TLVs) |
| `0x04` | Homing |
| `0x05` | Inching |

---

## Key Features

### Live Motor Carousel
- The board sends one status frame every 500 ms, for the last requested page only. The visible page stays selected (re-requested every 2 s, so it recovers after a reconnect)
- Each machine's HorizontalPager carousel shows per-motor telemetry: RPM, current (A), motor °C, MOSFET °C, output metres, total power
- Carousel data also embedded in opcode `0x06` running frames for the active motor

### Diagnostics
- Available for all motors on all 4 machines
- Start: `drainTxQueue()` → send opcode `0x04` (SS=`0x01`) with motor ID, direction, control type, speed value, run time
- Carding, Draw Frame and Flyer Tests screens share one input (`DiagnosisControls.kt`): Target RPM slider (150–1350) with a box to type the RPM, and a Run Time slider (20–310 s; the far end, sent as 310, means "infinity")
- The speed TLV (`0x42`) is read by the firmware as **duty %** in Open Loop and as **target RPM** in Closed Loop (full scale 1500 RPM). The app sends `RPM × 100 / 1500` in Open Loop and the exact RPM in Closed Loop
- Lift motors (Flyer/Ring): use `BedDistance` TLV instead of speed/run time
- Live response: opcode `0x05` — RPM, PWM, current, power
- Stop: `drainTxQueue()` → send opcode `0x04` (SS=`0x06`) **3×** for reliability
- `logFetchJob` pauses carousel sends while `isDiagnosing=true` to avoid BT queue flooding

### CSV Logging
- 1 s snapshot interval; `logFetchJob` cycles the motors, giving the page on screen every second turn (about 1 s refresh while logging)
- Files saved to app-private storage; browsable via the **Log Files** drawer item
- Board logging flag toggled via opcode `0x0C`

### Carding Motors (Blow Card)

The Picker Cylinder was removed from the machine, and a Suction Motor was added, so Carding now has 8 motors. BT motor IDs are the carousel / diagnosis / PID / log IDs; the same IDs are used as the error source for a motor fault. CAN addresses are firmware-internal.

| Motor | BT ID | CAN | App setting (range) | Gearbox → motor RPM |
|---|---|---|---|---|
| Carding Cylinder | `0x01` | `0x02` | Cylinder Speed 300–1500 RPM (idle only) | ratio 0.5 → motor = setting × 2 |
| Beater Cylinder | `0x02` | `0x03` | Beater Speed 300–1200 RPM (idle only) | ratio 1 (direct) → motor = setting × 1 |
| Cage | `0x03` | `0x04` | derived from Delivery Speed 2.5–50 m/min | shaft = speed × 1000 ÷ 213.63; motor = shaft × 5 |
| Carding Feed | `0x04` | `0x05` | Card Feed Ratio 0.4–24 | motor = ratio × 50 |
| Beater Feed | `0x05` | `0x06` | Beater Feed 1–11 | motor = level × 120 |
| Coiler | `0x06` | `0x07` | derived from Delivery Speed and the machine's tension-draft knob | ÷194.779 ÷1.656 × 6.91 |
| AF Feed | `0x08` | `0x09` | AF Feed 100–400 RPM (default 100) | motor = setting × 3 |
| Suction Motor | `0x09` | firmware-internal | Suction 100–1200 RPM (default 1000), applies from the next start | motor = setting × 1 |

- The Settings frame carries exactly 8 TLVs (`0x80`–`0x84`, `0x86`, `0x87`, `0x89` suction); the firmware rejects any other count. The old Picker Cylinder TLV (`0x85`) and BT ID `0x07` are retired. AF Feed's BT ID stays `0x08`.
- Beater Cylinder now uses a standard motor board, but the firmware sends the same motor-temp / MOSFET-temp / current / RPM TLVs for every motor, so the app needed no format change.
- The Internal Parameters dialog (Settings → Parameters) shows each derived motor RPM and turns red above the ceiling of the valid range (Cylinder 3000, Beater 1200, AF Feed 1200, others 1450). The Coiler value is an estimate: the tension-draft knob is not sent over Bluetooth, so the nominal 1.02 is used.
- Production length is computed by the firmware (delivery speed integrated over time while running) and sent only when the Production carousel page is requested. The app keeps the last value and shows it as "Pause Length (m)" / "Current Length" on pause and error; it clears when a new run starts. On a motor page the app advances the length itself (delivery speed × time, as the board does) and corrects it whenever a Production frame arrives, so the motor page is not interrupted.
- Firmware must match these limits and ratios (`CYLINDER_GEAR_RATIO 0.5f`, `CheckUserSettings()` ranges). Use `Carding-MainBoard_v9_fixed` or newer; older v9 builds still limit Card Feed Ratio to 20 and Cylinder Speed below the new range.

### Auto-Leveller (Draw Frame only)
- GET current AL settings: opcode `0x13` (SS=`0x01`)
- SAVE AL settings: opcode `0x11` (SS=`0x01`) with TLVs 0x20–0x24 (Kp, Sliver thresholds, target 4–7 g/m; the firmware check must allow the same range)
- Enable/Disable: opcode `0x16`
- Open-loop ADC calibration: opcode `0x04` (SS=`0x05` start / `0x02` stop) → result via opcode `0x15`

### Gearbox Teach-In (Flyer Frame)
- Start (SS=`0x01`) → Stop (SS=`0x02`) → Save Left (SS=`0x03`) / Save Right (SS=`0x04`)
- Board responds with opcode `0x09` containing left + right encoder values

---

## Build

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "C:\Users\Jeeva\AppData\Local\Android\Sdk"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
.\gradlew.bat assembleDebug
```

**APK output:** `app\build\outputs\apk\debug\app-debug.apk`

### Signed release build

```powershell
.\gradlew.bat assembleRelease
```

**APK output:** `app\build\outputs\apk\release\app-release.apk` — signed with the release keystore configured in `app/build.gradle` (`signingConfigs.release`, key file `gen4-release.jks`).

### Tests

```powershell
.\gradlew.bat testDebugUnitTest
```

Runs on the PC, no phone needed: frame parser, Bluetooth session and real screens/navigation against a simulated board (`app/src/test`).

### Runtime Permissions
On first launch Android will prompt:
- **Android 12+:** `BLUETOOTH_CONNECT` + `BLUETOOTH_SCAN`
- **Android 11 and below:** `ACCESS_FINE_LOCATION`

---

## Protocol Reference Document

`Gen4_Spinning_HMI_v8.xlsx` — multi-sheet Excel workbook covering every opcode, TLV type, wire encoding, machine-specific settings, carousel, diagnostics, and AL protocol in full detail.
