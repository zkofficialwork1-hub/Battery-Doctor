# Battery Doctor

Battery Doctor 1.4.0 is a native Kotlin/Jetpack Compose battery diagnostics app targeting Android 8.0+.

The premium visual identity uses a deep-black, charcoal, emerald and white palette, with an adaptive Android launcher icon, Android 13 monochrome icon, and AndroidX SplashScreen branding. Brand credit: **Designed by Zkofficial**.

## What is implemented

- Live battery level, status, power source, temperature, voltage, current, technology and charge counter where exposed by `BatteryManager`.
- Device dashboard for manufacturer/model, Android SDK, ABI, memory, storage, display, uptime and network state.
- Room-backed battery samples and an on-device history chart.
- Health, drain analysis, optimization guidance, recovery-safe messaging and settings screens.
- AMOLED dark Material 3 UI with responsive cards and an animated battery ring.
- Safe optimization guidance opens Android Settings only when the user taps an action; protected settings are never changed silently.
- Reactive battery and screen-state monitoring using Android broadcasts, with local Room migration for existing history.
- Usage Access is optional and powers a clearly labeled foreground-time estimate; it is never transmitted.

## Build

Open the project in Android Studio and run the `app` configuration. The project uses compile/target SDK 35, min SDK 26, Java 17, Kotlin 2.0.21 and AGP 8.7.3.

From a machine with Android SDK and JDK 17 configured:

```bash
./gradlew assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions build

`.github/workflows/android-build.yml` runs on pushes and pull requests targeting `main`, and can also be started manually from the **Actions** tab. It installs Temurin JDK 17 and Android SDK platform 35/build-tools 35.0.0, runs tests/lint/debug and release compilation, verifies that no app-level expiry logic exists, validates the APK, and publishes `app-debug.apk` as the `battery-doctor-1.4.0-standalone-apk` artifact for 30 days. GitHub downloads artifacts as ZIP files: extract the downloaded artifact ZIP first, then install the contained `app-debug.apk`. The artifact retention period is a GitHub Actions storage setting and is not an app trial or expiry.

To publish this project:

1. Create an empty GitHub repository.
2. In this project directory run `git init`, `git add .`, `git commit -m "Initial Battery Doctor project"`, `git branch -M main`, and `git remote add origin <your-repository-url>`.
3. Push with `git push -u origin main`.
4. Open the repository's **Actions** tab and wait for **Android debug APK** to complete.
5. Open the completed workflow run, scroll to **Artifacts**, and download `battery-doctor-debug-apk`.

Extract the downloaded ZIP, enable **Install unknown apps** for the browser or file manager when Android asks, then open `app-debug.apk` and approve installation. This is a debug APK intended for personal/testing use.

## Accuracy and platform limits

Battery health percentage, design capacity, cycle count, per-app battery attribution and charging-limit control are not universal public Android APIs. On Android 13, the public `BatteryManager` API provides live readings and `EXTRA_HEALTH` condition; it does not provide a universal design-capacity/full-charge-capacity pair. Battery Doctor never fabricates these values: it shows `Battery health percentage unavailable on this device.` when the pair is unavailable. Charge-counter values are raw readings and are not presented as design capacity. Software calibration can improve percentage reporting but cannot restore chemically degraded lithium-ion capacity.

The app requires no root access, bootloader unlock, account, cloud service, location, Bluetooth, storage, or network permission. Usage Access is optional and only used after the user enables it in Android Settings. Battery history is stored locally in Room. The manifest disables Android backup because the database contains device diagnostics and no backup/restore flow has been implemented.

## Release metadata

- Application ID: `com.batterydoctor.app`
- Version name: `1.4.0`
- Version code: `4`
- Minimum SDK: 26
- Target SDK: 35

There are no trial, subscription, activation, or time-based app locks. Battery history is retained locally without an app-level 30-day deletion policy, and core features work offline. The repository does not contain the signing key or certificate from any prior release. The GitHub Actions debug APK is installable for testing, but update compatibility with an unknown previously installed release cannot be claimed until the original signing certificate is provided and matches.

Battery health analysis begins immediately from Android battery broadcasts and charge-counter readings when available. A preliminary estimate can be considered after at least 3 hours only when there are at least 4 valid segments spanning charging and discharging with consistent counter data. The target observation window is 18 hours; reaching that time never raises confidence by itself. Invalid, duplicate, incomplete, and physically implausible segments are rejected, and insufficient evidence remains Low confidence.
