# CI status

## Current state
GitHub Actions runs on this repository (it is public, which gives unlimited free
Actions minutes). The workflow `.github/workflows/android-ci.yml` runs on every push
and builds the debug APK.

## History / notes for contributors
- Actions was initially blocked at the account level (runs died in ~2s with no logs).
  Making the repository **public** resolved it. If you ever fork to a private repo and
  see 2-second no-log failures again, it's billing/spending-limit — set an Actions
  spending limit + payment method, or keep the repo public.
- First real build surfaced one issue: the **KSP plugin could not be resolved** because
  the `google` repository in `settings.gradle.kts` claimed the `com.google.*` group,
  which is KSP's group id (`com.google.devtools.ksp`). That diverted the KSP
  plugin-marker lookup to Google's Maven (which does not host it) without falling
  through to Maven Central in CI. Fixed by removing `com.google.*` from the Google
  repo's content filter so KSP resolves from Maven Central / the Gradle Plugin Portal.

## How to get the APK
Open the latest green **Android CI** run → **Artifacts** → download
**`wadhakkir-debug-apk`**. Install with `adb install -r app-debug.apk`.

## Local build (optional)
With a JDK 17 + Android SDK installed:
```bash
./gradlew testDebugUnitTest assembleDebug
# -> app/build/outputs/apk/debug/app-debug.apk
```
