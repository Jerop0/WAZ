# WaZaker dashboard: read, check, approve

You are Claude on the owner's VPS. Repository `Jerop0/WAZ`, dashboard in `backend/`. The owner approved the pictures in `screens/` on 28 December.

**Who it is for.** A person who knows the religion well and knows nothing about computers or phones. He has to find any text of the app, read it, open its source, correct it and approve it, without
asking anyone. When two ways are possible, take the one with fewer things on the page.

**Why.** The app came with 424 texts. All of them are marked «pending» and nobody has read them for approval, while 334 of the 421 bundled items are switched on and people read them. Today's dashboard has no page that shows this.

## Rules

- Never approve a text yourself, in no way: no script, import, migration, test on the live database or «approve all». An approval is one press by one signed-in person on one text he has in front of him.
- Never write, change or complete an ayah, a hadith, a grade or a scholar's words. Never guess a source. If something looks wrong, write it in the report.
- Never ask for, print, log or commit a password, key, token or keystore. The repository is public.
- Additive database changes only. No table, column, row or page is removed. Phones on 1.0.1, 1.0.2 and 1.1.0 keep working: the shape of the public API does not change.
- PHP on the server is 7.4 and in CI newer: the code runs on both. Keep CSRF, the login limits, the security headers and the check of rights on **every** route, not only in the menu.
- Work on `main` as AGENTS.md says. Do not commit the `research` folder to `main`. Keep `progress/TASK-DASHBOARD.md` with this table and what you really tested.

| No. | Task | State |
|---|---|---|
| 1 | One list of every text | TODO |
| 2 | Approval | TODO |
| 3 | Who may approve | TODO |
| 4 | The look and the words | TODO |
| 5 | Search and filters | TODO |
| 6 | Review | TODO |
| 7 | Edit and add | TODO |
| 8 | As it looks on the phone | TODO |
| 9 | The explanation | TODO |
| 10 | Nothing of today's dashboard is lost | TODO |
| 11 | The texts that are only inside the app | TODO |
| 12 | Tests, pictures, putting it live | TODO |
| 13 | New on 29 December: the bar, the notifications, the links, more filters | TODO |

## 1. One list of every text

One class reads all places and gives each text the same shape: type, id, group, title, everything people read of it, sources, where and when it appears, shown or not, approval. It stores nothing twice.

| Group on the page | Small line under it | Where it is today | Count |
|---|---|---|---|
| النوايا | الجملة الأولى في الإشعار | lines of type `niyyah` | 69 |
| أسماء الله | الجمل ٢ و٣ و٤: الاسم وآيته | `name` | 99 |
| الفوائد والأذكار | الجملة الخامسة | `faidah`, `dhikr`, `moment` | 123 |
| المنشورات | الكلام الطويل | items without a line, and the table `posts` | 60 + posts |
| أقوال العلماء | من الكتب | `qawl` | 73 |
| الأحاديث | البخاري ومسلم | the table `hadith` | 80 |
| الأذكار والصيام | داخل التطبيق | task 11 | 149 |

The counts are from the import package and the app; the page always shows the real ones. Explain every difference (the import package has 424 records, the bundled file 421) in the task file. Lines written in the dashboard, templates,
combos and the posts of the morning and evening belong to the group they fit. If a text fits none, it still appears under «كل شيء». **No text that people can read may be missing from this list**: write a test for it.

The numbers are those of the long notification when the time of a prayer comes (`research/notifications/PROMPT.md`).

## 2. Approval

**Approved** and **shown to people** are two different things. Every text needs an approval, whether it is shown or not.

- A new table, additive: type, id, state (`approved` or `mistake`), a fingerprint of the text, the three checks, what is wrong, a note, account id, the person's name as it was, time. Rows are only added, never changed; the newest one counts.
- The fingerprint covers all that people read: the short line, the long line, the post, the ayah, the hadith, the sources and grades; for a name also its lines for prayer and for daily life. Not the times and prayers.
- One approval covers one text with all these parts, so the page shows all of them (task 6).
- If the text differs from the fingerprint, it is «لم توافق بعد» again, with the small line «تغيّر الكلام بعد الموافقة». This also holds when an import or an app update changes it.
- Three states: «لم توافق بعد»، «وافقت عليه»، «فيه خطأ». At the start everything is «لم توافق بعد». If the live database has items a named person already reviewed in the dashboard, do not change them; list them in the report.
- On each approved text: who approved it, and when.
- Switching a text on or off never needs an approval, except a new text, which is not shown before one.

**Approving a corrected text** makes the correction public in the same press; until then people keep the text they had. The existing rule stays: a changed ayah, hadith or scholar's word goes public only after a
«مراجع شرعي» (task 3) approved it. If another account approves one, say: «حُفظت موافقتك. ولأن فيه آية أو حديثًا، يظهر التعديل للناس بعد موافقة المراجع الشرعي».

**One switch, for the owner only**, under «صفحات متقدمة»: «أظهر للناس ما وافقت عليه فقط». Off by default. It is a filter while reading: it changes no stored state, so switching it off brings everything back. Before
switching it on, show how many texts would disappear from each group. Refuse if any prayer, moment or list would be left with fewer than the smallest number `LineBook` already demands. It must cover lines, posts and hadith; if posts or
hadith cannot be covered without breaking the sync of phones, cover the lines, say so on the page and in the report.

## 3. Who may approve

- Today's roles stay: «مدير» and «محرر». Only «مدير» may approve, and the new role «مراجع شرعي».
- «مراجع شرعي» sees only the pages of this prompt: he reads, corrects, adds, approves, switches on and off. No accounts, no permanent delete, no app releases, no advanced pages. Test each forbidden route by its address.
- His approval stores `review_state = scholar_reviewed` with **the name on his account** and the date. The approval of a «مدير» stores `editor_checked`. Nobody types a reviewer's name into a field any more.
- «محرر» writes and corrects, and sees no «أوافق» button.
- The owner creates the account in «المستخدمون»: under the role one sentence says what it can do, and that the name must be the person's real name. Do not create one yourself.
- «كلمة سر جديدة» beside each account there, for the owner only: he types it, the old one stops and that account is signed out everywhere. Today nobody can do this without the server. Never show or log it.

## 4. The look and the words

`colors.json`, `fonts/` (IBM Plex Sans Arabic, regular and medium; خط «حفص» for ayat, `wazaker_naskh` for hadith: both are in the app). Serve them from our own site and allow them in the security header. Cards with a thin border, one accent.
No weight above 500.

- Letters 18 px or more, the text to be read 22 px or more. Main buttons at least 56 px high, everything pressable at least 44 px. It works from 320 px wide, with letters at 200 %, and with the keyboard alone.
- One question or one task per page. One filled button per page: the thing he most likely wants. A way back on every page.
- An icon never stands alone; there is always a word beside it.
- These words must not appear for him: مسودة، أرشفة، نشر، قالب، تركيبة، مزامنة، معرّف، سطر رقم، and any English word. Say: «يظهر للناس»، «لا يظهر»، «احفظ»، «أوافق»، «ارجع إلى الكلام القديم».
- After each action one green line says what happened and offers «تراجع». Ask «هل أنت متأكد؟» only when something cannot be undone.
- If he leaves a page with unsaved words, keep them and offer them when he comes back.
- An error says in plain words what to do next, and never loses what he wrote.
- Digits are Arabic (٣). Ayah numbers follow task 19 of `research/1.1.0/look/LOOK.md`.

**Start** (picture 1), the first page after signing in: how many he approved and how many are left, then راجع ووافق، ابحث وعدّل، أضف جديدًا، الإشعارات. For the owner also: «أخطاء كتبها المراجع» with its number when there are any, and
«صفحات متقدمة» at the bottom.

## 5. Search and filters (pictures 2 and 9)

- Search in every part of a text, its title, source, narrator and number. It ignores tashkeel, hamza forms, ة/ه, ى/ي and «ال». It works from two letters.
- Three questions: «ماذا تريد أن ترى؟»، «هل وافقت عليه؟»، «هل يظهر للناس؟». Behind «اختيارات أكثر» the questions of task 13, the prayer, and the source (قرآن، حديث، كلام عالم، من كلامنا). All combine with
  each other and with the search. Every count is the real one for what is chosen now.
- The choices are in the address, so going back from a text returns to the same list and the same place. «امسح الاختيارات» clears all.
- «راجعها واحدًا بعد واحد» opens task 6 with exactly these results in this order. This is how he reads, for example, all first lines that are not approved.
- A card shows the group, the text, its source, and both states. Pressing it opens the text (task 6). No tables, no tick boxes, no actions on many texts.
- No result: say so, and offer «امسح الاختيارات».
- From 1,000 px wide the questions stand beside the results (picture 9). Below that, picture 2.

## 6. Review (picture 3)

- One text. First «في الإشعار», then «في المنشور» in full, then each ayah, hadith or quote with its source. For a name: the name, the meaning, the ayah, the line for prayer, the line for daily life, then the post. Nothing is cut and nothing hidden behind
  «المزيد».
- «افتح المصدر»: an ayah opens inside the dashboard from our own text of the Quran, with one ayah before and after. A hadith opens at its link (hdith.com or the saved link); a tafsir or a book at its saved link. If there is no link, show book, page and
  number. Never build a link that was not checked.
- Three checks, which start empty for every text and are never remembered: «قرأته كاملًا»، «المصدر صحيح»، «الصياغة سليمة». If the text has no source, the second one reads «ليس فيه آية أو حديث أو قول بلا مصدر».
- «أوافق» works only with all three. The server checks this too, and that the text is still the one he read; if someone changed it meanwhile, show the new text and ask again.
- After «أوافق» the next one opens, with «وافقت عليه · تراجع» above it. «تراجع» adds a row; it deletes nothing.
- «عدّل» opens task 7 and comes back here. «تخطَّ» leaves it unapproved and goes on. «فيه خطأ» opens picture 8: what is wrong, an optional note, and «أوقف ظهوره الآن», which starts **off** (as in the picture). The owner sees these in one list, with «تم إصلاحه».
- An approved text shows who approved it and when, and offers «عدّل» and «ألغِ الموافقة».
- At the end of the list: «انتهيت من هذه القائمة», how many he approved today, and the way back. No points, prizes or praise.

## 7. Edit and add (pictures 4 and 6)

- Only the words people read, the source, when it appears, and «يظهر للناس». Everything else (category, internal notes, related items, order, numbers) goes under «خيارات أخرى» for the owner. Nothing stored may be lost when a field is not on the page.
- **An ayah is chosen, never typed**: surah, ayah, and from which word to which word. The picker of the line form does this already.
- **The words of a hadith are never typed.** He chooses the book (البخاري or مسلم) and the number; the page fetches the text from hdith.com as the app does (task on hadith search in `research/1.1.0/PROMPT.md`), shows it, and he presses the word where the hadith itself begins: before it stands the sanad. You may suggest a word, he confirms it. The app shows only the matn with the narrator, the book and the number; the full text is kept for «افتح المصدر». Store book, number, text, narrator and link.
  Mind the trap of the site's own numbering described in task 9 there: he types the well-known number. Do not store gradings that come from Dorar.net. If the site does not answer, say so and keep his other changes. His own explanation of the hadith he can write.
- **A scholar's word** needs who said it, the book and the page.
- Below the field, in words: «الطول مناسب للإشعار» or «أطول من اللازم بحوالي ٣ كلمات», with the limits of `LineBook`. The picture of the notification changes while he writes.
- «احفظ» keeps his correction; people see it after an approval. Say this on the page. The next page offers «راجع ووافق الآن».
- «ارجع إلى الكلام القديم»: the old texts, newest first, in full, with name and date. Returning writes a new version.
- **Add** (picture 6): نية، فائدة أو ذكر، منشور، حديث، قول عالم. Then one question per page: the words, the source, when it appears, how it looks. A post also takes a picture or a video with today's upload.
- If a very similar text exists, show it: «عندنا كلام قريب من هذا».

## 8. The notifications page (picture 7)

Today's page «سطور الإشعارات» in the new look; task 13 says what it holds. The order of the sections and switching a section off belong to phones before 1.2.0 and stay for the owner under «خيارات أخرى».

## 9. The explanation (picture 5)

- All texts are in `HELP_AR.md`. Do not shorten them. If you must change one because a button works differently, tell the owner.
- «اشرح لي» on each page opens the part for that page over the page, in large letters, with «فهمت». The first time someone opens a page, it opens by itself, once per account.
- The page «الشرح» has the video, the steps, the questions and answers, and a print view.
- «جرّب الآن على مثال»: the review page with a made-up sentence, clearly marked «مثال للتدريب». It uses no ayah and no hadith, and saves nothing.
- The video: record the finished pages in a browser, 90 seconds or less, no voice, large Arabic captions, under 5 MB: signing in, راجع ووافق, a correction, «فيه خطأ», the filters. No real account name or e-mail may be seen. Use a copy with test data, never the live site.

## 10. Nothing of today's dashboard is lost

Last time things disappeared from the app and the owner was upset. Before you change anything, write down every page, button and setting of today's dashboard (all routes in `Dashboard.php`, `EditorialDashboard.php`, `LineDashboard.php`, `AppDashboard.php`), and beside each
one where it is afterwards. Nothing gets «removed».

- «صفحات متقدمة», for the owner only: المواضيع، الصور والفيديو، منشور الصباح والمساء، قوالب وتركيبات الإشعارات، المؤرشف، المحذوف، سجل التعديلات، المستخدمون، تحديثات التطبيق، أرشفة عدة عناصر، قائمة ما قبل الإصدار، and all else that has no place in the new pages.
- Old addresses still work: they open the old page or go to the new one.
- The advanced pages get the new colours and font, nothing more.

## 11. The texts that are only inside the app

The adhkar (`adhkar/hisn_full.json`: 132 chapters, with `adhkar.json`, `benefits.json`, `meanings.json`), and fasting (`fasting/guide.json`: 8 secrets, 9 rules). A build step copies them to `backend/data/`, like `lines_bundled.json`, and a test fails when they differ from the app.

- One chapter, one secret or one rule is one text to approve. They are found, filtered, reviewed and approved like the others.
- The server cannot change them on phones yet. Say it on the card: «يُصلَح في النسخة القادمة من التطبيق». A correction is saved as a proposal; the owner sees all proposals in one list, and you put them into the next version of the app.
- Do not build a way to change them from the server now. If you think it is worth it, write it in the backlog.

## 12. Tests, pictures, putting it live

- `backend/tests/run.php`, for each rule above, at least: every text is in the list; the count of each filter equals the count of its results; no approval without the three checks, without the right, or for a text that has changed; an edit removes the approval; approving never switches a hidden text
  on; the owner's switch off gives byte for byte the same public answers as before; a «مراجع شرعي» is refused on every other route; restoring an old text; two people on the same text.
- The public answers of `/api/v1/` are the same before and after the migration, as long as nobody pressed anything.
- Pictures of the ten pages at 390, 768 and 1,280 px beside `screens/`. Correct what differs. Then a walk with only the keyboard, and one at 200 % letters.
- **The real test:** go through these as someone who has never seen it, using only what the page says: approve three intentions; find «باستغفارك» and correct a word; report a mistake in a hadith; go back to an old text. Whatever needs an explanation gets simpler.
- First on a copy with its own database. Send the owner pictures of every page. **Only after he says yes**: a backup of the database that you have opened and checked, then `deploy.sh`, then reload PHP-FPM, then check `/api/v1/` and signing in. Keep the previous release for going back, and
  write down the commands to do it.
- Report in Egyptian Arabic: what works, what you tested, what is missing, how many texts are in each group, and every text whose source is missing or whose link does not open. Do not correct those yourself.

## 13. New on 29 December

The owner saw the dashboard, likes it, and asked for a bar and easy switching between pages. The pictures in `screens/` were drawn again with it: compare **all** pages with them, also the ones that are done.

**The bar.** Always the same five, on every page: البداية، راجع (with the number that is left)، ابحث، الإشعارات، أضف.

- Below 1,000 px at the bottom, fixed, the chosen one in a soft pill (pictures 1 to 8 and 10). From 1,000 px at the top, fixed, with the full names (picture 9). «صفحات متقدمة» at its end, for the owner only. «اشرح لي» stays on top of each page.
- It never covers a button or the last line, also with the phone's keyboard open. Each part at least 48 px high. It is a `nav` with a name; the chosen part has `aria-current`.
- Each part opens where he left it: the search with its choices, the review with the text he was on, the notification he was looking at. Pressing the part he is in goes back to its first page. Unsaved words are kept.
- «محرر» does not see «راجع». On the advanced pages the bar is there too, and the way back.

**Three tabs on each text:** «اقرأ ووافق»، «عدّل»، «الربط» (pictures 3, 4 and 10). They change the view of the same text and keep its place in the list. So «عدّل» is no longer a button below «أوافق».

**الإشعارات** (picture 7)

- Which one: the five prayers, الشروق، الليل، إفطار الصائم. When (only for prayers): before, at, after. Which form: long or short.
- The five sentences as the phone builds them, with the coloured words. The small titles «١. النية» are only here, not on the phone. Under each its state, beside it the pencil.
- «مثال آخر»؛ «راجع كل أسطره» opens the review with every text that can appear in this notification and is not approved. The line with the chain opens «الربط» of its name.

**الربط** (picture 10)

- For a name: its ayah, its line in the prayer and in the day, and all that is linked to it by kind: intentions, work, eating, meanings, القيام, dhikr, posts, a scholar's words. For any other text: its names, then the rest.
- «غيّر» opens a search with only what fits this place; one press changes it. «اربط شيئًا آخر» adds one. Removing asks nothing and offers «تراجع».
- It writes `relatedItems`, so both sides show it. It changes no word, so the approval stays. An ayah is changed only with the picker, and then the name needs an approval again.
- «يظهر معًا في»: the notifications in which they can meet.

**The coloured words** (picture 4). The words of the sentence as buttons; he presses those that are to be coloured, next to each other. They are saved as an exact piece of the text (`research/notifications/marks.json` has the first ones). If the text changes and the piece is gone, take the rule of task 3 there. Colour needs no
approval and reaches phones like a switch.

**More filters** (picture 2), closed at first behind «اختيارات أكثر»:

- «في أي إشعار؟»: قبل الصلاة، عند الأذان، بعد الصلاة، الشروق، الليل، إفطار الصائم.
- «عن ماذا؟»: العمل والرزق (`work_intentions`), الأكل, القيام (`night_prayer`, `witr`), الموت والحساب (the section «الموت»، `pm_015_malik`), الذكر (the adhkar categories). Fixed lists by category and id, no guessing by words.
- «هل هو مرتبط؟»: linked to a name, or not.
- If one of them is chosen, the part is open and its count shows.

**Tests:** the bar on every address for each role; the place is kept in all five parts; tabs with unsaved words; every filter alone and together; a link made on one side is seen on the other; the public answers change only for what was changed.
