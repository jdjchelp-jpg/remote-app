# Universal Remote

Offline-first native Kotlin/Jetpack Compose foundation for local TV and AC control. The app is organized around capability-driven devices and a Connection Doctor that reports discovery and port-probe results without claiming unsupported protocol connectivity.

## Build

Use Android Studio or the included GitHub Actions workflow. The workflow provisions Gradle 8.11.1, runs `./gradlew assembleDebug`, and uploads the APK. The repository includes a headless wrapper shim that delegates to the provisioned/system Gradle executable.

## Safety and scope

No cloud account, telemetry, global trust-all TLS, or remote-control command is enabled by default. Protocol drivers can be added behind `Device` capabilities and scoped per-device security credentials.
