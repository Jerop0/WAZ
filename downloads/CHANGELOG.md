# Changelog

All notable changes to وَذَكِّر (WADHAKKIR). Dates are ISO (YYYY-MM-DD).

## 1.0.1 (versionCode 4)
- Fixed: on Android 13 and older the app closed when the setup was finished with the sunrise or night alert on, and
  then on every start. A date call that exists only from Android 14 was used in the worship alerts.
- A failure while alarms are armed is logged and no longer closes the app.
- Automatic location asks every source of the phone at once, waits up to 35 seconds, and falls back to a position from
  the last day. It says what is missing (permission, location switch, no signal) and opens that settings page.
- A position far from every listed city still gets its country's calculation method.
- CI fails on calls that older supported Android versions do not have, and runs setup-then-reopen on Android 10.

## 1.0.0 (versionCode 3)
- First-launch setup with a how-to video: location, calculation, Adhan, permissions, sound, reminders, look.
- Long prayer notifications: intention, preparation, a Name of Allah with its meaning, an ayah, dhikr and its benefit.
- Sunrise, night prayer and last-third alerts beside the Adhan; settings and a manual correction for each prayer.
- 99 Names of Allah, 10 after-prayer intentions and 73 benefits of dhikr, in عبادتي and as posts.
- No post twice within seven days. 2,808 offline cities.
- A manual correction moves every alert of that prayer, the fasting alerts included.
- Removed: preview switch, delivery log, test notification, Protected Day.
- Signed AAB and APK from GitHub Actions, with R8.

## 0.2.0 — V1 restructure (unreleased)
- New navigation: اليوم · المنشورات · حسن الخلق · النية (الصلاة/القرآن/الأحاديث/التركيز under المزيد).
- Today rebuilt: آية اليوم, حديث اليوم, غايتنا كلنا, تذكير اليوم, حاسب نفسك.
- Content library for Posts/Character/Intention (owner-supplied content).
- Hijri date + Umm al-Qura calendar with ±1-day adjustment.
- Prayer times by manual city (no GPS) + pre-prayer reminders.
- Quran reader + Hadith library shells (await owner datasets). In-app video (Media3).

## 0.1.0 — Foundation
- Initial Kotlin/Compose foundation, design system, Room, Focus, editorial reminders.
