# رفع WaZaker على Google Play: خطوة بخطوة

التطبيق مجاني، ومن غير إعلانات، ومن غير مشتريات. النسخة **1.2.4 (13)**.

الفولدر اللي معاك:

| الفولدر | فيه إيه |
|---|---|
| `1-app` | `wadhakkir-1.2.4.aab` (ده اللي بيترفع) و`mapping-1.2.4.txt` |
| `2-graphics` | الأيقونة 512 والصورة العريضة 1024×500 |
| `3-screenshots` | 8 صور بترتيبها |
| `4-adhan-video` | `adhan.mp4` لإقرار الخدمة اللي بتشتغل في الخلفية |
| `5-texts` | الاسم والوصف عربي وإنجليزي، و«ما الجديد» |

## 1. إنشاء التطبيق

افتح https://play.google.com/console ← **Create app**

| الخانة | تكتب |
|---|---|
| App name | من `5-texts/ar-1-name.txt` |
| Default language | Arabic – ar |
| App or game | App |
| Free or paid | **Free** (بعد النشر مجاني مش هينفع يبقى مدفوع) |

وافق على الشروط بنفسك بعد ما تقراها.

## 2. مفتاح التوقيع: **قبل ما ترفع أي ملف**

دي أهم خطوة. الـ APK بتاعنا والـ AAB متوقّعين بنفس المفتاح، واسمه `WaZaker upload`. بصمة الشهادة (مش سر):

- SHA-256: `1D:DC:A7:BF:EF:DB:AE:A4:DB:87:BB:EF:43:8F:A4:3E:05:31:B7:A7:D5:DB:30:4D:38:CF:20:03:5E:BF:50:09`
- SHA-1: `DA:C7:16:57:67:57:7C:7E:6D:5C:88:3B:1B:82:91:99:39:55:3B:BA`

لو وافقت على اختيار Google العادي، Google هيعمل مفتاح جديد من عنده. ساعتها اللي عنده التطبيق من عندنا **مش هيقدر** يحدّث من Google Play غير لما يمسحه، وبياناته تضيع. عشان كده:

1. افتح صفحة **Play app signing**: **Protected with Play ← Play Store protection ← Manage Play app signing** (الأسماء بتتغيّر، والبحث في Play Console بيوصلك).
2. اضغط **Change key**. في صفحة أول إصدار اسمه **Change app signing key**.
3. اختار إنك تقدّم نسخة من مفتاحك إنت: **Provide a copy of your app signing key**، أو **Java keystore**. ماتختارش مفتاح يعمله Google.
4. Google هيديك أداة اسمها **PEPK** وأمر جاهز. شغّله **على جهازك إنت** على ملف المفتاح بتاعك. الأداة هتسألك على كلمة السر على الشاشة، وهتطلّع ملف مشفّر لـ Google بس.
5. ارفع الملف المشفّر ده في نفس الصفحة.
6. **اتأكد:** بصمة SHA-256 تحت **App signing key certificate** لازم تبقى هي اللي فوق بالظبط. لو مختلفة، **ماترفعش** وكلّمني.

المفتاح وكلمة السر ماتبعتهمش لحد، ولا ليّا. وخلّي عندك نسخة منهم في مكان أمين.

## 3. صفحة App content

| الصفحة | الإجابة |
|---|---|
| Privacy policy | `https://wazaker.amporia.net/privacy` |
| Ads | **No** |
| App access | All functionality is available without special access |
| Content rating | نوع: Reference, News, or Educational. كل أسئلة العنف والجنس والقمار والمخدرات والشراء والدردشة: **No** |
| Target audience | اختيارك. الأسهل: 13 سنة وأكبر. أقل من 13 يدخلك في سياسة العائلات |
| News app / Government app | No |
| Financial features / Health | None |
| Advertising ID | **No** |
| Data safety | شوف الجزء 4 |
| Foreground service permissions | شوف الجزء 5 |

## 4. Data safety

- Does your app collect or share any of the required user data types? **Yes**، بسبب حاجة واحدة بس: البحث في الأحاديث.
- Is all data encrypted in transit? **Yes**. والتطبيق مافيهوش حسابات.
- النوع: **App activity ← In-app search history**. Collected: **No**. Shared: **Yes**، لأن الكلمات بتروح لموقع hdith.com لما المستخدم يضغط «ابحث». الغرض: App functionality. اختياري.

الموقع التقريبي بيتحسب على الموبايل ومابيتبعتش. التلاوات بتيجي من everyayah.com وmp3quran.net، وكتب التفسير الطويلة من surahapp.com، ومكتوب ده في صفحة الخصوصية. راجع الإجابات ووافق عليها بنفسك، لأنها إقرار باسم الشركة.

## 5. الخدمة اللي بتشتغل في الخلفية

نوع واحد: **Media playback**. الوصف جاهز في `CONSOLE_ANSWERS.md` (الأذان الكامل، والتلاوة). Google بيطلب رابط فيديو: ارفع `4-adhan-video/adhan.mp4` على YouTube كـ **Unlisted** وحط الرابط. الفيديو من محاكي ومن غير صوت.

احتمال إن Google يعترض على تشغيل الأذان الكامل. لو حصل، ابعتلي رسالتهم.

## 6. Store listing

| الخانة | من فين |
|---|---|
| الاسم والوصف القصير والطويل | `5-texts`: ملفات `ar`، وبعدين ضيف English بملفات `en` |
| App icon | `2-graphics/icon-512.png` |
| Feature graphic | `2-graphics/feature-graphic-1024x500.png` |
| Phone screenshots | الثمانية اللي في `3-screenshots` بترتيبهم |
| Category | Lifestyle |
| Email | support@ancientssecrets.com |

الصور متاخدة من النسخة الموقّعة نفسها على محاكي.

## 7. الاختبار الداخلي الأول

1. Testing ← **Internal testing** ← Create new release.
2. ارفع `1-app/wadhakkir-1.2.4.aab`.
3. Release notes من `5-texts/ar-4-release-notes.txt`.
4. ضيف إيميلك في Testers، واحفظ، وابدأ النشر.
5. App bundle explorer ← Downloads ← ارفع `1-app/mapping-1.2.4.txt`، عشان تقارير الأعطال تبقى مقروءة.
6. **جرّب النقلة:** من موبايل عليه نسختنا، افتح رابط الاختبار واضغط Update. لازم يحدّث من غير ما يطلب مسح التطبيق، وعلاماتك تفضل مكانها. لو قال لازم تمسحه، يبقى المفتاح غلط: وقّف وكلّمني.

## 8. النشر للناس

Production ← Create release ← نفس النسخة ← اختار الدول ← **Send for review**. لو الحساب شخصي وجديد، Google ممكن يطلب اختبار مغلق قبلها. حساب الشركة بيعدّي عادة من غيره، وPlay Console هيقولك المطلوب.

كل نسخة بعد كده لازم رقمها يبقى أكبر من 13.

## 9. قرارات ليك قبل النشر العام

- حقك في نشر نص حصن المسلم.
- حقك في نشر كتب مركز تفسير جوّه التطبيق. «معاني الكلمات، الإصدار الأول» مكتوب عند المصدر إنه **غير منشور**، فالأحسن تاخد إذنهم مكتوب.
- المحتوى معتمد منك، ومفيش مراجع شرعي مسمّى راجعه: `content/ar/LINES_REVIEW_AR.md`.
