# Battery Doctor

Battery Doctor is a native Kotlin/Jetpack Compose battery diagnostics app targeting Android 8.0+.

## What is implemented

- Live battery level, status, power source, temperature, voltage, current, technology and charge counter where exposed by `BatteryManager`.
- Device dashboard for manufacturer/model, Android SDK, ABI, memory, storage, display, uptime and network state.
- Room-backed battery samples and an on-device history chart.
- Health, drain analysis, optimization guidance, recovery-safe messaging and settings screens.
- AMOLED dark Material 3 UI with responsive cards and an animated battery ring.
- Notification permission request for future charging alerts; the app does not silently change system settings.

## Build

Open the project in Android Studio and run the `app` configuration. The project uses compile/target SDK 35, min SDK 26, Java 17, Kotlin 2.0.21 and AGP 8.7.3.

From a machine with Android SDK and JDK 17 configured:

```bash
./gradlew assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions build

`.github/workflows/android-build.yml` runs on pushes and pull requests targeting `main`, and can also be started manually from the **Actions** tab. It installs Temurin JDK 17 and Android SDK platform 35/build-tools 35.0.0, runs `./gradlew assembleDebug`, and publishes `app-debug.apk` as the `battery-doctor-debug-apk` artifact.

To publish this project:

1. Create an empty GitHub repository.
2. In this project directory run `git init`, `git add .`, `git commit -m "Initial Battery Doctor project"`, `git branch -M main`, and `git remote add origin <your-repository-url>`.
3. Push with `git push -u origin main`.
4. Open the repository's **Actions** tab and wait for **Android debug APK** to complete.
5. Open the completed workflow run, scroll to **Artifacts**, and download `battery-doctor-debug-apk`.

Extract the downloaded ZIP, enable **Install unknown apps** for the browser or file manager when Android asks, then open `app-debug.apk` and approve installation. This is a debug APK intended for personal/testing use.

## Accuracy and platform limits

Battery health percentage, design capacity, cycle count, per-app battery attribution and charging-limit control are not universal public Android APIs. Battery Doctor never fabricates these values: it shows `Unavailable` or a qualified explanation when the hardware/OEM does not expose them. Charge-counter values are raw `BatteryManager` readings and are not presented as design capacity. Software calibration can improve percentage reporting but cannot restore chemically degraded lithium-ion capacity.

The app requires no root access, bootloader unlock, account, cloud service, location, Bluetooth, storage, or usage-access permission. Battery history is stored locally in Room.
