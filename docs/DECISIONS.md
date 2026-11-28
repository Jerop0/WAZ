# Architecture Decision Records (ADRs)

Short, dated decisions. Do not reverse these without a new ADR and a strong reason.

## ADR-001 — Native Android (Kotlin + Jetpack Compose)
**Decision:** Build natively in Kotlin with Jetpack Compose + Material 3.
**Why:** The three core engines are Android-native by nature:
- Focus/app-blocking needs `AccessibilityService`, `UsageStatsManager`,
  `SYSTEM_ALERT_WINDOW`, foreground services.
- High Alarm needs `AlarmManager.setAlarmClock`, full-screen intents, boot recovery.
- Notifications need channels and exact scheduling.
Flutter/React Native would require native Kotlin for all of this anyway — paying the
native cost plus a bridge cost. Confirmed by the user.
**Consequence:** Android-only for now. iOS is a separate future effort; it cannot
replicate several of these behaviors and will need its own design.

## ADR-002 — Version set (matched toolchain)
Pinned in `gradle/libs.versions.toml`:
- Gradle wrapper **8.11.1**, AGP **8.7.3**, Kotlin **2.0.21**, KSP **2.0.21-1.0.28**.
- Compose BOM **2024.10.01**, Compose compiler via the Kotlin compose plugin.
- compileSdk/targetSdk **35**, **minSdk 26**.
**Why:** a known-compatible, recent, stable set. KSP and Kotlin versions are coupled.
**Rule:** upgrade as a set, never piecemeal.

## ADR-003 — minSdk 26
**Why:** Notification channels (26), adaptive icons (26), and most focus/alarm APIs
assume 26+. Covers the overwhelming majority of active devices. Going lower would add
compatibility branches for little gain.

## ADR-004 — Manual DI (AppContainer) now, Hilt later
**Decision:** Start with a hand-written `core/di/AppContainer`.
**Why:** Keeps the build simple and approachable for incremental/low-capability
contributors; avoids Hilt+KSP version pitfalls early. Migrating to Hilt is an
optional later task (TASK-020) once the graph grows.

## ADR-005 — Design tokens are centralized and semantic
**Decision:** All color/spacing/typography/shape live in
`core/designsystem/theme`. Screens use semantic roles only, never raw hex/dp.
**Why:** The brief demands one coherent identity (Atlantic Fresh) across the whole
app and a properly designed (not inverted) dark theme. See `DESIGN_SYSTEM.md`.

## ADR-006 — Engine logic is pure and JVM-testable
**Decision:** Timing, scheduling, conflict detection, quiet-hours, dedupe — all live
in `feature/*/domain/` as plain Kotlin with no Android imports.
**Why:** It is the only way to actually TEST the engines in CI (no emulator). Session
state must be derived from stored timestamps, never an in-memory ticker, so it
survives process death. Proven by `FocusSessionMathTest`.

## ADR-007 — Scope is incremental & honest
**Decision:** Ship a working Phase-1 vertical slice; everything else is a tracked
task/epic. Never ship placeholder screens claimed as "done".
**Why:** The combined brief is months of team work. The brief itself forbids faking
builds/tests/completeness. A smaller real foundation + a clear backlog is the honest
path. See `ROADMAP.md`.

## ADR-008 — Internet-safety / content-filtering scope is OUT
Per the brief: no DNS filtering, VPN filtering, porn/content blocking, keylogging,
browser monitoring, or history collection. Focus Mode (voluntary app restriction
during user-scheduled sessions) stays. This is a productivity/worship app, not a
surveillance or web-filtering product.
