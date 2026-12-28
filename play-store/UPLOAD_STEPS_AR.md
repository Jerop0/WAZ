# رفع وَذَكِّر على Google Play: خطوة بخطوة

التطبيق مجاني، ومن غير إعلانات، ومن غير مشتريات. النسخة 1.0.2 (5).

**قبل ما تبدأ:** جرّب الـ APK اللي في فولدر `phone-test` على موبايلك. مفيش موبايل حقيقي جرّب النسخة دي لسه.

## 1. إنشاء التطبيق

افتح https://play.google.com/console ← **Create app**

| الخانة | تكتب |
|---|---|
| App name | من `5-texts/ar-1-name.txt` |
| Default language | Arabic – ar |
| App or game | App |
| Free or paid | **Free** (بعد النشر مجاني مش هينفع يبقى مدفوع) |

وافق على الشروط بنفسك بعد ما تقراها.

## 2. صفحة App content

| الصفحة | الإجابة |
|---|---|
| Privacy policy | `https://wazaker.amporia.net/privacy` |
| Ads | **No** |
| App access | All functionality is available without special access |
| Content rating | نوع: Reference, News, or Educational. كل أسئلة العنف والجنس والقمار والمخدرات والشراء والدردشة: **No** |
| Target audience | اختيارك. الأسهل: 13 سنة وأكبر. أقل من 13 يدخلك في سياسة العائلات |
| News app | No |
| Government app | No |
| Financial features | None |
| Health | None |
| Advertising ID | **No** |
| Data safety | شوف الجزء 3 |
| Foreground service permissions | شوف الجزء 4 |

## 3. Data safety

- Does your app collect or share any of the required user data types? **No**
- لو سألك: Is all data encrypted in transit? **Yes**. والتطبيق مافيهوش حسابات.

**جديد في 1.1.0:** البحث في الأحاديث بيبعت كلمات البحث لموقع hdith.com لما المستخدم يضغط. اكتبه زي ما هو في `CONSOLE_ANSWERS.md` (In-app search history).

الإجابة دي لأن الموقع التقريبي بيتحسب على الموبايل ومابيتبعتش، ومفيش إعلانات ولا أدوات تحليل. السيرفر بيسجل عنوان IP للأمان بس لحد 15 يوم، ومكتوب ده في صفحة الخصوصية. راجعها ووافق عليها بنفسك، لأنها إقرار باسم الشركة.

## 4. الخدمة اللي بتشتغل في الخلفية

بقت خدمة واحدة: الأذان الكامل. وضع التركيز اتشال، فلو إقرار **Special use** اتبعت قبل كده امسحه. Google بيطلب رابط فيديو: ارفع `adhan.mp4` على YouTube كـ **Unlisted** وحط الرابط.

**Media playback**، والوصف:

> Plays the full Adhan at the prayer time, only for a user who chose the whole Adhan as the sound (the default is no sound at all) and only for the prayers that are switched on. It runs only for the length of the recording and shows a notification with a Stop button. It does not play while the phone is silent or in Do Not Disturb. If playback cannot start, a normal notification is shown.

احتمال إن Google يعترض على تشغيل الأذان الكامل. لو حصل، ابعتلي رسالتهم.

## 5. Store listing

| الخانة | من فين |
|---|---|
| الاسم والوصف القصير والطويل | `5-texts`: ملفات `ar`، وبعدين ضيف English بملفات `en` |
| App icon | `2-graphics/icon-512.png` |
| Feature graphic | `2-graphics/feature-graphic-1024x500.png` |
| Phone screenshots | الثمانية اللي في `3-screenshots` بترتيبهم |
| Category | Lifestyle |
| Email | support@ancientssecrets.com |

الصور متاخدة من النسخة الموقّعة نفسها على محاكي.

## 6. الاختبار الداخلي الأول

1. Testing ← **Internal testing** ← Create new release.
2. وافق على **Play App Signing**.
3. ارفع `1-app/wadhakkir-1.0.2.aab`.
4. Release notes: `النسخة الأولى من وَذَكِّر.`
5. ضيف إيميلك في Testers، واحفظ، وابدأ النشر.
6. افتح رابط الاختبار من موبايلك وثبّت التطبيق. لو الـ APK متثبّت قبله، امسحه الأول، لأن Google بيوقّع نسخته بمفتاح مختلف.
7. App bundle explorer ← Downloads ← ارفع `1-app/mapping-1.0.2.txt`.

## 7. النشر للناس

Production ← Create release ← نفس النسخة ← اختار الدول ← **Send for review**. لو الحساب شخصي وجديد، Google ممكن يطلب اختبار مغلق قبلها. حساب الشركة بيعدّي عادة من غيره، وPlay Console هيقولك المطلوب.

## 8. قرارات ليك قبل النشر العام

- حقك في نشر نص حصن المسلم.
- المحتوى معتمد منك، ومفيش مراجع شرعي مسمّى راجعه: `content/ar/LINES_REVIEW_AR.md`.
