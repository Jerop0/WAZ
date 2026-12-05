# WADHAKKIR — Content & Notification Policy

## Purpose

Notifications are intended to renew remembrance and intention, not to maximize screen opens or create anxiety. Content must be short, accurate, user-controlled and linked to a meaningful destination.

## Content classes

Store and render these as distinct types:

1. Quran verse — exact Arabic text, surah and ayah, source/version/license.
2. Hadith — exact Arabic text, collection, number, narrator where available, grading and grader where known.
3. Scholarly explanation — identified scholar/source and reference.
4. Owner-approved editorial post — title and body, not attributed to Quran/Sunnah.
5. Intention prompt — one action/intention per item, usually one or two lines.
6. Good-character post — its own section and source metadata.
7. Video — separately identify local bundled asset vs external URL.
8. Existing 100 reminder sentences — preserve as a separate editorial catalog with original IDs, categories, preferences and rotation.

Never merge these into one generic string without retaining their provenance/type.

## Posts

Initial categories:
- الموت والآخرة
- التوبة والاستغفار
- الرزق والتوكل

The Posts landing page should visibly show each category as a section/card with one or more article previews. A horizontal topic chip row can be additional navigation, but must not be the only way users discover the categories.

Each category should have:
- Arabic title.
- Short overview only if owner supplied or approved.
- At least one visible article card in the initial release.
- A category detail/list page.
- Honest empty/loading state when genuinely empty.

For the initial sample content, user authorized two short Arabic posts per category. Keep Quran/hadith quotations distinct from the author explanation.

## Intention items — individual, notification-ready

The core message is `حوّل كل عادة إلى عبادة بتغيير النية`, plus the reminder that worship and daily actions can become habitual and people may forget to renew intention.

Each individual intention must be a separate small content record, not one long post containing five intentions. Examples include:
- Prayer: renew the intention of worship and obedience.
- Adhkar: remember Allah sincerely, not just complete a counter.
- Eating: eat lawful food to gain strength for obedience.
- Work: earn halal provision, fulfill responsibilities and avoid dependence on people.
- Marriage: chastity, tranquility and building a righteous family.
- Learning: seek beneficial knowledge and benefit others.
- Sleep/rest: rest to regain strength for beneficial action.

These are content examples to be reviewed by the owner. Do not turn them into legal rulings or guaranteed reward statements. Do not attribute a sentence to hadith without a source.

Each intention record should have:
- Stable ID.
- Short title.
- One/two-line body.
- Related action/topic.
- Optional Quran/hadith/source reference.
- Notification eligibility flag.
- Deep-link route.
- Enabled/disabled state.

## Notification display

Preferred short structure:
- Title: `جدّد نيتك` / `تذكير: الصلاة` / post title.
- Body: one or two lines.
- Action: `مشاهدة المنشور` or `افتح التذكير`.
- Tap opens the exact item, not just the app home.

Use stable notification IDs and channels. A failed/missing content target should safely open the relevant section or Today.

## Notification sources and priority

Separate channels and scheduling state:
- Prayer advance reminders.
- Morning/evening/sleep adhkar reminders.
- General editorial reminders / existing 100 sentences.
- Posts and intention prompts.

Do not let a general reminder cancel a prayer or adhkar alarm. Do not make the 100 sentences the only content source. Do not delete the existing catalog or its preferences.

## Frequency and consent

The owner wants frequent reminders and user-configurable cadence, possibly as often as once per minute. Implement user choice only within Android's real platform constraints. Never claim per-minute guaranteed delivery while the app is idle or the device is in Doze. Exact alarms are constrained and resource-intensive; WorkManager periodic work cannot execute every minute. Do not use a permanent foreground service simply to evade operating-system scheduling or repeatedly interrupt the user.

Make notifications optional, explain the purpose before requesting permission, and provide:
- Global pause/disable.
- Per-category switches.
- Frequency setting.
- Quiet hours/sleep schedule.
- Preview/sample before enabling.
- A simple way to change notification frequency.

Avoid duplicate content and rapid repeats. Keep a bounded recent-content history. Content with no valid body/title/source should not be sent.

## Seeding and offline rules

- Text posts should be bundled and readable offline in V1.
- Every seed operation must be idempotent and repair incomplete state; do not let a seed sentinel permanently skip missing rows.
- Show a loading or seeding state while first-launch seed runs; do not flash a permanent empty state.
- Do not silently swallow seeder errors.
- Keep local Room data as the reading source after the seed completes.
- Video local/external status must be truthful.

## Video policy

- Bundle the owner's two MP4 files already present in the repository: `death.mp4` and `ready_for_death.mp4` under `videos/death_hereafter/`.
- The other two topic folders currently have README placeholders, not supplied MP4s.
- A YouTube link is an external link, not an embedded/offline video.
- Do not download or re-host other creators' videos unless permission/license allows it.
- If the owner supplies the remaining MP4s, integrate them as local assets or evaluate hosting after size/streaming needs are known.
