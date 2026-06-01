# Zwift Treadmill Companion

Turn your Android phone into a Bluetooth Low Energy **Running Speed and Cadence
(RSC) sensor** so apps like [Zwift](https://zwift.com) can treat it as a treadmill
foot-pod. You enter your treadmill's speed manually on-screen; the app does the
math (stride length, cadence, total distance) and broadcasts it over BLE in the
standard RSC profile.

Built for runners whose treadmills don't transmit speed data of their own.

## Features

- **Standards-compliant BLE peripheral** — implements the SIG Running Speed and
  Cadence Service (UUID `0x1814`) with the Measurement, Feature, and Sensor
  Location characteristics. Any RSC-aware app (Zwift, nRF Connect, Wahoo,
  Garmin Connect, etc.) can pair with it.
- **Manual speed control** — preset buttons for common treadmill speeds
  (0, 3, 5, 6, 6.5, 7, 7.5, 8, 9 km/h) plus ±0.1 km/h fine-tuning.
- **Cadence derived from your height** — enter your height once; the app uses
  the standard `stride = height × 0.00415` formula to compute live cadence
  from current speed.
- **Goal tracking** — set a distance (km) or time (min) target with a progress
  bar on the dashboard.
- **Interval workouts** — define a sequence of `(duration min, speed km/h)`
  steps with a repeat count or run-forever toggle. Pause/Resume/Stop controls.
- **History charts** — line graphs of speed and pace over the session.
- **Light / dark / system theme.**
- **Pause/Resume** to handle real-life interruptions without losing your stats.

## Requirements

- Android **13 (API 33)** or higher — the app uses the modern runtime
  Bluetooth permission model (`BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`,
  `BLUETOOTH_SCAN`) and requires BLE peripheral mode on the device.
- A real phone (BLE advertising is not reliably supported on emulators).

## Building from source

```sh
git clone https://github.com/agunawijaya/zwift-treadmill-companion.git
cd zwift-treadmill-companion

# debug build:
./gradlew assembleDebug

# release build (currently signed with the debug key — see "Release signing"):
./gradlew assembleRelease

# install to a connected device:
./gradlew installDebug
```

Or just open the project in **Android Studio** and Run. The Gradle wrapper
will fetch everything it needs.

### AdMob configuration

The app shows an AdMob banner at the bottom of every tab. Out of the box it
uses Google's official **test** AdMob IDs, so anyone who clones the repo can
build and run it without an AdMob account.

To plug in your own AdMob unit, copy the template and edit it:

```sh
cp secrets.properties.template secrets.properties
# then edit secrets.properties with your real IDs
```

`secrets.properties` is gitignored. The values are read by
`app/build.gradle.kts` and exposed via `manifestPlaceholders` and
`BuildConfig.ADMOB_BANNER_AD_UNIT_ID`.

## How to use it with Zwift

1. Launch the app and grant the Bluetooth permissions when prompted.
2. On the **Connect** tab: enter your height in cm, then tap **Connect**.
   The phone begins advertising as a BLE RSC sensor.
3. In Zwift's pairing screen, find the device under **Cadence / Speed**
   sensors and pair it as a Running Speed and Cadence source.
4. Switch to the **Play** tab. Tap a speed button (or use **+ / −**) every
   time you change your treadmill's speed. The app pushes the new value to
   Zwift continuously (every 250 ms).
5. Use **Pause** during breaks; the app stops transmitting movement without
   resetting your session stats.

## How it works (technical brief)

- `MainActivity.kt` opens a `BluetoothGattServer`, registers the RSC service,
  and starts BLE advertising.
- The **Measurement** characteristic (`0x2A53`) sends 11-byte notifications
  every 250 ms: `flags(1) + instant speed (m/s × 256, u16 LE) + cadence (u8)
  + stride length (cm, u16 LE) + total distance (decimeters, u32 LE)`.
- The **Feature** characteristic advertises support for instantaneous stride
  length, total distance, and walking/running status.
- The **Sensor Location** characteristic reports `0x01` (Foot).

All UI state lives in `AppContent.kt` (no ViewModel layer); the UI tree is in
`MainScreen.kt`.

## Tech stack

- **Kotlin** 2.0.0
- **Jetpack Compose** + **Material 3** (Compose BOM 2024.04.01)
- **Android Gradle Plugin** 8.8.1, **Gradle Wrapper**
- **Google Mobile Ads SDK** 24.2.0
- `minSdk` 33 / `compileSdk` 35 / `targetSdk` 35 / JVM target 11

## Permissions

| Permission | Why |
|---|---|
| `BLUETOOTH_ADVERTISE` | To advertise the phone as a BLE peripheral |
| `BLUETOOTH_CONNECT` | To accept GATT connections from Zwift |
| `BLUETOOTH_SCAN` | Required by the platform alongside the above on Android 12+ |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `AD_ID` | AdMob banner |
| `VIBRATE` | Haptic feedback when tapping speed buttons |

No location data, no analytics, no account.

## Release signing

The current `app/build.gradle.kts` wires the release build to the **debug**
signing config. The published `1.0.1` build was signed externally with a
keystore that is not part of this repository. If you fork the project and
want to publish your own build, you'll need to add your own
`signingConfigs.release` block and supply your own keystore.

## License

[MIT](./LICENSE) © 2026 agunawijaya
