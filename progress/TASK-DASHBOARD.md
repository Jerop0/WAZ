# TASK DASHBOARD: read, check, approve

Source request: `research/dashboard/PROMPT.md` (not committed). The work is on a copy with its own database. The live dashboard and the
live database were not touched, and nothing is deployed.

| No. | Task | State |
|---|---|---|
| 1 | One list of every text | DONE, tested (`TextBook`, `AppTexts`) |
| 2 | Approval | DONE, tested (`Approvals`, migration 011). The switch «أظهر للناس ما وافقت عليه فقط» covers the lines only, see Decisions |
| 3 | Who may approve | DONE, tested (`Auth`, «المستخدمون») |
| 4 | The look and the words | WRITTEN, waits for the pictures |
| 5 | Search and filters | Server DONE, tested. Page WRITTEN, waits for the pictures |
| 6 | Review | Server DONE, tested. Page WRITTEN, waits for the pictures |
| 7 | Edit and add | Server DONE, tested (`TextEditor`). Page WRITTEN, not yet walked through |
| 8 | As it looks on the phone | WRITTEN, waits for the pictures |
| 9 | The explanation | WRITTEN, the film is not recorded |
| 10 | Nothing of today's dashboard is lost | DONE, tested: the inventory below |
| 11 | The texts that are only inside the app | DONE, tested |
| 12 | Tests, pictures, putting it live | Server tests DONE. Pictures, keyboard walk, 200 % letters, the owner's yes and the deployment are OPEN |

## The counts

Counted from the files of the repository, with an empty database. The page always shows the real ones.

| Group | Count | The prompt says |
|---|---|---|
| النوايا | 69 | 69 |
| أسماء الله | 99 | 99 |
| الفوائد والأذكار | 120 | 123 |
| المنشورات | 60 + the table `posts` | 60 + posts |
| أقوال العلماء | 73 | 73 |
| الأحاديث | 80 | 80 |
| الأذكار والصيام | 149 (132 chapters, 8 secrets, 9 rules) | 149 |
| in no group, under «كل شيء» | 34 | not named |

- **424 or 421.** The import package has 424 records, the file bundled in the app 421. The three others are `np_003_how_computed`,
  `sd_003_duha_window` and `sd_009_ishraq`: their only source is a website, so `tools/content/build_lines.py` leaves them out of the app.
  Where the package was imported they are in the list, and «الفوائد والأذكار» has 123.
- **The 34.** The texts of the app that the prompt does not name: the hadiths of the fasting page and its closing note, «أنواع الحديث» with
  its introduction, and the lessons of prayer. Templates, combos and the older pages join them where the database has them.
- **No source at all:** two texts, both our own words: `fasting_note` «تنبيه في آخر قواعد الصيام» and `hadith_types_note` «مقدمة أنواع الحديث».

## Decisions

- **The switch covers the lines only.** Posts and hadiths reach the phones through the change log, whose revisions a phone follows one by one.
  A filter there would leave a phone with texts it can never remove, or skip changes for good. The page says so.
- The switch moves no catalog revision. Phones ask for the lines by the fingerprint of the answer, so switching it off gives the same bytes.
- `/admin` opens the new first page. The list of posts that stood there is at `/admin/posts`; an old address with a choice in it
  (`/admin?status=DRAFT`) still opens it.
- `Auth::mayOpen` names the addresses that «مراجع شرعي» may open; every other one answers 403, also a page added later.
- A reviewer's name and date come from the account that pressed «أوافق». The two fields of the old line form now only show them.
- The older pages keep their own publishing for the owner and «محرر», as before. A new line or post published there reaches people without an
  approval in the new pages, and stands there as «لم توافق بعد». The owner may want to decide about this.
- After this version goes live everyone signs in once more, because a session is now bound to the password it was opened with.

## Inventory: the dashboard as it was in f9c54c7

Every address keeps working. «متقدمة» means that it is reached from «صفحات متقدمة» (`/admin/advanced`), for the owner. «محرر» still has the old
menu on the old pages.

| Address then | What it has | Now |
|---|---|---|
| `/admin/login`, `/admin/logout` | signing in and out | same; signing in leads to «البداية» |
| `/admin/home` | «منشور جديد», «سطور الإشعارات», what reaches people today, counts, last update, uploads that failed, links that need repair, the card of the app | same address; متقدمة ← «الصفحة الأولى القديمة» |
| `/admin/more` | cards: topics, media, archived, worship library, users, log | same; متقدمة ← «المزيد» |
| `/admin` | posts: search, tabs الكل/منشور/مسودة/مؤرشف, pages of 25, edit, archive, restore, send again, delete | `/admin/posts`; متقدمة ← «كل المنشورات» |
| `/admin/posts/new`, `POST /admin/posts` | new post: section or topic, title, text, video in pieces, draft or publish | same; also «أضف جديدًا» ← «منشور» |
| `/admin/posts/{id}` | edit, draft, publish, publish and notify, remove the video | same, from the list of posts; the words also in «ابحث وعدّل» |
| `/admin/posts/{id}/attachments`, `.../{media}/save, up, down, primary, remove` | pictures and sounds: add, words for screen readers, caption, transcript, order, main one, remove | same, on the page of the post |
| `/admin/posts/{id}/preview` | how the post looks | same |
| `/admin/posts/{id}/publish, unpublish, archive, restore, repost` | the state of a post, sending it again | same |
| `/admin/posts/{id}/schedule, unschedule` | one time in Cairo time | same |
| `/admin/posts/{id}/history, delete` | earlier versions; deleting for good after a question | same |
| `/admin/topics`, `/new`, `/{id}`, `/{id}/edit` | topics: list, add, posts of one, name, description, order, version | same; متقدمة ← «المواضيع» |
| `/admin/topics/{id}/publish, archive, restore, delete` | the state of a topic; what happens to its posts when it is deleted | same |
| `/admin/hadith`, `/new`, `/{id}` | hadiths by book, add, edit all fields | same; متقدمة ← «صفحة الأحاديث»; also «ابحث وعدّل» ← «الأحاديث» |
| `/admin/hadith/{id}/publish, archive` | show and hide | same |
| `/admin/media`, `/{id}/delete` | pictures and videos, where each is used, upload, delete | same; متقدمة ← «الصور والفيديو» |
| `/admin/uploads`, `/{id}`, `/{id}/complete` | the uploader of videos | same; also used by «أضف جديدًا» |
| `/admin/slots` | the post of the morning (7) and the evening (9) | same; متقدمة ← «منشور الصباح والمساء» |
| `/admin/bulk` | archiving several posts or hadiths, with their number typed | same; متقدمة ← «أرشفة عدة عناصر» |
| `/admin/tasks` | the list before a release | same; متقدمة ← «قائمة ما قبل الإصدار» |
| `/admin/archived` | what was archived, restore | same; متقدمة ← «المؤرشف» |
| `/admin/deleted` | what was deleted for good | same; متقدمة ← «المحذوف» |
| `/admin/audit` | the log of changes | same; متقدمة ← «سجل التعديلات». It also names approvals and new passwords |
| `/admin/users`, `/{id}/toggle`, `/{id}/role` | accounts: add, stop, role | same; متقدمة ← «المستخدمون». New: «مراجع شرعي» and «كلمة سر جديدة» (`/{id}/password`) |
| `/admin/worship-import` | the worship library from a file: try, then add as drafts | same; متقدمة ← «إدخال مكتبة العبادة من ملف» |
| `/admin/e/worship` | worship library: search, state, bulk actions | same; متقدمة ← «مكتبة العبادة» |
| `/admin/e/template`, `/admin/e/combo` | templates and combos of the notifications | same; متقدمة ← «قوالب الإشعارات»، «تركيبات الإشعارات» |
| `/admin/e/pool`, `/admin/e/benefit` | groups of texts that take turns, and the older benefits | same. The groups are linked from «مكتبة العبادة», as before; the older benefits were on no menu before, and are on none now |
| `/admin/e/name`, `/admin/e/intention` | led to names and intentions | same |
| `/admin/e/{kind}/new`, `/{id}` | the form: fields, sources, slots, linked items; draft, send for review, publish | same. The review state can no longer be typed |
| `/admin/e/{kind}/{id}/publish, unpublish, review, archive, restore, duplicate, history, rollback`, `/admin/e/{kind}/bulk` | the actions on one or several items | same |
| `/admin/lines` | the notification of a prayer and a time, مختصر and كامل, another example | same; متقدمة ← «سطور الإشعارات، وترتيب أقسامها»; its new look is «كما يظهر في الهاتف» |
| `POST /admin/lines/order` | order of the sections, switching one off, back to the usual | same, under `/admin/lines`; also linked from «كما يظهر في الهاتف» ← «خيارات أخرى» |
| `/admin/lines/search`, `/admin/lines/check` | finding a line; lines that need a look | same; متقدمة ← «سطور تحتاج نظرك»; also «ابحث وعدّل» |
| `/admin/lines/new`, `/{no}` | the form of a line: type, words, short line, ayah picker, source, times, prayers, label, post, linked posts, draft and publish | same; also «أضف جديدًا» and «عدّل» |
| the same form: «اسم المراجع»، «تاريخ المراجعة» | typed by hand | the approval of «مراجع شرعي» writes them; the form shows them |
| `/admin/lines/{no}/on, off, back` | switch on, switch off, an earlier text | same; also «يظهر للناس» and «ارجع إلى الكلام القديم» |
| `/admin/lines/ayah` | the words of an ayah for the picker | same |
| `/admin/names`, `/admin/intentions` | the 99 names; the intentions | same; متقدمة ← «أسماء الله الحسنى»، «النوايا»; also groups of «ابحث وعدّل» |
| `/admin/app` | versions of the app, what each one is and who has it | same; متقدمة ← «تحديثات التطبيق» |
| `/admin/app/{code}/notes, test, all, stop` | «ما الجديد»، «جرّبها على هاتفي أولًا»، «أرسلها للجميع»، stop | same |

`/admin/quran` came with 1.2.0, after f9c54c7: متقدمة ← «القرآن: الكتب والأصوات».

## Work log

- 2026-12-29: server side written and wired. `reset_db` of the tests also empties the three new tables.
- The tests of the lines kept their rows in a temporary table, which the local database account may not create; 17 of them failed here for
  that reason only. They now keep the rows in memory and run everywhere.
- Changed on purpose in older tests: the list of posts is asked at `/admin/posts`, and a named review comes from an approval instead of two
  typed fields.
- Found by the new tests and corrected: a hidden post or hadith could not be shown again after its correction was approved; a new source of a
  hidden post went out without «مراجع شرعي»; switching «ما وافقت عليه فقط» on and off moved the revision of the public catalog.
- After the pages were tried: another ayah replaces the old one among the sources and in the post, word for word from our own Quran text. When
  the old quotation is not found in the post exactly once, the post stays and the person is told. A fetched hadith keeps its words, narrator
  and link; its quotation in the post is exchanged only where it stands alone.
- A line in our own words whose ayah or hadith changed also waits for «مراجع شرعي».
- Whole suite on the VPS, PHP 7.4, test database: 139 passed, 0 failed (2026-12-29). Not yet run in CI on the newer PHP.
- Not done on the server side: the links of the sources were not opened one by one, and the live database was not looked at, so items that a
  named person already reviewed there are not listed yet. Both belong before the deployment.
