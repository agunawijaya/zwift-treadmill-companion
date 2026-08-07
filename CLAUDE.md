# Zwift Treadmill Companion

Android app that turns the phone into a **BLE peripheral** advertising as a standard
**Running Speed and Cadence (RSC) sensor** so apps like Zwift can connect to it as if
the phone were a real treadmill foot-pod. The user enters speed manually (the treadmill
itself transmits nothing); cadence is derived from the user's height-based stride length.

- **Package:** `com.juno.zwifttreadmillcompanion`
- **Display name:** "Treadmill Companion For Zwift"
- **Currently shipped:** `versionCode = 2`, `versionName = "1.0.1"` (see `app/release/`)
- **Author/owner:** agunawijaya (GitHub target when published)

## Repo layout

```
E:\Projects\Zwift Companion\
├── ZwiftTreadmillCompanion\           # The Android project (Gradle root)
│   ├── app\
│   │   ├── build.gradle.kts           # App module config — AdMob ID lives in manifestPlaceholders
│   │   ├── src\main\
│   │   │   ├── AndroidManifest.xml    # Permissions + AdMob meta-data
│   │   │   ├── java\com\juno\zwifttreadmillcompanion\
│   │   │   │   ├── MainActivity.kt    # BLE GATT server, advertising, RSC notifications
│   │   │   │   ├── AppContent.kt      # Top-level Composable: ALL app state lives here
│   │   │   │   ├── MainScreen.kt      # Compose UI: tabs, dashboard, intervals, chart, banner ad
│   │   │   │   └── ui\theme\          # Material 3 theme (Color.kt, Theme.kt, Type.kt)
│   │   │   └── res\                   # drawables, strings, themes, launcher icons
│   │   ├── release\treadmill_companion.apk   # Last shipped APK (1.0.1)
│   │   └── proguard-rules.pro
│   ├── gradle\libs.versions.toml      # Version catalog
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   ├── gradle.properties
│   ├── local.properties               # SDK path — DO NOT COMMIT
│   ├── secrets.properties             # Real AdMob IDs — DO NOT COMMIT (gitignored)
│   ├── secrets.properties.template    # Google's test AdMob IDs — committed
│   ├── CLAUDE.md                      # ← you are here (inside the Gradle root)
│   └── gradlew[.bat]
├── ztc_keystore.jks                   # Release keystore — DO NOT COMMIT
└── Icon.png, Icon_s.png               # Original icon source files
```

## Toolchain

- **AGP** 8.8.1, **Kotlin** 2.0.0, **Compose BOM** 2024.04.01, **Material 3**
- **minSdk** 33 (Android 13 — required for the new `BLUETOOTH_ADVERTISE` runtime permission model)
- **compileSdk / targetSdk** 35
- **JVM target** 11
- **AdMob:** `com.google.android.gms:play-services-ads:24.2.0`

## Build & run

From the `ZwiftTreadmillCompanion/` directory:

```powershell
.\gradlew assembleDebug          # debug APK
.\gradlew assembleRelease        # release APK (signed with DEBUG key — see "Known issues")
.\gradlew installDebug           # install to attached device
```

Or open in Android Studio and Run. Device must be a real phone (BLE peripheral mode
isn't reliably emulated). On first launch Android will prompt for `BLUETOOTH_CONNECT`,
`BLUETOOTH_SCAN`, and `BLUETOOTH_ADVERTISE`.

To verify on Zwift / a sensor inspector:
1. Tap **Connect** → app starts a GATT server and begins BLE advertising.
2. Open Zwift (or nRF Connect) and pair to it as a **Running Speed and Cadence** sensor.
3. Switch to the **Play** tab, hit a speed button (or +/−), and Zwift should start moving.

## How the BLE side works (MainActivity.kt)

The app implements the standard SIG **Running Speed and Cadence Service** (`0x1814`) with:

| Characteristic               | UUID     | Property | Payload |
|------------------------------|----------|----------|---------|
| RSC Measurement              | `0x2A53` | NOTIFY   | 11 bytes: flags (1B) + instant speed (u16 LE, m/s × 256) + cadence (u8, steps/min) + stride length (u16 LE, cm) + total distance (u32 LE, decimeters) |
| RSC Feature                  | `0x2A54` | READ     | 2 bytes — flags `(1<<0) \| (1<<1) \| (1<<2)` = instant stride + total distance + walking/running status |
| Sensor Location              | `0x2A5D` | READ     | `0x01` (Foot) |
| Client Characteristic Config | `0x2902` | R/W      | Descriptor on Measurement; tracks notification-subscribed devices |

Notifications fire every **250 ms** from `startContinuousMeasurement()`. Total distance is
accumulated locally in decimeters (`totalDistanceDecimeter`).

**Cadence formula** (in `AppContent.kt → startRunningIfNeeded` and `startIntervalWorkout`):

```
stride_m   = (height_cm / 100) × 0.415       // Adam Hull formula
cadence    = (speed_mps / stride_m) × 60     // steps per minute
strideUnits = stride_m × 100                 // sent as cm in the RSC payload
```

`res/drawable/cadence_formula_diagram.png` shown on the Connect tab explains this to the user.

## UI structure

`MainScreen.kt` lays out four tabs:

| Tab        | Composable             | Purpose |
|------------|------------------------|---------|
| Connect    | `ConnectTabContent`    | Connect/Disconnect, height input, theme picker, goal type+value, cadence diagram |
| Play       | `DashboardTabContent`  | Live speed/pace/distance/time, speed presets (0, 3, 5, 6, 6.5, 7, 7.5, 8, 9 km/h), ± buttons, Pause/Resume, goal progress bar |
| Interval   | `IntervalTabContent`   | Build interval list (duration min × speed km/h), repeat count or "Repeat Forever", Start/Pause/Stop |
| Reset      | `ResetTabContent`      | Reset dashboard + speed-over-time and pace-over-time line charts (`LineChart`) |

A `BannerAdView` (AdMob) is anchored at the bottom of every tab.

**State model:** every piece of mutable state lives directly in `AppContent` as `rememberSaveable`
or `mutableStateListOf`. There is **no ViewModel, repository, or DI layer.** Callbacks are
plumbed down to `MainScreen` as lambdas. Keep this in mind before suggesting refactors —
the simplicity is intentional for a single-screen app.

## Things to know / quirks

- **`BleEventBus`** (a singleton `MutableSharedFlow<String>` in `MainActivity.kt`) emits log
  strings on BLE state changes but **nothing currently consumes them.** It's plumbed for a
  future status indicator that hasn't been wired up.
- **`TextToSpeech`** is initialized in `MainActivity.onCreate` and shut down in `onDestroy`,
  but is never spoken to. Likely a scaffold for future audio cues (e.g., "interval changed").
- **Screen-on:** `FLAG_KEEP_SCREEN_ON` is set so the display doesn't sleep mid-run.
- **Permissions:** the code only requests S+ permissions (`BLUETOOTH_CONNECT/SCAN/ADVERTISE`);
  `ACCESS_FINE_LOCATION` is declared in the manifest but not runtime-requested. Fine on
  minSdk 33, but if minSdk ever drops below 31 this needs revisiting.
- **AppContent has TWO interval implementations.** `MainScreen.kt` also defines
  `IntervalRunner` (a Composable using `LaunchedEffect`) but it isn't wired in — the active
  path is `AppContent.startIntervalWorkout`. `IntervalRunner` is dead code.
- Two AdMob unit IDs are present in `MainScreen.kt`; the **test** ID is commented out and
  the **production** ID is live.

## Working rules for security-sensitive workflows

Setiap workflow yang menyentuh literal secret (AdMob ID, API key,
credential, apapun yang seharusnya tidak pernah persist di plaintext)
harus mengikuti ini, tanpa kecuali:

1. **Literal secret dilarang jadi variabel di script yang akan disimpan.**
   Kalau script leak-check butuh nilai target, baca dari env var atau
   dari file yang hanya hidup selama sesi (`$env:TEMP` dan `$env:USERPROFILE`
   OK, working directory sesi tidak).
2. **Log tidak boleh echo literal secret.** Ganti dengan hash pendek atau
   token generik ("target tidak ditemukan" / "target ditemukan di N lokasi").
3. **Step terakhir workflow menghapus scaffolding-nya sendiri.** Termasuk:
   script, log, backup pre-scrub, arsip ZIP source. Kalau workflow gagal
   di tengah dan scaffolding disimpan untuk debug, itu keputusan sadar
   dan harus dicatat di DECISIONS.md dengan tanggal ekspirasi.
4. **Definisi "workflow selesai" bukan "repo bersih"** tetapi
   "tidak ada salinan literal di mana pun yang tersentuh workflow — repo
   maupun filesystem lokal — kecuali di brankas yang memang tempatnya
   (AdMob Console, `secrets.properties`, keystore backup folder)."

Referensi kejadian: 2026-08-07, DECISIONS.md.

## Known issues / handover notes

1. **Release signing is the debug key.** `app/build.gradle.kts` sets
   `signingConfig = signingConfigs.getByName("debug")` for the release buildType. The real
   release keystore (`ztc_keystore.jks` at the project root) is used externally (e.g., via
   Android Studio's "Generate Signed Bundle / APK" wizard). The currently published
   `treadmill_companion.apk` was signed that way. **Don't fix this without confirming
   with the owner** — changing the signing config of the published app would break upgrades.
2. **`isMinifyEnabled = false`** for release — no R8/ProGuard shrinking. `proguard-rules.pro`
   is essentially empty.
3. **No tests yet.** `app/src/test/` and `androidTest/` exist but contain only the default
   templates.

## AdMob configuration

Real AdMob IDs are NOT in this repo, by design.

- **Source of truth:** AdMob Console (apps.admob.com). Always retrievable there,
  so these values can never be permanently lost.
- **Working copy:** `secrets.properties` at the Gradle root. Gitignored.
- **Backup:** stored alongside the release keystore, outside the repo.
- **Committed:** `secrets.properties.template` holds Google's official TEST IDs.
  A fresh clone builds and runs without any setup — test ads render instead.

To restore on a new machine: copy `secrets.properties.template` to
`secrets.properties` and replace the two values with the real ones from the
AdMob Console.

Never paste the real IDs into any committed file, including this one.

## Other things that must never be committed

- `ztc_keystore.jks` — the release keystore. Lives outside the repo and is also
  covered by `.gitignore`. Losing it means the app can never be updated on Play.
- `local.properties` — machine-local SDK path.
- `secrets.properties` — see above.
- `**/build/`, `**/.gradle/`, `**/.idea/`, `*.iml`, `*.apk`, `*.aab`

## Environment (SUPER-LENOVO)

**This section describes the owner's machine, not a requirement for building.** Nothing
here is needed to clone and build the project — any machine with a JDK 17 or 21 and an
Android SDK with API 35 will do. It is recorded so that machine-specific paths are
documented in one place and so Claude Code knows where things actually live here.

SUPER-LENOVO is a Windows 11 workstation. Everything Android-related is a portable/ZIP
install under `E:\Applications\Android\` (no admin rights, nothing in `C:\` or
`Program Files`). Full install log: `E:\Applications\Android\SETUP-LOG.md`.

### Tool locations

| What | Where | Version |
|---|---|---|
| Android Studio | `E:\Applications\Android\AndroidStudio\` | Quail 2, 2026.1.2.10 (`AI-261.25134.95.2612.15822958`) |
| JetBrains Runtime (JBR) | `E:\Applications\Android\AndroidStudio\jbr\` | OpenJDK 21.0.10 |
| Android SDK | `E:\Applications\Android\Sdk\` | platform-tools 37.0.0, platforms;android-35, build-tools;35.0.0 |
| Gradle cache | `E:\Applications\Android\GradleCache\` | Gradle 8.10.2 (from the wrapper) |

User-level environment variables: `ANDROID_HOME` and `ANDROID_SDK_ROOT` both point at
`E:\Applications\Android\Sdk`, `JAVA_HOME` at the JBR above, `GRADLE_USER_HOME` at the
Gradle cache. `Sdk\platform-tools` and `Sdk\cmdline-tools\latest\bin` are on the user PATH.

### local.properties

`local.properties` is gitignored, so it never travels with the repo and has to be correct
on each machine. On this one the only line that matters is:

```properties
sdk.dir=E\:\\Applications\\Android\\Sdk
```

The backslashes and the colon must stay escaped: that is Java properties format, not a
Windows path. A wrong `sdk.dir` (it used to say `D:\Android\SDK`, a drive that does not
exist here) is what makes the build fail immediately with an SDK-not-found error.

### About Java 25

Oracle Java 25 is installed system-wide and sits on the system PATH, so
`java -version` in any terminal reports 25. **That is normal and nothing to fix.** It is
left in place deliberately for other tooling.

Gradle 8.10.2 does not support Java 25. Gradle must run on JBR 21, which it does as long
as `JAVA_HOME` points at `E:\Applications\Android\AndroidStudio\jbr`. If a build ever
fails with an unsupported-class-file or Java-version error, check `JAVA_HOME` first
before anything else. For a one-off command-line build:

```powershell
$env:JAVA_HOME = 'E:\Applications\Android\AndroidStudio\jbr'
cd 'E:\Projects\Zwift Companion\ZwiftTreadmillCompanion'
.\gradlew.bat assembleDebug
```

Verified working on 25 July 2026: `BUILD SUCCESSFUL in 4m 18s`, producing
`app\build\outputs\apk\debug\app-debug.apk`.

### Workflow: Android Studio + Claude Code, one folder

There is exactly one working copy, at `E:\Projects\Zwift Companion\`. Both tools point at
it at the same time; nothing is synced, copied, or mirrored between them.

- **Android Studio** does the compiling, running, debugging, device deployment, layout
  preview and profiling. Open the project from
  `E:\Projects\Zwift Companion\ZwiftTreadmillCompanion`.
- **Claude Code** does the editing, refactoring, reading and git work, in that same
  folder.
- After Claude Code changes files, Android Studio picks them up on focus; if it looks
  stale, use File > Sync Project with Gradle Files.
- Do not open the project from anywhere else. The old OneDrive copy at
  `C:\Users\aguna\OneDrive\Projects\Zwift_Companion` is **stale** and must never be copied
  back over `E:\Projects`. It is kept only as a dead archive.

### Signing key

`ztc_keystore.jks` lives at `E:\Projects\Zwift Companion\ztc_keystore.jks`, one level
above the git repo, and `*.jks` is gitignored regardless. A backup copy is at
`E:\Applications\_keystore_backup\ztc_keystore.jks` (verified byte-identical by SHA-256).
Never commit either one.
