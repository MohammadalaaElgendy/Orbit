# Orbit — Agent & Engineering Guidelines

## 1. Security & Signing Key Isolation
- **Never commit, print, log, move, modify, or delete** local signing files (`android/key.properties`, `android/dev_key.properties`, `**/*.jks`, `**/*.keystore`, `**/*.p12`, `**/*.pfx`).
- `.gitignore` must always ignore `android/key.properties`, `android/dev_key.properties`, `**/*.jks`, `**/*.keystore`, `**/*.p12`, `**/*.pfx`, and `.env`.
- **Strict key isolation in `android/app/build.gradle.kts`:**
  - Official Release (`APP_ENV=release` / default) reads **only** `android/key.properties` (`signingConfigs.release`).
  - Dev Release (`--dart-define=APP_ENV=dev`) reads **only** `android/dev_key.properties` (`signingConfigs.devRelease`) and falls back to `signingConfigs.debug` when absent — it must **never** read `android/key.properties` or the production keystore.
- When uploading GitHub Actions Secrets, always use `gh secret set <NAME>` via UTF-8 `stdin` without trailing newlines and never pass secrets via `--body` or print them to logs.

## 2. GitHub Actions Policy
- **Do NOT add `push` or `pull_request` triggers** to build workflows; keep builds on-demand (`workflow_dispatch`) and on `release: [published]` to conserve Actions minutes.
- `.github/workflows/release-apk.yml` builds all 3 Split APKs (`armeabi-v7a`, `arm64-v8a`, `x86_64`) for `release` or `dev`, uploads them as an Artifact (`retention-days: 14`), attaches `release` APKs to a GitHub Release only when `env == release` and a `tag` is present (never for `dev`), and cleans up temporary keystores/properties in an `if: always()` step.

## 3. Split-per-ABI Standard & Unified `versionCode`
- **Split-per-ABI is the default standard** both locally and on GitHub Actions for `armeabi-v7a`, `arm64-v8a`, and `x86_64` (`isUniversalApk = false`).
- `splits.abi` is configured **after** the `flutter { source = "../.." }` block in `android/app/build.gradle.kts` with `defaultConfig.ndk.abiFilters.clear()` so AGP does not conflict with Flutter Gradle Plugin defaults.
- `versionCodeOverride` is unified across local and CI builds to prevent Android downgrade errors:
  - `armeabi-v7a`: `1000 + flutterVersionCode`
  - `arm64-v8a`: `2000 + flutterVersionCode`
  - `x86_64`: `4000 + flutterVersionCode`
- `flutter build appbundle --release`, `flutter run`, and single-ABI `--target-platform` builds bypass auto-split and use the base `flutterVersionCode`.

## 4. Standard Build Commands
- **Official Release (3 Split APKs → `build/app/outputs/flutter-apk/release/`):**
  ```powershell
  flutter build apk --release
  ```
- **Signed Dev (3 Split APKs → `build/app/outputs/flutter-apk/dev/`):**
  ```powershell
  flutter build apk --release --dart-define=APP_ENV=dev
  ```
- **Play Store App Bundle:**
  ```powershell
  flutter build appbundle --release
  ```
