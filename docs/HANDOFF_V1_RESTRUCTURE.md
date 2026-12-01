# HANDOFF — WADHAKKIR V1 Product Restructure + Hijri Calendar

**Audience:** an implementing agent (any capability level) continuing on `main`.
**Status target for each unit:** `IMPLEMENTED — NOT BUILD-VERIFIED` (owner reviews on-device).
**Golden rules (from `AGENTS.md` + the owner brief):**

- Arabic-first, RTL. English code/comments. Atlantic Fresh design system + semantic
  tokens only — **do not** change the palette, typography, logo, or app icon.
- Work directly on `main`. Commit focused changes, push to `origin/main`. **No branches,
  no PRs.** Do **not** run Gradle/builds/tests/emulators or trigger CI. The owner reviews.
- **Never invent religious content.** No fabricated Quran, hadith, grades, scholar names,
  tafsir, or citations. Build the architecture + empty states; the owner supplies content.
- Room: additive, non-destructive migrations only. Bump version, add `MIGRATION_n_n+1`,
  register it in `ALL_MIGRATIONS`, extend `DatabaseMigrationTest`. **Never** enable
  destructive fallback. Current DB version is **10** → the next change is **11**.
- One unit at a time. Inspect source before editing. Preserve existing user data and
  existing prayer / Quran / Focus / reminder functionality even when navigation changes.

---

## 0. How to use this document

Each work unit below has its own task file under `tasks/V1-xx-*.md` with code-level scope,
exact file paths, DB impact, and acceptance criteria. Execute in the **Execution order**
below (dependencies are real). Move a task `tasks/ → progress/ → review/ → done/` as you go
and keep its Work Log honest (changed files, decisions, what you did NOT verify).

**Blocked-on-owner** items are flagged 🔶. Implement the architecture + empty/placeholder
states and STOP at the point where real content/data/credentials are required. Do not
fabricate to fill the gap. List every blocked item in your final report.

---

## 1. Audit — what exists today (verified against source)

| Area | Reality in the repo (file) | V1 action |
|---|---|---|
| Bottom nav | `navigation/Destinations.kt` `TopDestination` = TODAY/PURPOSE(غايتي)/MY_TIME(وقتي)/FOCUS/MORE | Replace with اليوم/المنشورات/حسن الخلق/النية; move Focus→More |
| Nav graph | `navigation/AppRoot.kt` (single `NavHost`, `openTab()` keeps tab state) | Add Posts/Character/Intention tabs; keep all secondary routes |
| Today | `feature/today/TodayScreen.kt` + `TodayViewModel.kt` | Reorder + simplify (see V1-07) |
| Daily content | `feature/content/data/ContentCatalog.kt` (13 ayat + 8 reflections, `DailyContent`) | Keep ayah; add daily hadith; reminder uses 100-catalog |
| 100 sentences | `feature/reminder/data/SentenceCatalog.kt` (50 intention + 50 hereafter), rotation in `domain/SentenceRotation.kt` | Reuse for تذكير اليوم; NOT the only notification source |
| Reminders/notifications | `feature/reminder/**` — `ReminderAlarmScheduler` (AlarmManager exact+inexact fallback), `ReminderNotifier` (3 channels), Boot/TZ/ExactAlarm receivers, `ReminderDependencies` holder | Extend content selection beyond the 100 sentences (V1-12) |
| Prayer | `feature/prayer/**` — `prayer_time` table (per-day times+done+method+city+coords), `PrayerSchedule` (overdue logic). **Times are user-entered; no automatic calculation, no scheduling.** | Add city selection + automatic calc + advance reminders (V1-11) |
| Quran | `feature/quran/**` — `daily_quran` table tracks pages/ayahs/review only. **No surah text, no reader.** Daily ayah "اقرأ في السياق" opens quran.com externally | Build in-app complete Quran (V1-10, 🔶 dataset) |
| Hadith | **none** | Build library + daily hadith (V1-09, 🔶 dataset) |
| Video/media | **no media dependency** in `gradle/libs.versions.toml` | Add media3 + playback (V1-06) |
| Focus | `feature/focus/**` — foreground service, persistence. Keep as-is under More | Keep (V1-13) |
| Purpose/Time | `feature/purpose/**`, `feature/mytime/**`, `feature/protectedday/**` | Remove from nav; keep code+data (V1-14) |
| DB | `core/data/db/WaDhakkirDatabase.kt` v10, `Migrations.kt` (MIGRATION_1_2…9_10), DI in `core/di/AppContainer.kt` | Add v11 for new content/accountability tables |
| Prefs | `core/data/prefs/AppPrefs.kt` (DataStore) — now includes `hijriAdjustment` | Reuse for feature flags |
| CI | `.github/workflows/android-ci.yml` (build+unit+emulator). versionCode 1 / versionName 0.1.0 in `app/build.gradle.kts` | Add release workflow + downloads/ (V1-15) |

**Architecture conventions to follow (already established):**
- Manual DI: add each repository to `core/di/AppContainer.kt`; pass into ViewModels in
  `AppRoot.kt` via `rememberVm { … }`. No Hilt.
- Screens use `WaScreen`, `WaCard`, `SectionHeader`, `WaPrimaryButton`, `WaEmptyState`,
  `ComingSoonScreen`, tokens via `WaTheme.colors/spacing`. Reuse — do not restyle.
- Pure domain logic (no Android imports) lives in `domain/` and is JVM-unit-tested.
- Arabic digits via `WaDates.formatNumber`. Dates via `WaDates` / `HijriDates`.

---

## 2. Execution order

```
V1-00  Hijri calendar .................... DONE (this commit) — reference only
V1-01  Navigation restructure (4 tabs + More)         [no DB]
V1-02  Content data layer (topics/posts/videos/hadith) [DB v10→v11]   ← backbone
V1-07  Today restructure (uses V1-02 + V1-08)          [no DB]
V1-08  Daily self-accountability data                  [DB v11→v12]
V1-03  Posts (المنشورات)              depends V1-02, V1-06
V1-04  Good Character (حسن الخلق)      depends V1-02, V1-06
V1-05  Intention (النية)              depends V1-02
V1-06  Video architecture + playback  (media3)         [no DB]
V1-09  Hadith library 🔶              depends V1-02
V1-10  Quran complete 🔶                                [DB v12→v13 or bundled asset]
V1-11  Prayer times + reminders                        [DB maybe v→v+1]
V1-12  Notification content engine    depends V1-02, V1-09, V1-10
V1-13  More simplification            depends V1-01
V1-14  Remove old screens/concepts    depends V1-01, V1-07
V1-15  GitHub versioning + releases + downloads/        [CI]
```

Migrations are **sequential**: whoever adds the next table bumps to the next integer and
updates `ALL_MIGRATIONS` + `@Database(version=…)` + `DatabaseMigrationTest`. If two units
are done out of order, renumber so versions stay contiguous and monotonic.

---

## 3. Final navigation reference (target)

**Bottom navigation (exactly 4):** اليوم · المنشورات · حسن الخلق · النية
**More (المزيد):** الإعدادات · الصلاة · القرآن · الأحاديث · التركيز
**Today order:** greeting + Gregorian + Hijri(tap→calendar) · آية اليوم · حديث اليوم ·
غايتنا كلنا (permanent) · تذكير اليوم (rotating) · حاسب نفسك (5 prayers + ورد الأذكار /
أذكار الصباح / أذكار المساء / أذكار النوم / القرآن).
**Posts topics:** الموت والآخرة · التوبة والاستغفار · الرزق والتوكل · (+future).

Suggested icons (existing library): Today `Home`/`WbSunny`, Posts `MenuBook`/`Article`,
Good character `Favorite`/`VolunteerActivism`, Intention `Spa`/`Grass`. Use
`material-icons-extended` (already a dependency).

---

## 4. Content data layer (V1-02) — the backbone, spelled out

This single schema serves Posts, Good Character, Intention, and (optionally) the Hadith
browse list. Keep it **extensible** (topics are data rows, not an enum in a Composable).

**New Room entities** (`feature/content/data/`), migration **v10→v11**:

```kotlin
@Entity(tableName = "content_topic")
data class ContentTopicEntity(
  @PrimaryKey val id: String,       // stable slug e.g. "death_hereafter"
  val section: String,              // "POSTS" | "CHARACTER" | "INTENTION"
  val titleAr: String,
  val sortOrder: Int,
  val enabled: Boolean = true,
)

@Entity(tableName = "content_item")
data class ContentItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val section: String,              // POSTS | CHARACTER | INTENTION
  val topicId: String?,             // FK-by-convention to content_topic.id
  val type: String,                 // ARTICLE | QURAN_EXPLANATION | HADITH_EXPLANATION | VIDEO
  val titleAr: String,
  val bodyAr: String?,              // article/explanation body (owner-supplied)
  val coverAssetPath: String?,      // e.g. "images/..." in assets, nullable
  val authorAr: String?,            // scholar/author attribution, owner-supplied
  val sourceAr: String?,            // source/reference, owner-supplied
  val referenceAr: String?,         // exact verse/hadith reference when applicable
  val gradeAr: String?,             // hadith authenticity grade — ONLY if owner supplies
  val videoAssetPath: String?,      // e.g. "videos/death_hereafter/clip.mp4"
  val videoThumbAssetPath: String?,
  val publishedAtMs: Long,
  val sortOrder: Int = 0,
)
```

- DAO: observe by section, by (section, topicId), by id; topics by section.
- Repository `ContentLibraryRepository` wraps the DAO; add to `AppContainer`.
- **Seeding:** insert the three starter topics (الموت والآخرة=`death_hereafter`,
  التوبة والاستغفار=`repentance_istighfar`, الرزق والتوكل=`provision_trust`) and the
  CHARACTER/INTENTION sections' topic rows **in the migration** (they are structure, not
  religious claims). Insert **zero** content items — owner supplies those. 🔶
- Keep the existing `content` (saved_ayah) table and `ContentCatalog` untouched; this is a
  separate concern.

**Do not** hardcode content bodies in Composables. Screens render whatever rows exist and
show `WaEmptyState` ("لا يوجد محتوى بعد — سيضيفه المشرف") when a section/topic is empty.

---

## 5. Blocked-on-owner (🔶) — decisions required, do not fabricate

1. **Quran text/provider (V1-10).** Options to document, pick one with owner:
   (a) bundle a licensed Hafs `uthmani` JSON dataset (e.g. Tanzil / QUL) in
   `assets/quran/` and load into Room on first run (offline, no network) — **recommended**;
   (b) fetch once from a Quran API and cache. Verify license permits redistribution.
   Do NOT paraphrase or type verses by hand. Until provided, ship the reader shell + an
   honest empty state and keep "اقرأ في السياق" as-is.
2. **Hadith dataset (V1-09).** Needs Arabic text + collection + number + grade + license.
   Document candidates (e.g. a vetted local JSON of a specific collection). Do not present
   any hadith as authentic without a source grade. Ship the browse/daily shell + empty state.
3. **Videos (V1-06/03/04).** Owner places files under `assets/videos/<topic>/`. Two death
   clips already committed at repo-root `videos/` (`Death.mp4`, `Ready for death.mp4`) — see
   V1-06 for the move+wire step and the exact asset paths.
4. **Final wording** of غايتنا كلنا card, topic names, and the Intention concept line.
5. **Prayer calculation method** default per city + whether to add a calc library (V1-11).
6. **Logo/icon** — unchanged for V1 (owner will provide later).

---

## 6. Risks / gotchas specific to this codebase

- `TodayViewModel.state` is a **9-flow `combine`** (vararg → `Array<Any?>`, index-cast).
  Adding inputs means adding to the array and re-indexing carefully. Prefer deriving new
  Today data from the `AppSettings` flow already in the combine, or add a nested `.combine`.
- `AppRoot.openTab()` does `popUpTo(TopDestination.TODAY.route)`. If TODAY stops being the
  start/anchor, update this helper so tab back-stack still collapses to one home.
- Notification cadence: **WorkManager periodic min = 15 min**; for 30–60 min reminders the
  existing `AlarmManager` chain (`ReminderAlarmScheduler` + Boot/TZ/ExactAlarm receivers) is
  the right tool. Reuse it; do not add a permanent service just for reminders.
- Manifest already declares POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM, RECEIVE_BOOT_COMPLETED,
  FOREGROUND_SERVICE(+SPECIAL_USE), USAGE_STATS. Prayer city selection must **not** add any
  location permission — the user types/searches a city; store its coords from a bundled city
  table (`assets/cities.json`), not from GPS.
- `exportSchema = false` currently. If you want migration tests to diff schemas you may set
  it true + configure `room.schemaLocation` (see `tasks/TASK-018`), but that is optional;
  the existing `DatabaseMigrationTest` opens a real SQLite DB and runs migrations.

---

## 7. Done in this commit (V1-00 Hijri calendar)

Reference implementation to mirror for style/wiring:
- `core/time/HijriDates.kt` — Umm al-Qura via `java.time.chrono.HijrahChronology`
  (native since minSdk 26), ±1 day adjustment, Arabic month names, month-grid model. JVM
  tested (`app/src/test/.../core/HijriDatesTest.kt`).
- `core/data/prefs/AppPrefs.kt` — `hijriAdjustment` (−1/0/+1), default 0, clamped.
- Today: Hijri line under the Gregorian date, tappable → calendar
  (`feature/today/TodayScreen.kt`, `TodayViewModel.kt`).
- `feature/hijri/ui/HijriCalendarScreen.kt` — month nav, today highlight, Friday distinct,
  Gregorian under each Hijri day, RTL grid, convention note. Route `Routes.HIJRI_CALENDAR`
  in `Destinations.kt` + `AppRoot.kt`.
- Settings: adjustment control (`feature/settings/SettingsScreen.kt`).
- Recalculates from the device's local date on every recomposition; no stored stale date;
  no network. **Not build-verified** (no Android SDK here).
