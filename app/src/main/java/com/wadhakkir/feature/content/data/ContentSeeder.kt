package com.wadhakkir.feature.content.data

import android.content.Context
import com.wadhakkir.feature.worship.data.WorshipLibraryStore

/**
 * Seeds the owner-approved المنشورات (Posts) content into Room once on first launch, then is a
 * no-op on every subsequent launch (idempotent + stable ids + guard). Mirrors [HadithSeeder].
 *
 * Content is OWNER-SUPPLIED verbatim (three categories, six articles, five videos). The app
 * never fabricates Quran, hadith, grades or attribution. See docs/CONTENT_ACCURACY.md.
 *
 * The worship library is added beside them as posts (see [LibraryPosts]).
 *
 * Videos are of two honest kinds:
 *  - BUNDLED: `videoAssetPath` -> an .mp4 under assets/videos/… played offline by VideoPlayer.
 *  - EXTERNAL: `videoUrl` -> a YouTube link opened in the browser/YouTube. NEVER presented as
 *    bundled/offline, never re-hosted. See ContentDetailScreen for the honest affordance.
 *
 * Why the seeder also upserts the topic rows: starter topics were inserted inside
 * MIGRATION_10_11, which only runs for users UPGRADING through v11. A FRESH install creates the
 * schema directly and runs no migration, so the topics would be missing. Upserting them here
 * (stable string PK, REPLACE) makes the three categories appear for every install.
 */
class ContentSeeder(context: Context, private val repository: ContentLibraryRepository) {
    private val appContext = context.applicationContext

    suspend fun seedIfNeeded() {
        // Two independent triggers decide whether to (re)seed, so neither a single sentinel nor a
        // stale install can hide incomplete content:
        //  1) a versioned marker (SharedPreferences) — bumped when the seed DEFINITION changes
        //     (e.g. new Intention records, or new per-item fields like notifyEligible) so the new
        //     rows reach installs that were already seeded under an older definition; and
        //  2) a presence check over every required id — repairs an interrupted/partial earlier
        //     seed even when the version already matches.
        // Upsert is a single Room transaction with stable ids + REPLACE: idempotent, dup-free, and
        // it never touches rows outside this owner-supplied set.
        val marker = appContext.getSharedPreferences(SEED_PREFS, Context.MODE_PRIVATE)
        val seededVersion = marker.getInt(SEED_VERSION_KEY, 0)
        // Any status counts as present: an archived or deleted row is not "missing" and is never re-seeded.
        val library = LibraryPosts.items(WorshipLibraryStore.current(appContext))
        val rows = ITEMS + library
        val existingIds = rows.map { it.id }.chunked(500).flatMap { repository.existingIds(it) }.toSet()
        val allPresent = rows.all { it.id in existingIds }
        if (seededVersion >= SEED_VERSION && allPresent) return
        // One Posts system (Room v28): bundled حسن الخلق / النية rows live in POSTS as topics.
        val unified = com.wadhakkir.feature.content.sync.ContentChangePlanner::unifiedSection
        repository.upsertSeed(
            (TOPICS + LibraryPosts.TOPICS).map { it.copy(section = unified(it.section)) },
            rows.map { it.copy(section = unified(it.section)) },
        )
        marker.edit().putInt(SEED_VERSION_KEY, SEED_VERSION).apply()
    }

    companion object {
        // Topic slugs — identical to the ids created in MIGRATION_10_11 so migrated and fresh
        // installs converge on the exact same rows.
        private const val TOPIC_DEATH = "death_hereafter"        // الموت والآخرة
        private const val TOPIC_REPENTANCE = "repentance_istighfar" // التوبة والاستغفار
        private const val TOPIC_PROVISION = "provision_trust"      // الرزق والتوكل
        private const val TOPIC_INTENTION = "intention_general"    // النية والإخلاص (seeded in MIGRATION_10_11)
        private const val TOPIC_CHARACTER = "character_general"     // حسن الخلق (seeded in MIGRATION_10_11)
        private const val TOPIC_CHARACTER_NEIGHBORS = "character_neighbors" // آداب الجار (MIGRATION_16_17)

        // Stable content_item ids. Nothing else writes content_item, so these reserved ranges are
        // collision-free. Posts use 1001–1011; Intention records use 1101–1107.
        private const val SENTINEL_ID = 1011L

        // Seed-definition version. Bump whenever TOPICS/ITEMS change (new rows or new per-item
        // fields) so already-seeded installs pick the change up on next launch. v1 = posts only;
        // v2 = + Intention records and per-item notifyEligible flags.
        // v3 = + researched posts (death/repentance/provision), Good Character neighbor-hadith,
        //      and an extra Intention record; Character topics upserted for fresh installs.
        private const val SEED_PREFS = "content_seed"
        private const val SEED_VERSION_KEY = "seed_version"
        // v4 = bundled video posts are notification-eligible (death/Hereafter videos were never sent).
        // v5 = the worship library (names of Allah, intentions, benefits of dhikr) as posts.
        private const val SEED_VERSION = 5

        private val TOPICS = listOf(
            ContentTopicEntity(id = TOPIC_DEATH, section = ContentSection.POSTS.name, titleAr = "الموت والآخرة", sortOrder = 0),
            ContentTopicEntity(id = TOPIC_REPENTANCE, section = ContentSection.POSTS.name, titleAr = "التوبة والاستغفار", sortOrder = 1),
            ContentTopicEntity(id = TOPIC_PROVISION, section = ContentSection.POSTS.name, titleAr = "الرزق والتوكل", sortOrder = 2),
            ContentTopicEntity(id = TOPIC_INTENTION, section = ContentSection.INTENTION.name, titleAr = "النية والإخلاص", sortOrder = 0),
            // Good Character topics — upserted so fresh installs (which run no migrations) show them.
            ContentTopicEntity(id = TOPIC_CHARACTER, section = ContentSection.CHARACTER.name, titleAr = "حسن الخلق", sortOrder = 0),
            ContentTopicEntity(id = TOPIC_CHARACTER_NEIGHBORS, section = ContentSection.CHARACTER.name, titleAr = "آداب الجار", sortOrder = 1),
        )

        /**
         * One short, standalone record per intention (never five bundled in one post), so each can
         * carry its own title, body and stable deep-link id. These are editorial reminders of the
         * CONCEPT of renewing intention — they deliberately carry no Quran/hadith attribution, so
         * nothing sacred is invented or misquoted. Final wording is owner-refinable.
         */
        private fun intention(id: Long, titleAr: String, bodyAr: String, sortOrder: Int) =
            ContentItemEntity(
                id = id,
                section = ContentSection.INTENTION.name,
                topicId = TOPIC_INTENTION,
                type = ContentType.ARTICLE.name,
                titleAr = titleAr,
                bodyAr = bodyAr,
                sortOrder = sortOrder,
                notifyEligible = true, // each intention is a notification-ready record
            )

        private fun article(
            id: Long,
            topicId: String,
            titleAr: String,
            bodyAr: String,
            referenceAr: String? = null,
            sourceAr: String? = null,
            gradeAr: String? = null,
            sortOrder: Int,
        ) = ContentItemEntity(
            id = id,
            section = ContentSection.POSTS.name,
            topicId = topicId,
            type = ContentType.ARTICLE.name,
            titleAr = titleAr,
            bodyAr = bodyAr,
            referenceAr = referenceAr,
            sourceAr = sourceAr,
            gradeAr = gradeAr,
            sortOrder = sortOrder,
            notifyEligible = true, // short editorial posts are good general-reminder candidates
        )

        private fun bundledVideo(id: Long, topicId: String, titleAr: String, assetPath: String, sortOrder: Int) =
            ContentItemEntity(
                id = id,
                section = ContentSection.POSTS.name,
                topicId = topicId,
                type = ContentType.VIDEO.name,
                titleAr = titleAr,
                videoAssetPath = assetPath,
                sourceAr = "فيديو مُضمَّن داخل التطبيق — يُشغَّل دون اتصال بالإنترنت",
                sortOrder = sortOrder,
                notifyEligible = true, // a bundled video post is a complete post like any other
            )

        private fun externalVideo(id: Long, topicId: String, titleAr: String, authorAr: String, url: String, sortOrder: Int) =
            ContentItemEntity(
                id = id,
                section = ContentSection.POSTS.name,
                topicId = topicId,
                type = ContentType.VIDEO.name,
                titleAr = titleAr,
                authorAr = authorAr,
                videoUrl = url,
                sourceAr = "يوتيوب — فيديو خارجي يُفتح خارج التطبيق (يتطلب اتصالاً بالإنترنت)",
                sortOrder = sortOrder,
            )

        private val ITEMS: List<ContentItemEntity> = listOf(
            // ===================== الموت والآخرة =====================
            article(
                id = 1001L, topicId = TOPIC_DEATH, sortOrder = 1,
                titleAr = "الموت مش بعيد",
                referenceAr = "آل عمران: 185",
                bodyAr = """
                    الموت مش موعد نعرفه ونستعد له قبلها بأيام. ممكن الإنسان يخطط لبكرة، ويؤجل التوبة، ويؤخر رد الحقوق، وينسى أن عمره مش مضمون.

                    قال الله تعالى:
                    ﴿كُلُّ نَفْسٍ ذَائِقَةُ الْمَوْتِ ۖ وَإِنَّمَا تُوَفَّوْنَ أُجُورَكُمْ يَوْمَ الْقِيَامَةِ﴾ [آل عمران: 185].

                    تذكّر الموت مش معناه إنك تسيب حياتك أو تيأس من الدنيا؛ معناه إنك تعيشها وأنت عارف إنها طريق، وإنك هتقابل ربنا بأعمالك.

                    اسأل نفسك: لو كان النهارده آخر يوم في عمري، إيه العمل اللي أتمنى أكون عملته؟
                """.trimIndent(),
            ),
            article(
                id = 1002L, topicId = TOPIC_DEATH, sortOrder = 2,
                titleAr = "ماذا أعددت لغد؟",
                referenceAr = "الحشر: 18",
                bodyAr = """
                    قال الله تعالى:
                    ﴿يَا أَيُّهَا الَّذِينَ آمَنُوا اتَّقُوا اللَّهَ وَلْتَنْظُرْ نَفْسٌ مَا قَدَّمَتْ لِغَدٍ﴾ [الحشر: 18].

                    الآية بتدعونا لمحاسبة النفس: مش بس نفكر في اللي عملناه النهارده، لكن نفكر في اللي هنلاقيه عند الله.

                    هل حافظت على صلاتك؟ هل ظلمت حد؟ هل فيه حق لسه مرجعتوش؟ هل فيه ذنب محتاج توبة؟ هل فيه خير تقدر تبدأه؟

                    مش المطلوب إنك تكون بلا أخطاء، لكن المطلوب ألا تعيش غافلًا عن إصلاح نفسك.

                    ابدأ النهارده بعمل صالح، وردّ حق، وتوبة صادقة.
                """.trimIndent(),
            ),
            bundledVideo(
                id = 1003L, topicId = TOPIC_DEATH, sortOrder = 3,
                titleAr = "الموت والآخرة",
                assetPath = "videos/death_hereafter/death.mp4",
            ),
            bundledVideo(
                id = 1004L, topicId = TOPIC_DEATH, sortOrder = 4,
                titleAr = "الاستعداد للموت",
                assetPath = "videos/death_hereafter/ready_for_death.mp4",
            ),
            externalVideo(
                id = 1005L, topicId = TOPIC_DEATH, sortOrder = 5,
                titleAr = "الموت — الشيخ خالد الراشد",
                authorAr = "الشيخ خالد الراشد",
                url = "https://www.youtube.com/watch?v=sc6mWlEgLUU",
            ),

            // ===================== التوبة والاستغفار =====================
            article(
                id = 1006L, topicId = TOPIC_REPENTANCE, sortOrder = 6,
                titleAr = "لا تؤجل التوبة",
                referenceAr = "الزمر: 53",
                bodyAr = """
                    أحيانًا الإنسان يعرف إن فيه ذنب لازم يسيبه، لكنه يقول: لما أخلص، لما أتجوز، لما ظروفي تتحسن، لما أبقى مستعد.

                    لكن مين ضمن لك إن بكرة هييجي؟

                    قال الله تعالى:
                    ﴿قُلْ يَا عِبَادِيَ الَّذِينَ أَسْرَفُوا عَلَىٰ أَنْفُسِهِمْ لَا تَقْنَطُوا مِنْ رَحْمَةِ اللَّهِ ۚ إِنَّ اللَّهَ يَغْفِرُ الذُّنُوبَ جَمِيعًا﴾ [الزمر: 53].

                    مهما كان ذنبك، باب التوبة مفتوح. لا تجعل الشيطان يقنعك إنك بعيد لدرجة إنك لا تستطيع الرجوع.

                    ابدأ بالتوقف عن الذنب، والندم عليه، والعزم الصادق على عدم العودة إليه، وردّ الحقوق لأصحابها إن كان الذنب متعلقًا بحقوق الناس.

                    متستناش تبقى أحسن علشان تتوب؛ توب علشان تبدأ تبقى أحسن.
                """.trimIndent(),
            ),
            article(
                id = 1007L, topicId = TOPIC_REPENTANCE, sortOrder = 7,
                titleAr = "لا تضمن أن لديك وقتًا آخر",
                referenceAr = "رواه الترمذي (3537)",
                sourceAr = "سنن الترمذي",
                gradeAr = "حسن غريب (الترمذي)، وصححه الألباني",
                bodyAr = """
                    قال رسول الله ﷺ:
                    «إن الله يقبل توبة العبد ما لم يغرغر».

                    رواه الترمذي (3537)، وحكم عليه الترمذي بأنه حسن غريب، وصححه الألباني.

                    التوبة مش قرار نؤجله لوقت الفراغ. كل يوم بنعيشه فرصة جديدة للرجوع إلى الله.

                    لو وقعت في الذنب، ارجع. ولو تكرر منك، جدد توبتك وجاهد نفسك، ولا تجعل تكرار الخطأ سببًا لليأس.

                    لا تجعل آخر فرصة للتوبة هي آخر لحظة في حياتك.
                """.trimIndent(),
            ),
            externalVideo(
                id = 1008L, topicId = TOPIC_REPENTANCE, sortOrder = 8,
                titleAr = "احذر من تأخير التوبة — الشيخ أحمد جلال",
                authorAr = "الشيخ أحمد جلال",
                url = "https://www.youtube.com/watch?v=nVU5VVYZ8bY",
            ),

            // ===================== الرزق والتوكل =====================
            article(
                id = 1009L, topicId = TOPIC_PROVISION, sortOrder = 9,
                titleAr = "رزقك مش بإيد الناس",
                referenceAr = "الطلاق: 2–3",
                bodyAr = """
                    ممكن تقلق من شغل لسه مجاش، أو فرصة ضاعت، أو مستقبل مش واضح.

                    لكن افتكر إن الناس أسباب، مش أصحاب الرزق. اسعَ، واتعلم، واشتغل، وخد بالأسباب، لكن متعلّقش قلبك بالأسباب وتنسى رب الأسباب.

                    قال الله تعالى:
                    ﴿وَمَن يَتَّقِ اللَّهَ يَجْعَل لَّهُ مَخْرَجًا ۝ وَيَرْزُقْهُ مِنْ حَيْثُ لَا يَحْتَسِبُ﴾ [الطلاق: 2–3].

                    مش معنى التوكل إنك تقعد من غير سعي؛ معنى التوكل إنك تعمل اللي عليك وتفوّض النتيجة لله.

                    اعمل بالأسباب، لكن لا تجعل خوفك على الرزق أكبر من ثقتك بربك.
                """.trimIndent(),
            ),
            article(
                id = 1010L, topicId = TOPIC_PROVISION, sortOrder = 10,
                titleAr = "الطير بتسعى وربنا بيرزقها",
                referenceAr = "رواه الترمذي (2344)",
                sourceAr = "سنن الترمذي",
                gradeAr = "حسن صحيح (الترمذي)",
                bodyAr = """
                    قال رسول الله ﷺ:
                    «لو أنكم كنتم توكلون على الله حق توكله لرزقتم كما يرزق الطير، تغدو خماصًا وتروح بطانًا».

                    رواه الترمذي (2344)، وقال: حسن صحيح.

                    تأمل الطير: بتخرج في أول النهار تبحث عن رزقها، وترجع وقد رزقها الله.

                    الحديث مش دعوة للكسل أو انتظار الرزق من غير عمل؛ بل يعلّمنا إن السعي مطلوب، وإن القلب يعتمد على الله.

                    اشتغل، وابحث عن الحلال، وطوّر نفسك، لكن لا تجعل القلق يسرق منك طمأنينة التوكل.

                    رزقك عند الله، وسعيك عبادة إذا صلحت نيتك وكان عملك حلالًا.
                """.trimIndent(),
            ),
            externalVideo(
                id = SENTINEL_ID, topicId = TOPIC_PROVISION, sortOrder = 11,
                titleAr = "لو توكلتم على الله حق توكله لرزقكم كما يرزق الطير — د. فريد الأنصاري",
                authorAr = "د. فريد الأنصاري",
                url = "https://www.youtube.com/watch?v=RQ4K64zlgYE",
            ),

            // ===================== النية (كل نيّة منشور مستقل) =====================
            intention(
                id = 1101L, sortOrder = 1,
                titleAr = "نيّة الصلاة",
                bodyAr = "اجعل صلاتك امتثالًا لأمر الله وشكرًا له، لا مجرد حركات تُؤدَّى بالعادة. جدِّد نيّتك قبل التكبير.",
            ),
            intention(
                id = 1102L, sortOrder = 2,
                titleAr = "نيّة الذِّكر",
                bodyAr = "اذكر الله بقلبٍ حاضر يحبّه ويعظّمه، لا لمجرد إكمال عدد. النيّة الصادقة تُحيي الذِّكر.",
            ),
            intention(
                id = 1103L, sortOrder = 3,
                titleAr = "نيّة الأكل",
                bodyAr = "انوِ بأكلك الحلال أن تتقوّى على طاعة الله والقيام بما ينفعك وينفع من حولك.",
            ),
            intention(
                id = 1104L, sortOrder = 4,
                titleAr = "نيّة العمل",
                bodyAr = "انوِ بعملك كسب الرزق الحلال، والإنفاق على من تعول، والاستغناء عن سؤال الناس.",
            ),
            intention(
                id = 1105L, sortOrder = 5,
                titleAr = "نيّة الزواج",
                bodyAr = "انوِ بزواجك العفاف وإسكان القلب وبناء أسرة صالحة تعين على الخير.",
            ),
            intention(
                id = 1106L, sortOrder = 6,
                titleAr = "نيّة التعلّم",
                bodyAr = "انوِ بطلب العلم أن تنفع نفسك وغيرك، وأن تعمل بما تعلّمت لا أن تجمعه فحسب.",
            ),
            intention(
                id = 1107L, sortOrder = 7,
                titleAr = "نيّة النوم",
                bodyAr = "انوِ بنومك راحةً تستعيد بها قوّتك لعبادة الله والعمل النافع بعدها.",
            ),

            // ===================== منشورات جديدة (مصادرها موثّقة) =====================
            // الموت والآخرة
            article(
                id = 1012L, topicId = TOPIC_DEATH, sortOrder = 12,
                titleAr = "لا تجعل الدنيا تنسيك الغد",
                referenceAr = "آل عمران: 185",
                sourceAr = "القرآن الكريم",
                bodyAr = """
                    كل نفس هتذوق الموت، ومحدش يعرف عمره هينتهي إمتى. افتكر إن النجاح الحقيقي مش في اللي جمعته في الدنيا، لكن في النجاة يوم القيامة.

                    قال الله تعالى:
                    ﴿كُلُّ نَفْسٍ ذَائِقَةُ الْمَوْتِ وَإِنَّمَا تُوَفَّوْنَ أُجُورَكُمْ يَوْمَ الْقِيَامَةِ ۖ فَمَن زُحْزِحَ عَنِ النَّارِ وَأُدْخِلَ الْجَنَّةَ فَقَدْ فَازَ﴾

                    المصدر: سورة آل عمران، الآية 185.

                    اسأل نفسك: ماذا قدمت للقاء الله اليوم؟
                """.trimIndent(),
            ),
            // التوبة والاستغفار
            article(
                id = 1013L, topicId = TOPIC_REPENTANCE, sortOrder = 13,
                titleAr = "ارجع إلى الله ولا تيأس",
                referenceAr = "الزمر: 53",
                sourceAr = "القرآن الكريم",
                bodyAr = """
                    مهما أخطأت، لا تجعل ذنبك يمنعك من الرجوع إلى الله. لا تؤجل التوبة، ولا تيأس من رحمته.

                    قال الله تعالى:
                    ﴿قُلْ يَا عِبَادِيَ الَّذِينَ أَسْرَفُوا عَلَىٰ أَنْفُسِهِمْ لَا تَقْنَطُوا مِنْ رَحْمَةِ اللَّهِ ۚ إِنَّ اللَّهَ يَغْفِرُ الذُّنُوبَ جَمِيعًا ۚ إِنَّهُ هُوَ الْغَفُورُ الرَّحِيمُ﴾

                    المصدر: سورة الزمر، الآية 53.

                    ابدأ بالرجوع الآن، ولا تنتظر أن تصبح بلا أخطاء حتى تتوب.
                """.trimIndent(),
            ),
            // الرزق والتوكل
            article(
                id = 1014L, topicId = TOPIC_PROVISION, sortOrder = 14,
                titleAr = "توكل على الله وخذ بالأسباب",
                sourceAr = "جامع الترمذي (2344)",
                gradeAr = "حسن صحيح (الترمذي)",
                bodyAr = """
                    اسعَ في رزقك، وتعلم، واعمل، وابحث عن الحلال. لكن لا تجعل خوفك من المستقبل ينسيك أن الرزق بيد الله.

                    قال رسول الله ﷺ:
                    «لَوْ أَنَّكُمْ كُنْتُمْ تَوَكَّلُونَ عَلَى اللَّهِ حَقَّ تَوَكُّلِهِ لَرُزِقْتُمْ كَمَا تُرْزَقُ الطَّيْرُ، تَغْدُو خِمَاصًا وَتَرُوحُ بِطَانًا».

                    المصدر: جامع الترمذي، حديث 2344. قال الترمذي: حسن صحيح.

                    التوكل ليس ترك السعي؛ الطير تخرج وتبحث عن رزقها، والقلب يعتمد على الله.
                """.trimIndent(),
            ),
            // حسن الخلق — آداب الجار (نصّ موثّق مع مصدره ودرجته)
            ContentItemEntity(
                id = 1301L,
                section = ContentSection.CHARACTER.name,
                topicId = TOPIC_CHARACTER_NEIGHBORS,
                type = ContentType.ARTICLE.name,
                titleAr = "لا تجعل عبادتك تنسيك حقوق الناس",
                sourceAr = "الأدب المفرد (119)؛ مسند أحمد (9675)",
                gradeAr = "صحيح — صححه الألباني في صحيح الأدب المفرد (88)",
                sortOrder = 1,
                notifyEligible = true,
                bodyAr = """
                    قد يكثر الإنسان من الصلاة والصيام والصدقة، لكنه يؤذي جيرانه بلسانه. حسن العبادة لا يبرر ظلم الناس أو إيذاءهم.

                    عن أبي هريرة رضي الله عنه، ورد في الحديث ذكر امرأة تكثر من الصلاة والصيام والصدقة وتؤذي جيرانها بلسانها، فقال النبي ﷺ: «هي في النار»، وذكر امرأة أخرى تصلي المكتوبة وتتصدق ولا تؤذي أحدًا فقال: «هي في الجنة».

                    المصدر: الأدب المفرد، حديث 119؛ ومسند أحمد، حديث 9675. صححه الألباني في صحيح الأدب المفرد، رقم 88.

                    أحسن إلى جارك، واحفظ لسانك، وراجع معاملتك مع الناس.
                """.trimIndent(),
            ),
            // النية — منشور مستقل (استحضار القصد قبل العمل)
            ContentItemEntity(
                id = 1108L,
                section = ContentSection.INTENTION.name,
                topicId = TOPIC_INTENTION,
                type = ContentType.ARTICLE.name,
                titleAr = "قبل أن تبدأ… لماذا تفعل هذا؟",
                sourceAr = "صحيح البخاري (1)",
                sortOrder = 8,
                notifyEligible = true,
                bodyAr = """
                    أحيانًا تتحول العبادة والعمل اليومي إلى عادة نكررها دون أن نستحضر النية. قبل الصلاة، وقراءة القرآن، والذكر، والأكل، والعمل، اسأل نفسك: لماذا أفعل هذا؟

                    قال رسول الله ﷺ:
                    «إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى».

                    المصدر: صحيح البخاري، حديث 1.

                    جدد قصدك، واجعل أعمالك المباحة وعباداتك لله وبالطريقة المشروعة.

                    لا تجعل التذكير بالنية صيغة لفظية مبتدعة أو شرطًا لصحة العمل؛ هو تذكير بمراجعة قصد القلب.
                """.trimIndent(),
            ),
        )
    }
}
