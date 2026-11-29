# Android Tooling for WAZ and OpenCode

There is no single universal "Impeccable for APKs" tool. For WAZ (Kotlin + Jetpack Compose), use a small toolchain with separate jobs: agent guidance, visual inspection, automated user journeys and device testing.

| Need | Tool | Use |
|---|---|---|
| Coding-agent guidance | Official Android Skills + Android CLI | Ground OpenCode in current Android workflows |
| Compose visual review | Android Studio Compose UI Check, Preview, Layout Inspector | Adaptive layouts, accessibility, real Compose tree, insets and recomposition |
| Visual regression | Compose Preview Screenshot Testing or compatible Paparazzi/Roborazzi | Compare screens with approved golden images |
| Real UI journeys | Maestro + Maestro Studio | Tap, scroll, type, inspect notifications and exercise flows |
| Device matrix | Firebase Test Lab (later) | Test APKs on multiple real Android device models/API levels |
| Build/package | Gradle + GitHub Actions | Repeatable debug APK, tests and downloadable artifacts |

## 1. Official Android Skills

Repository: https://github.com/android/skills

Android Skills are open SKILL.md instructions. OpenCode discovers project skills in:
- .agents/skills/<name>/SKILL.md
- .opencode/skills/<name>/SKILL.md
- ~/.config/opencode/skills/<name>/SKILL.md

This repo includes .agents/skills/waz-android-engineering/SKILL.md.

On the developer machine:
1. Install/update Android CLI from the official docs.
2. Run android init.
3. Run android skills list and inspect exact available skill names.
4. Install only relevant skills (for example testing setup, adaptive UI, edge-to-edge) into the project.
5. Ensure skill files are discoverable from .agents/skills or .opencode/skills.
6. Restart OpenCode and verify the skills are visible.

Do not install every skill blindly.

References:
- https://developer.android.com/tools/agents/android-cli
- https://developer.android.com/tools/agents/android-skills
- https://github.com/android/skills
- https://opencode.ai/docs/skills

## 2. Android Studio Compose UI Check

Use Android Studio for:
- Compose previews at phone/tablet widths and font scales.
- Preview animations.
- Live Edit.
- Compose UI Check for accessibility/adaptive issues.
- Layout Inspector on a running emulator/device.
- Recomposition tracing when a screen is slow or stale.

This is the closest built-in visual review workflow for Compose. It does not replace human design judgment or owner approval.

References:
- https://developer.android.com/develop/ui/compose/tooling
- https://developer.android.com/develop/ui/compose/tooling/debug

## 3. Screenshot regression testing

Inspect current AGP/Kotlin/Compose/Gradle compatibility before adopting a screenshot plugin. Do not upgrade the build stack only to install a screenshot tool.

Process:
- Create stable previews for empty, populated, loading, error, dark, large-font and RTL states.
- Record owner-approved golden images.
- Validate in the same pinned CI environment.
- Review every changed golden; never auto-accept visual changes.

Official docs:
- https://developer.android.com/training/testing/ui-tests/screenshot
- https://developer.android.com/studio/preview/compose-screenshot-testing

The official Compose Preview screenshot test tooling is experimental; check current compatibility. Paparazzi/Roborazzi are alternatives, but evaluate compatibility with WAZ's exact build versions first.

## 4. Maestro

Maestro is recommended for black-box mobile UI flows on emulator/physical device. It operates on the displayed UI rather than depending on Compose internals.

Useful WAZ flows:
- Onboarding → Today.
- Add a target → add linked task.
- Select free-time hours → schedule task.
- Configure reminder → preview notification.
- Deny notification permission → verify honest disabled state.
- Start Protected Day → complete a required commitment.
- Lock/unlock → verify one reminder.
- Change theme and reminder privacy.

Maestro Studio can inspect visible controls and help author YAML flows.

References:
- https://maestro.dev/
- https://docs.maestro.dev/get-started/supported-platform/android
- https://docs.maestro.dev/maestro-studio

## 5. Firebase Test Lab — later

Consider Firebase Test Lab after core flows stabilize. It can run Android tests across real devices through CI, but requires Firebase/Google Cloud project and service-account setup. Review quotas/costs before enabling.

Reference: https://firebase.google.com/docs/test-lab/android/continuous

## 6. Minimum WAZ build gate

Every code task:
- gradlew.bat testDebugUnitTest assembleDebug
- For instrumentation changes: gradlew.bat assembleDebugAndroidTest and connectedDebugAndroidTest on the configured emulator.
- Inspect lint findings; do not hide new warnings.
- Record APK commit SHA and artifact provenance.

Every UI task:
- Check Arabic RTL and IBM Plex Sans Arabic.
- Check light and dark themes.
- Check 1.0x and large font scale.
- Check small-phone viewport, keyboard and insets.
- Check loading/empty/error/populated states.
- Run screenshot regression or Maestro when configured.
- Verify real notifications, channels, permission screens and lock/unlock on a physical Android device.

A Gradle build proves compilation/package assembly; it does not prove that notifications displayed, apps were blocked or alarms fired.