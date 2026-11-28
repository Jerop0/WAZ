# Screen inventory and functionality matrix

Audited from code at `2164df8`. Status values: **DONE** (implemented, connected, tested
and verified) · **PARTIAL** · **UI ONLY** · **MISSING** · **BLOCKED**.

> No screen is marked DONE yet: the screens are wired to real persistence and their
> logic is unit-tested, but **none has been run on a device or covered by a UI test.**

## Answers to the owner's direct questions
| Question | Answer today |
|---|---|
| Where do I create a task? | Only as a *goal step*: Today → «إضافة خطوة», or a goal's detail → «إضافة خطوة». A real timed task (time, duration, recurrence, reminder) does **not** exist → WAZ-011. |
| Where do I select a date? | Only a goal's **target date** in the goal editor (Material DatePicker). |
| Where do I select a time? | **Nowhere** → WAZ-012. |
| Where is the schedule / weekly overview? | **Not built** — «وقتي» shows a not-built screen → WAZ-014/015. |
| Where are targets? | «غايتي» tab (permanent). |
| Where do I edit a goal? | Goal detail → ✎; life purpose → ✎ on its card in «غايتي». |
| Where are settings? | Gear icon on every tab, and «المزيد» → الإعدادات. |
| What persists after restart? | Goals/targets, reflections (Room); theme, onboarding flag (DataStore). Not device-verified. |

## Matrix
| Screen | Entry point | User can actually do | Persistence | Hardcoded | Status | Missing |
|---|---|---|---|---|---|---|
| Startup | App launch | Loads prefs, theme, routes to onboarding or Today | DataStore | — | PARTIAL | Device check |
| Onboarding | First launch; Settings → replay | Intro; write life purpose + one long-term goal; skip | Room + DataStore | Intro text (product copy) | PARTIAL | Schedule/notification prefs steps (come with those features) |
| اليوم Today | Tab 1 | See life purpose, today's main goal + why, progress, next steps; complete/reopen; add step; open goal | Room | — | PARTIAL | Timed tasks, today's schedule, worship, alarms, focus, reflection |
| غايتي Purpose hub | Tab 2 | Life purpose, reflections entry, needs-next-step list, expandable goal tree, complete, add goal | Room | — | PARTIAL | Linked tasks in progress (WAZ-010) |
| Goal detail | Tap a goal | Why-chain, steps, complete/reopen, today's goal, reorder, move (picker), archive (2 choices), restore | Room | — | PARTIAL | Linked tasks/activities, history |
| Goal editor | + / ✎ / «إضافة خطوة» | Text, level, parent (picker), priority, target date, today's goal; save waits for success; cancel writes nothing | Room | Generic placeholders | PARTIAL | Milestones as distinct type? (see backlog note) |
| Reflections «لماذا أنا هنا؟» | Purpose hub | Answer/clear 10 optional questions | Room | Question prompts (product copy) | PARTIAL | — |
| Archived goals | Purpose hub → archive icon | List archived, restore | Room | — | PARTIAL | — |
| الإعدادات Settings | Gear on every tab; المزيد | Theme; privacy facts; version; license; replay intro | DataStore | — | PARTIAL | Notifications, scheduling, focus, alarms, export groups |
| المزيد More | Tab 5 | Open Settings; see unbuilt sections (disabled) | — | List | PARTIAL | Zad, Library, Focus, Alarms |
| وقتي My Time | Tab 3 | Nothing (honest not-built screen) | — | — | MISSING | Everything: WAZ-011/012/014/015/016 |
| عبادتي Worship | Tab 4 | Nothing (honest not-built screen) | — | — | MISSING | WAZ-017 |
| Tasks (timed) | — | — | — | — | MISSING | WAZ-011 |
| Date/time pickers for activities | — | — | — | — | MISSING | WAZ-012 |
| Focus Mode | — | — | — | — | MISSING | WAZ-018/019 (math only exists) |
| Alarms | — | — | — | — | MISSING | WAZ-020 |
| Notifications | — | — | — | — | MISSING | WAZ-021 |
| Unlock Moment | — | — | — | — | MISSING | WAZ-022 |
| Rescue My Day | — | — | — | — | MISSING | WAZ-023 |
| Zad | — | — | — | — | MISSING | WAZ-024 |
| Library / PDF | — | — | — | — | MISSING | WAZ-025 |
| Profile | — | — | — | — | MISSING | Part of WAZ-005 |
