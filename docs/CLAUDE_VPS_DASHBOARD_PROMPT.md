# WaZaker: make the dashboard easy for someone who is not a programmer

You are Claude on the owner's VPS. Talk to Mostafa in Egyptian Arabic; code and commits stay in English. Implement,
test and deploy this. Do not stop at a plan.

## 1. Who does what

- You own `backend/` and the production server.
- Another Claude session is changing the Android app on the branch `claude/fervent-darwin-q36etn`. It is unfinished and
  does not build yet. Do not merge it, and do not edit `app/`, `content/` or `tools/`. The owner will tell you when it is ready.

## 2. What the owner sees on his phone (7 screenshots, 23 and 24 December)

1. Scholars' words out of place: a line by Ibn Rajab about dhikr after the prayers, under an intention about mercy.
2. Texts cut in the middle of a sentence, because they are longer than a notification can show.
3. Too many alerts outside the prayers. He wants one post in the morning and one in the evening, and nothing else.

These texts are bundled in the app, so the app branch fixes them. On the server this means: do not publish any
«تركيبة إشعار», «مجموعة تدوير» or worship item. A published one replaces the bundled one and would bring the old text back.

## 3. The dashboard

The goal: the owner opens it on his phone and does his daily work without meeting a code, an id, JSON or a UTC time.

**Pages that do nothing.** The app reads `/manifest`, `/changes`, `/worship`, `/catalog/worship` and `/ramadan`. It never
calls `/api/v1/catalog`. So «قوالب الإشعارات», «النوايا», «أسماء الله الحسنى» and «الفوائد والفضائل» under `/admin/e/` change
nothing on a phone. Check this yourself in `ContentApi.kt`, then take these four out of the menu and off the home page.
Keep their data, routes and API.

**Menu.** Five entries in place of about twenty: الرئيسية، المنشورات، منشور الصباح والمساء، الأحاديث، المزيد. «المزيد» is a page
of cards, each with one line that says what it is for: المواضيع، الصور والفيديو، المؤرشف، أسماء الله والنوايا (the
`/admin/names` and `/admin/intentions` pages), مكتبة العبادة (للمراجع الشرعي)، المستخدمون، سجل التعديلات.

**Home.** Large buttons first: «اكتب منشورًا جديدًا» and «اختر منشور الصباح والمساء». Then «ماذا يصل للناس اليوم؟»: before, at
and after each prayer; the post at 7 صباحًا; the post at 9 مساءً. Then simple counts and «آخر تحديث». No revision numbers.

**Morning and evening post.** Make `/admin/slots` two cards, ٧ صباحًا and ٩ مساءً. Each has a searchable list of post
titles to tick, and says what happens when nothing is ticked: the app chooses a post by itself.

**No JSON and no ids.** In `EditorialSchema.php`:
- `sources`: one row per source, with type, book and number, text, grade and link;
- `extra`: ordinary labelled fields (the name with its meaning, the ayah, the quote, the variations);
- `slots` of a combo: one row per slot, with an Arabic name, a fixed text or a group or a link, and a list to choose from;
- `related_items` and `members`: a searchable list of titles with checkboxes, never one id per line.

Opening and saving an item without a change must keep its data identical, including keys the form does not show
(`number_confirmed`, `single_source`, `grade_dispute` and the like). Convert in the dashboard only; the API stays as it is.

**Placeholders.** Show `{prayer}` as `[اسم الصلاة]`, `{intention}` as `[النية]` and so on, with buttons that insert them.
Convert back on save.

**Times.** Show every time in Cairo time, like «اليوم ٩:٤٥ م», «أمس» or «الخميس ٢٤ ديسمبر، ٩:٤٥ م». There is a real bug here:
`Validation::optionalDate` reads a time without a zone as UTC, so a post scheduled for 9 PM goes out at 11 PM in Cairo.
Read the dashboard's schedule field as Cairo time. Do not change what the API accepts. Check that this server's PHP
knows Egypt's summer time.

**Words.** No JSON, UTC, FCM, PHP, API, «معرّف», «حدث», «كيان», «مراجعة رقم» or «قاعدة البيانات» on any page. Say what a button
does and what happens next, for example: «سيظهر المنشور في التطبيق خلال ربع ساعة تقريبًا». Error messages say how to fix the problem.

**Shape.** Comfortable at 360 px wide, right to left, large buttons, the main action first. Rare or dangerous actions
go under «خيارات أخرى». Permanent delete keeps its confirmation page.

## 4. Content on the server

1. Three published posts only open YouTube: «الموت — الشيخ خالد الراشد», «احذر من تأخير التوبة — الشيخ أحمد جلال» and
   «لو توكلتم على الله حق توكله…— د. فريد الأنصاري». The owner wants no outside site in the app. Archive these three.
2. Search published posts, topics, hadith and names for other links or site names. Show him the list and ask before
   changing any. Book names and hadith numbers are sources, not sites: they stay.
3. Search for test content (تجربة، تجريبي، test and similar). Show him the list, then archive what he confirms.

Archive only. Delete nothing permanently.

## 5. Rules

- Read `AGENTS.md`, `backend/README.md` and the latest entries of `docs/PROGRESS.md` first.
- Work on `main`. Never reset, clean, stash or force-push. Commit under the owner's identity as before, with no AI author or trailer.
- Never print, log or commit a password, key or token. Do not run Gradle on this server. Upload nothing to Google Play.
- Never write a hadith, an ayah, a grade or a scholar's words yourself. Never enter a reviewer's name for him.
- Production runs PHP 7.4. Keep login, roles, CSRF, escaping and the script nonce on every page and every new script.

## 6. Test, then deploy

1. Run `backend/tests/run.php` on the test database. It passed 79 of 79 before this work. Do not remove a test or weaken one;
   when a label changed on purpose, update the label it looks for.
2. Add tests for: saving unchanged JSON items keeps them identical; 9 PM in the schedule field is 9 PM in Cairo, in winter
   and in summer; the menu has the five entries; no page shows the words listed above; an editor still cannot publish.
3. Back up the database and note the live release, and rehearse on a restored copy.
4. Push `main`, wait for the backend tests on GitHub, run `backend/deploy/deploy.sh`, then reload `php7.4-fpm` gracefully.
5. Check that `/api/v1/manifest`, `/changes`, `/worship`, `/catalog/worship` and `/ramadan` answer 200. Apart from what you
   archived, the public content must be the same as before. Keep the previous release for rollback.

## 7. Report to him in Egyptian Arabic

The dashboard link; screenshots of the home page, a post, and the morning and evening page at phone width; how to do the three
daily tasks (write a post, choose the morning and evening posts, hide a post), one line each; what you archived; the lists
that wait for his answer; the commit, the test counts and the deployed release; and anything that was not tested.
