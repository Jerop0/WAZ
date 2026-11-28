# Repository audit

**Date:** 2026-11-28
**Auditor:** initial engineering pass

## Finding: the repository was empty (greenfield)

The brief was written as if an existing وَذَكِّر app needed auditing, redesigning
and preserving ("preserve working functionality", "do not remove Focus Mode",
"inspect existing authentication, storage, data models"). **None of that existed.**

Verified facts at audit time:
- `git log` — no commits; the working branch had no history.
- Working tree — only `.git/`, no source.
- Remote `github.com/Jerop0/WAZ` via GitHub API — **zero branches, zero commits**.

Conclusion: this is a **greenfield** project. The user confirmed: "repo is totally
clean you will build everything from 0."

## Toolchain available in the build/CI container

| Tool | Status |
|------|--------|
| JDK | 21 (local). CI uses Temurin **17** for AGP compatibility. |
| Gradle | 8.14.3 local; project **wrapper pinned to 8.11.1**. |
| Android SDK | **Not present locally.** `dl.google.com` (Google Maven) is blocked by the container egress proxy, so AGP cannot resolve and the APK cannot be built locally. |
| services.gradle.org | Reachable (wrapper download works). |
| GitHub Actions | The real build/verification path. No proxy restriction there. |

**Implication:** the Android build is validated in GitHub Actions, not locally. Pure
JVM logic (the `domain/` layer) is the part that could be reasoned about directly;
everything else is proven by CI.

## Consequences for the plan
- No migration/data-preservation concerns — nothing to migrate.
- Every "redesign an existing screen" instruction becomes "design the screen."
- Scope had to be made honest: the full brief is months of work. This session
  delivers a compiling Phase-1 foundation plus a complete task backlog and handoff
  system so the work can continue incrementally without redoing anything.
