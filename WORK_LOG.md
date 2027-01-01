# Gen4 Spinning Kotlin — Work Log
Last updated: 2027-01-01

---

## Project Info
- **Location:** `C:\Users\Jeeva\Desktop\App_Discussion\Gen4_Spinning_Kotlin\`
- **Package:** `com.gen4.spinning`
- **Language:** Kotlin + Jetpack Compose + Material3
- **Min SDK:** 26 (Android 8.0)  |  **Target SDK:** 34  |  **Compile SDK:** 35
- **Architecture:** MVVM — ViewModel + StateFlow + SharedFlow + Coroutines
- **BT Protocol:** RFCOMM Serial over Bluetooth, UUID `00001101-0000-1000-8000-00805F9B34FB`, custom TLV binary frames

---

## Build Command (always use this)
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "C:\Users\Jeeva\AppData\Local\Android\Sdk"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
Set-Location "C:\Users\Jeeva\Desktop\App_Discussion\Gen4_Spinning_Kotlin"
.\gradlew.bat assembleDebug
```
**APK output:** `app\build\outputs\apk\debug\app-debug.apk`  
**Copy to Desktop:**
```powershell
Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "C:\Users\Jeeva\Desktop\Gen4Spinning-debug.apk" -Force
```

---

## Key Paths
| Resource | Path |
|---|---|
| Android SDK | `C:\Users\Jeeva\AppData\Local\Android\Sdk` |
| Java (JBR) | `C:\Program Files\Android\Android Studio\jbr` |
| Gradle 8.9 | `C:\Users\Jeeva\.gradle\wrapper\dists\gradle-8.9-bin\` |
| Company Logo | `C:\Users\Jeeva\Desktop\App_Discussion\logo TM.jpg` → copied to `app\src\main\res\drawable\logo.jpg` |
| Flutter Source | `C:\Users\Jeeva\Desktop\App_Discussion\` (reference only) |

---

## All Kotlin Files Created (43 total)

### Core
| File | Description |
|---|---|
| `core/bt/BtFrame.kt` | `BtFrame`, `Tlv` data classes; `SAVE_RESPONSE_SUCCESS/FAILURE`, `FSC_CONNECT/DISCONN_STRING` constants |
| `core/bt/ConnectionState.kt` | 6-state sealed class; timeout constants: `CONNECT_TIMEOUT_MS=12000`, `FIRST_FRAME_TIMEOUT_MS=5000`, `RECONNECT_WARN_TIMEOUT_MS=3000`, `RECONNECT_LOST_TIMEOUT_MS=15000` |
| `core/bt/FrameCodec.kt` | `parse()`, `build()`, `buildPairedFromPhone()`, `buildReqSettings()`, `buildCarouselRequest()`, `buildPidRequest()`, etc. |
| `core/bt/BtSessionRepository.kt` | Full BT session: connect, reconnect, watchdog, RX/TX loops, frame parsing. Accepts **nullable** `BluetoothAdapter`. |
| `core/protocol/CardingProtocol.kt` | TLV constants for Carding |
| `core/protocol/DfProtocol.kt` | TLV constants for Draw Frame |
| `core/protocol/FlyerProtocol.kt` | TLV constants for Flyer |
| `core/protocol/RingProtocol.kt` | TLV constants for Ring Doubler |

### App Entry
| File | Description |
|---|---|
| `Gen4SpinningApp.kt` | `Application` subclass — creates `BtSessionRepository(adapter?)` |
| `MainActivity.kt` | Requests BT permissions on start; sealed `Screen` class; `AppNavHost` composable |

### UI Theme & Components
| File | Description |
|---|---|
| `ui/theme/Color.kt` | `SpinColors` object: `Blue=#2196F3`, `LightGreen=#8BC34A`, etc. |
| `ui/theme/Theme.kt` | `Gen4SpinningTheme` wrapping Material3 `MaterialTheme` |
| `ui/components/SharedComponents.kt` | `GradientAppBar`, `GradientButton`, `StatusBox`, `SensorIndicator`, `FieldInput`, `SaveBanner`, `SettingsToolbar`, `DisconnectedScreen` |

### Screens
| File | Description |
|---|---|
| `ui/screens/SplashScreen.kt` | White BG, `R.drawable.logo` centered, 2.5s delay then `onDone()` |
| `ui/screens/SelectMachineScreen.kt` | 2-column grid, 4 machine tiles with gradient |
| `ui/screens/BluetoothScreen.kt` | BT toggle switch + Paired Devices button; **all BT calls wrapped in SecurityException try-catch** |
| `ui/screens/SelectDeviceScreen.kt` | Lists bonded devices; `bondedDevices` + `device.name` **wrapped in SecurityException try-catch** |

### Machines — Carding
| File | Description |
|---|---|
| `machines/carding/CardingViewModel.kt` | `CardingSettings` (8 fields), `CardingRunState`, frame dispatch by `frame.info`, 2s save banner |
| `machines/carding/CardingDashboard.kt` | `cardingVmFactory`, 4-tab bottom nav, `DisconnectedScreen` on lost/disconnected |
| `machines/carding/CardingStatusScreen.kt` | `substateLabel()` mapper, running state shows speed + 2 sensors + carousel |
| `machines/carding/CardingCarousel.kt` | `@OptIn(ExperimentalFoundationApi::class)` HorizontalPager, 9 pages, dot indicator |
| `machines/carding/CardingSettingsScreen.kt` | 8 `FieldInput` widgets, `SaveBanner`, `SettingsToolbar` |
| `machines/carding/CardingTestsScreen.kt` | 3 dropdowns (Motor/Control/Direction), 2 sliders, "RUN DIAGNOSE" button |
| `machines/carding/CardingOptionsScreen.kt` | Gearbox 4 buttons + RTF switch + Log switch |

### Machines — Draw Frame
| File | Description |
|---|---|
| `machines/df/DfViewModel.kt` | `DfSettings` (6 fields), `DfRunState`, same pattern as Carding |
| `machines/df/DfDashboard.kt` | `dfVmFactory`, 4-tab bottom nav |
| `machines/df/DfStatusScreen.kt` | ⚠️ **Missing carousel** — see PHASE2_CORRECTIONS.md item #3 |
| `machines/df/DfSettingsScreen.kt` | 6 `FieldInput` widgets |
| `machines/df/DfTestsScreen.kt` | Same as Carding |
| `machines/df/DfOptionsScreen.kt` | Gearbox + RTF + Log |

### Machines — Flyer
| File | Description |
|---|---|
| `machines/flyer/FlyerViewModel.kt` | `FlyerSettings` (13 fields), `FlyerRunState` |
| `machines/flyer/FlyerDashboard.kt` | `flyerVmFactory`, 4-tab bottom nav |
| `machines/flyer/FlyerStatusScreen.kt` | Status display |
| `machines/flyer/FlyerSettingsScreen.kt` | 13 `FieldInput` widgets, `sendResetLengthCounter()` button |
| `machines/flyer/FlyerTestsScreen.kt` | Lift motors: `LiftCommand` dropdown + BedDistance slider instead of Direction |
| `machines/flyer/FlyerOptionsScreen.kt` | Gearbox + RTF + Log |

### Machines — Ring Doubler
| File | Description |
|---|---|
| `machines/ring/RingViewModel.kt` | `RingSettings` (8 fields), `RingRunState` with `weight` field, `calcOutputYarnDia()` |
| `machines/ring/RingDashboard.kt` | `ringVmFactory`, 4-tab bottom nav |
| `machines/ring/RingStatusScreen.kt` | ⚠️ **"Weight" label should be "Doff Percent"** — see PHASE2_CORRECTIONS.md item #4 |
| `machines/ring/RingSettingsScreen.kt` | 8 `FieldInput` widgets |
| `machines/ring/RingTestsScreen.kt` | Lift motors: `LiftCommand` + BedDistance slider |
| `machines/ring/RingOptionsScreen.kt` | Gearbox + RTF + Log |

### Shared
| File | Description |
|---|---|
| `shared/PidScreen.kt` | Kp/Ki/FF/SO float TLVs, request (0x0E) + send (0x0F) |

---

## Gearbox Opcode Reference (corrected from Flutter source)
| Button | Opcode |
|---|---|
| Start | `0x01` |
| Stop | `0x02` |
| Save Left | `0x03` |
| Save Right | `0x04` |

---

## Build Fixes Applied (all resolved)

| # | Problem | Fix |
|---|---|---|
| 1 | `local.properties` had escaped backslashes (`C\:\\`) causing Windows path error | Changed to forward slashes: `sdk.dir=C:/Users/Jeeva/AppData/Local/Android/Sdk` |
| 2 | Missing `gradle.properties` — AndroidX not enabled | Created with `android.useAndroidX=true`, `android.enableJetifier=true` |
| 3 | Missing mipmap launcher icons | Changed manifest to use `@drawable/logo` |
| 4 | `BtSessionRepository.kt:159` — `continue` inside `run {}` inline lambda (experimental feature) | Replaced with `if (null)` check |
| 5 | `ViewModelProvider.Factory` used wrong DSL initializer | Changed all 4 dashboards to `object : ViewModelProvider.Factory { ... }` pattern |
| 6 | `Divider()` deprecated in Material3 | Changed to `HorizontalDivider()` |
| 7 | `PidScreen.kt` — `Spacer` with wrong modifier | Fixed to `Spacer(modifier = Modifier.width(8.dp))` |

---

## Runtime / Crash Fixes Applied (session 2 — APK crash fix)

| # | Problem | Fix |
|---|---|---|
| 1 | **App crashed after splash** — No runtime Bluetooth permission request | Added `registerForActivityResult(RequestMultiplePermissions)` in `MainActivity.onCreate()` — requests `BLUETOOTH_CONNECT` + `BLUETOOTH_SCAN` (Android 12+) or `ACCESS_FINE_LOCATION` (Android 11 and below) |
| 2 | `adapter.isEnabled` throws `SecurityException` on Android 12+ | Wrapped in try-catch in `BluetoothScreen.kt` via `btIsEnabled()` helper |
| 3 | `adapter.bondedDevices` throws `SecurityException` | Wrapped in try-catch in `SelectDeviceScreen.kt` |
| 4 | `device.name` throws `SecurityException` | Wrapped in try-catch in `SelectDeviceScreen.kt` and `BtSessionRepository.kt` |
| 5 | `BluetoothAdapter.getDefaultAdapter()` deprecated + potential NPE | Removed — `Gen4SpinningApp` now uses `(getSystemService(...) as? BluetoothManager)?.adapter` |
| 6 | `BtSessionRepository` had non-nullable `BluetoothAdapter` parameter | Changed to nullable `BluetoothAdapter?`, all usages null-guarded |
| 7 | `cancelDiscovery()` throws `SecurityException` | Wrapped in try-catch in `BtSessionRepository.kt` |
| 8 | Missing `ACCESS_FINE_LOCATION` for Android 11 and below BT scanning | Added to `AndroidManifest.xml` with `maxSdkVersion="30"` |
| 9 | `BLUETOOTH_SCAN` could trigger location warning | Added `android:usesPermissionFlags="neverForLocation"` |
| 10 | Theme missing explicit window attributes | Added `windowBackground`, `windowNoTitle`, etc. to `themes.xml` |

---

## First Launch Behavior (expected)
1. Android shows a permission dialog: **"Allow Gen4 Spinning to access nearby devices?"**
2. User taps **Allow** (or **Allow while using app**)
3. App proceeds normally — logo splash → machine select → Bluetooth → connect

---

---

## Phase 2 Session Log — 2026-05-22 to 2026-05-27

### Session 2026-05-22 (commits: e0df65c, 5ecaea6)
- Settings blank on connect: all data classes now use empty string defaults; `resetToDefaults()` restores original values
- DfStatusScreen: Length + Delivery side-by-side; AL Sensor as StatusBox; pause state shows pauseLength + reason
- DfCarousel: 2×2 grid per motor card (RPM + Current top, Motor°C + MOSFET°C bottom)
- All carousels (DF, Carding, Flyer): `fillMaxSize` + `weight(1f)`; blue→green diagonal gradient Box; white text rows
- StatusBox: optional `valueColor` parameter added
- AL Sensor indicators: green = ON, red = OFF in running + paused states
- Carding sensors: "Open/Blocked" StatusBox rows replacing SensorIndicator dots
- AL Calibration: START/STOP + progress + avg ADC result in DfOptionsScreen
- SelectMachine: tiles centered vertically; `popUpTo(inclusive=true)` clears back stack on connect

### Session 2026-05-23 (commit: 7e640d4)
- Settings: editable only when machine is Idle (all 4 machines)
- DfAlSettings added (kp, sliver4/5/6, target) with GET + SAVE + AL calibration
- All carousels redesigned: `wrapContentHeight`, `Arrangement.Top`, white + Bold labels, 20sp title
- CardingCarousel: SensorDot text Bold
- RingCarousel: Surface → fillMaxWidth; all motor pages use StatusBox pairs (RPM+Current, Motor°C+MOSFET°C)
- FlyerCarousel: Production page shows layers, Lift L/R values
- SelectMachineScreen: hamburger icon → ModalNavigationDrawer with "Log Files" NavigationDrawerItem
- MainActivity: routes `onNavigateLogs` to SelectMachineScreen

### Session 2026-05-26 (commits: 8947a25, 8b32c55, b99f1dc)
**Logging (8947a25):**
- Log interval: 5s → 1s for all 4 machines
- `logFetchJob` added to all 4 ViewModels: background coroutine cycles all motor IDs at 400ms intervals while logging is active (later reduced to 200ms — see 2026-06-03)
- `writeLogSnapshot()` refactored to iterate full motor list (not just carousel-visited motors)
- All motors logged from first second; data = `emptyMap()` until firmware responds

**Running screen layout (8b32c55, b99f1dc):**
- All 4 status screens: running branch uses compact `Column` (natural height) at top + `Spacer(weight(1f))` then → fixed `Spacer(114.dp)` between status boxes and carousel
- Carousel pushed to bottom; dots indicator below carousel
- Non-running branch unchanged (keeps `fillMaxWidth.weight(1f)` style)
- DfCarousel + all carousels: `HorizontalPager` uses `wrapContentHeight`; `Box` wrapper removed; `Arrangement.Top`
- StatusBox padding: vertical 6→14dp (slightly taller)
- Carousel cards: `Spacer(76.dp)` at bottom of each card Column (+2cm height)
- Bottom spacer: `Spacer(38.dp)` = 1cm gap below carousel

### Session 2026-05-27 (commit: 7e387a7)
**Diagnosis fix — all 4 machines:**
- Root cause: `logFetchJob` flooded BT tx queue with carousel requests (0x07) during diagnosis, delaying/interfering with diagnosis start (0x04,0x01) and stop (0x04,0x06) commands
- `BtSessionRepository.drainTxQueue()` added: flushes `txChannel` before critical commands
- `sendDiagnostic()`: calls `drainTxQueue()` before sending start frame (**later removed — see 2026-06-03**)
- `sendStopDiagnosis()`: calls `drainTxQueue()` then sends stop frame 3× for reliability
- `logFetchJob` (all 4 ViewModels): checks `_diagnosisState.value.isDiagnosing` each cycle; skips carousel sends while diagnosis is active

### Session 2026-05-30
**Repo cleanup:**
- Removed `gen_hmi.py` from the repository — it is a standalone Python script for generating the HMI BT Protocol Excel workbook and is not part of the Android app build. The generated Excel file (`Gen4_HMI_BT_Protocol.xlsx`) already exists in the repo; the script is no longer needed here.
- Updated `README.md` with a full, accurate project description covering architecture, project structure, BT protocol, all machines, build instructions, and feature summary.

### Session 2026-06-03 (commit: 1a42682)
**Diagnosis stop/start race condition fix — all 4 machines:**
- Root cause found: `drainTxQueue()` inside `sendDiagnostic()` was draining the 3 stop frames that had just been queued by `sendStopDiagnosis()` when the user pressed Stop → Run rapidly. Firmware never received stop; motor kept running from previous diagnosis.
- **Removed `drainTxQueue()` from `sendDiagnostic()`** in all 4 ViewModels (DF, Carding, Flyer, Ring).
- **Added `stopAndClearDiagnosis()`** to all 4 ViewModels: drains queue → sends 3× stop frame → `delay(600ms)` → clears `_diagnosisState`. The 600ms delay holds the result screen visible while stop frames are transmitted, preventing any re-start race.
- All 4 test screens (`DfTestsScreen`, `CardingTestsScreen`, `FlyerTestsScreen`, `RingTestsScreen`): Stop button now calls `vm.stopAndClearDiagnosis()` instead of `vm.sendStopDiagnosis(); vm.clearDiagnosis()`.

**Carousel refresh speed:**
- `logFetchJob` inter-motor delay reduced from **400ms → 200ms** in all 4 ViewModels.
- Refresh cycle times: DF/Ring 1.6s→0.8s, Flyer 2.8s→1.4s, Carding 3.6s→1.8s.

**Log file UX — LogsScreen.kt:**
- **Open in Excel:** tap any file row → `Intent.ACTION_VIEW` with `text/csv` MIME type; fallback to `application/vnd.ms-excel` if no CSV handler; toast if no app found.
- **Save to Downloads:** new green Download icon → copies file to device Downloads folder using `MediaStore.Downloads` (Android 10+) with direct `Environment.DIRECTORY_DOWNLOADS` copy fallback for Android 8–9. Toast on success/failure.
- **Share button** retained (blue icon, `ACTION_SEND` share sheet).
- **Delete button** retained (red icon, confirmation dialog).

### Session 2026-06-11 (commit: 8cba228)
**Diagnosis stuck / motor keeps spinning after Stop — all 4 machines:**
- Symptom: pressing Stop Diagnosis sometimes left the motor rotating; machine went to "Unknown" state and would not run the main machine until a power-cycle or BT reconnect. Only happened on longer diagnoses.
- Root cause found in `BtSessionRepository`: the connection watchdog only refreshed `lastMcStateMs` when a `0x06` run-state heartbeat arrived. But while a diagnosis runs the machine **pauses the 0x06 heartbeat and streams `0x05` diagnosis-response frames instead**. So the watchdog saw "silence": at `RECONNECT_WARN_TIMEOUT_MS` (3s) it flipped to Reconnecting, and at `RECONNECT_LOST_TIMEOUT_MS` (15s) it tore down the socket → state Lost. Once Lost, `sendFrame()` returns false, so the 3× stop frames were never transmitted; firmware stayed in diagnosis with the motor spinning.
- **Fix:** in `processRawReceive()`, move the `lastMcStateMs = now` update (and Reconnecting→Connected recovery) out of the `info == 0x06` block so **any valid inbound frame refreshes liveness** — including `0x05`. Single change in the shared repository fixes all 4 machines.

**Signed release builds — `app/build.gradle`:**
- `assembleRelease` previously emitted `app-release-unsigned.apk`, which Android rejects ("package appears to be invalid").
- Added `signingConfigs.release` (keystore `gen4-release.jks`, alias `gen4`) and applied it to the release build type → output is now signed `app-release.apk`.
- Keystore is gitignored (`*.jks`) and kept local only; must be backed up and reused for all future updates (same-key requirement). Switching from the old debug key requires uninstalling the previously-installed debug build first (signature-conflict).

---

## APK Version History
| Version | Date | Key changes |
|---------|------|-------------|
| v1–v9 | 2026-04-27 | Phase 1: initial port, crash fixes, BT, all 4 machines |
| v10–v13 | 2026-05-22–23 | Phase 2: AL settings, sensors, carousel redesign, drawer |
| v14 | 2026-05-23 | logFetchJob + 1s interval + carousel bottom layout |
| v15 | 2026-05-26 | Carousel position + all motors logged from start |
| v16 | 2026-05-26 | Layout: Spacer(weight(1f)) → carousel at bottom all 4 machines |
| v17 | 2026-05-26 | Spacing: 3cm gap + 2cm taller carousel cards + 1cm bottom gap |
| v18 | 2026-05-27 | Diagnosis fix: drainTxQueue + logFetchJob pause + stop 3× |
| v19 | 2026-06-03 | Diagnosis stop race fix; carousel 200ms; LogsScreen open/download/share |
| v20 | 2026-06-11 | BT watchdog: any frame (incl. 0x05) keeps link alive during diagnosis; signed release APK |

---

## Phase 2 Corrections Still Needed
See `PHASE2_CORRECTIONS.md` for full details. Key items:

**Fixed in Phase 2 (all done):**
1. ✅ Substate enum corrected (Pause=0x02, Error=0x03, Homing=0x04)
2. ✅ Error/Pause/Homing sub-UI added to all 4 status screens
3. ✅ DrawFrame carousel (`DfCarousel.kt`) — 4 pages
4. ✅ Ring "Doff Percent" label
5. ✅ Sensor "Open/Blocked" text with color
6. ✅ Drawer menu: "Log Files" + "Exit App" in all dashboards + SelectMachineScreen
7. ✅ AL Settings + Calibration (Draw Frame)
8. ✅ CSV logging: 1s interval, all motors, logFetchJob
9. ✅ Running layout: status top + 3cm gap + carousel
10. ✅ Diagnosis start/stop reliability (drainTxQueue)

**Fixed in session 2026-06-03:**
11. ✅ Diagnosis stop/start race condition (stopAndClearDiagnosis + 600ms delay)
12. ✅ Carousel refresh rate (logFetchJob 400ms → 200ms per motor)
13. ✅ LogsScreen: tap-to-open in Excel, Download to device, Share

**Fixed in session 2026-06-11:**
14. ✅ Diagnosis stuck / motor keeps spinning after Stop — watchdog now treats any inbound frame (incl. 0x05 diagnosis frames) as keeping the BT link alive, so the socket is no longer torn down mid-diagnosis
15. ✅ Release builds signed (`signingConfigs.release`) → installable `app-release.apk`

**Fixed in sessions 2026-07-16 → 2026-11-23:**
16. ✅ Demo Mode ("No Bluetooth") button and `enterDemoMode()` removed
17. ✅ Flyer pause reason codes matched to firmware (`2` Front Sliver Cut, `4` Lapping, `5` Back Sliver Cut; `3` unused) — back-cut pauses no longer show "Unknown". HMI reference Excel corrected to the same codes
18. ✅ Flyer lift indicator now animates (600 ms tween) and shows in both Homing and Running; Production carousel card no longer repeats Layers / Lift L / Lift R
19. ✅ Carding hardware sync (Picker Cylinder removed, Beater on a standard board):
    - Picker Cylinder removed everywhere (setting, carousel page, Tests/PID lists, logging, TLV `0x85`, BT ID `0x07`); Settings frame is now 7 TLVs
    - AF Feed BT motor ID stays `0x08` (confirmed against firmware `BT_Machine.h`); `8 → "AF Feed"` added to the error-source map
    - Beater inverter→standard needed no app change (firmware sends the same TLVs for every motor)
    - Ranges / defaults: Cylinder 300–1500 RPM (default 1000), Beater 300–1200 (default 1200), Card Feed Ratio 0.4–24, AF Feed 100–400 RPM (default 100)
20. ✅ Carding Internal Parameters dialog corrected: Cylinder ×2 (ratio 0.5, ceiling 3000), Beater ×1 (ceiling 1200), Cage ×5 (was wrongly ×6.91), Coiler uses nominal tension draft 1.02 (was wrongly using Card Feed Ratio), AF Feed Motor RPM = setting × 3 added (ceiling 1200)
21. ✅ Carding pause/error screens show "Pause Length (m)" / "Current Length": last production length is kept through Idle/Pause/Error and cleared on a new run; background Production polling while running (`requestCarouselPage`)
22. ✅ Diagnosis: Carding, Draw Frame and Flyer Tests screens share `DiagnosisControls.kt` — Target RPM slider (150–1350) with typed box, Run Time slider 20–310 s (310 = infinity). Open Loop sends duty % (`RPM × 100 / 1500`), Closed Loop sends the exact RPM — Draw Frame and Flyer previously sent the raw 0–100 % in Closed Loop
23. ✅ Flyer Options: RTF receive shows "Settings received", RTF send shows "Settings saved successfully" (failures: "Settings not received" / "Save failed")

**Changed in sessions 2026-11-23 → 2026-12-18 (commit `a6a87cf`):**
24. ✅ Carding live values no longer freeze: the visible motor page stays selected; production length is advanced in the app and corrected by Production frames
25. ✅ Carding Suction Motor: setting TLV `0x89` (100–1200, default 1000), BT ID `0x09`, 9th carousel page, Tests/PID/error names; Settings frame is now 8 TLVs
26. ✅ Draw Frame AL target range 4–7 g/m
27. ✅ HMI reference Excel updated to match

**Fixed on 2026-12-23 (tested against a simulated board only; machine check pending):**
28. Flyer screen changing to Draw Frame: leaving a dashboard did not remove it from the navigation history, so Back revealed the old one. Dashboards now replace the whole history, and each link is tied to its machine
29. Motor status stuck: the same hidden dashboards kept sending page requests to the connected board
30. Bluetooth session rewritten: old, late and failed links are always closed and cannot affect a new one; per-session TX queue; 50 ms gap between frames; pairing frame repeated until the board answers
31. `FrameStreamParser`: a damaged frame costs only itself instead of the good frames after it
32. Logging gives the visible page every second turn; Back needs two presses to leave a dashboard
33. First automated tests (19) in `app/src/test`
- To go back to the version before items 28–33: commit `a6a87cf`

**Changed on 2027-01-01:**
34. Flyer error source names match the firmware (`BT_Machine.h`): 8 Lift Left, 9 Lift Right (were shown as "Unknown"), plus 5 Drafting, 6 Winding, 7 Lift
35. HMI reference Excel: connection rules, carousel timing, logging cycle, firmware notes

**Firmware update (OTA), branch `OTA`, 2027-01-01:**
36. Firmware Update screen from the GEN4_OTA kit added (menu on Select Machine)
37. Fixed: a finished update was reported as failed when Bluetooth dropped during the board's restart
38. Fixed: picking a very large file could fill the phone's memory; server and Bluetooth errors now in plain words
39. Bluetooth list refreshes when returning from the phone settings, and says when Bluetooth is off
40. Checked with automated tests and against the kit's `bootloader.bin` in an emulator (full 82 KB Draw Frame image, also with lost bytes). **Not yet on a phone with a real board**
- To do: server address in `MANIFEST_URL`; create the signing key; program the bootloader on a board

**Open items / notes:**
- Draw Frame firmware (`BT_Machine.c` line 290) still rejects an AL target of exactly 7: `>= 7.0f` should be `> 7.0f`
- Ring Doubler live carousel not checked against firmware (source not available)
- Firmware must match the app: `CYLINDER_GEAR_RATIO 0.5f`, `CheckUserSettings()` ranges (use `Carding-MainBoard_v9_fixed` or newer), Cage/Carding Feed current conversion
- `CYLINDER_FEED_GB` is 50 in firmware but the mechanical spec sheet says 120 — unresolved, app mirrors the firmware (×50)
- Firmware only sends production length when the Production page is requested, and not in pause/error frames; adding it to those frames would make the pause/error length exact and survive a reconnect
- Carding diagnosis reply for the Carding Cylinder is built from `R[0]` while its live data lands in `ER[0]` — RPM/current may read 0 for the Cylinder (firmware issue)
- Draw Frame and Flyer closed-loop diagnosis convention verified against Draw Frame firmware and the old Flutter app only; no Flyer firmware was available
- Ring: Reset Grams Per Spindle button (opcode 0x0A)
- Ring: Tilt bar lift animation in status screen (FlyerStatusScreen has it; Ring still pending)

---

## ViewModel Factory Pattern Used
```kotlin
fun cardingVmFactory(repository: BtSessionRepository) =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CardingViewModel(repository) as T
    }
```
Same pattern for `dfVmFactory`, `flyerVmFactory`, `ringVmFactory`.

---

## Frame Opcode Reference
| Opcode | Direction | Meaning |
|---|---|---|
| `0x01` | Phone→MC | Paired from phone |
| `0x02` | MC→Phone | Settings response |
| `0x06` | MC→Phone | Run state (heartbeat) |
| `0x07` | MC→Phone | Carousel motor data |
| `0x08` | Phone→MC | Request settings |
| `0x09` | Phone→MC | Save settings |
| `0x0A` | Phone→MC | Reset length counter (Flyer) / Reset grams (Ring) |
| `0x0B` | Phone→MC | Gearbox command |
| `0x0C` | Phone→MC | RTF toggle |
| `0x0D` | Phone→MC | Log toggle |
| `0x0E` | MC→Phone | PID response |
| `0x0F` | Phone→MC | Send PID values |
| `0x10` | Phone→MC | Carousel request |
| `0x11` | Phone→MC | Diagnostic run |
