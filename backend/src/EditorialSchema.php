<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * Field definitions of every editorial kind. One table drives validation, the dashboard form, the
 * public catalog projection and the import of the app's bundled text, so they cannot drift apart.
 *
 * Field types: text, textarea, enum, multi, item (a link to another editorial item of `ref` kind),
 * post (a post id), hadith (a hadith id), int, date. `public` => false keeps a field out of /catalog.
 */
final class EditorialSchema
{
    public const PRAYERS = ['fajr' => 'الفجر', 'dhuhr' => 'الظهر', 'asr' => 'العصر', 'maghrib' => 'المغرب', 'isha' => 'العشاء'];

    public const WEEKDAYS = ['sat' => 'السبت', 'sun' => 'الأحد', 'mon' => 'الاثنين', 'tue' => 'الثلاثاء', 'wed' => 'الأربعاء', 'thu' => 'الخميس', 'fri' => 'الجمعة'];

    /** Fasting occasions, the same set as the app's FastingOccasion. */
    public const FASTING_DAYS = [
        'monday' => 'الاثنين', 'thursday' => 'الخميس', 'white_day' => 'الأيام البيض', 'shawwal' => 'ست من شوال',
        'dhul_hijjah' => 'عشر ذي الحجة', 'arafah' => 'يوم عرفة', 'tasua' => 'تاسوعاء', 'ashura' => 'عاشوراء',
    ];

    /** Reminder occasions the app reads. Each lists the slots its texts may use. */
    public const OCCASIONS = [
        'prayer_before' => 'قبل الصلاة',
        'prayer_at' => 'عند دخول وقت الصلاة',
        'prayer_after' => 'بعد الصلاة',
        'adhkar_morning' => 'أذكار الصباح',
        'adhkar_evening' => 'أذكار المساء',
        'adhkar_sleep' => 'أذكار النوم',
        'fasting_eve' => 'سؤال صيام الغد (مساءً)',
        'fasting_prefajr' => 'السحور قبل الفجر',
        'fasting_midday' => 'منتصف يوم الصيام',
    ];

    public const OCCASION_SLOTS = [
        'prayer_before' => ['prayer', 'minutes', 'minutes_phrase', 'intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
        'prayer_at' => ['prayer', 'intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
        'prayer_after' => ['prayer', 'intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
        'adhkar_morning' => ['intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
        'adhkar_evening' => ['intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
        'adhkar_sleep' => ['intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
        'fasting_eve' => ['occasion', 'intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
        'fasting_prefajr' => ['occasion', 'intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
        'fasting_midday' => ['occasion', 'intention', 'name', 'meaning', 'reference', 'benefit', 'hadith', 'post_title'],
    ];

    /** Arabic names of the placeholders. The dashboard shows `{prayer}` as `[اسم الصلاة]`, so each must be unique. */
    public const SLOT_LABELS = [
        'prayer' => 'اسم الصلاة', 'minutes' => 'عدد الدقائق', 'minutes_phrase' => 'المدة المتبقية',
        'intention' => 'النية', 'name' => 'اسم الله', 'meaning' => 'معنى الاسم', 'reference' => 'مرجع المعنى',
        'benefit' => 'الفائدة', 'hadith' => 'نص الحديث', 'post_title' => 'عنوان المنشور', 'occasion' => 'مناسبة الصيام',
    ];

    /** Arabic names of the slots a notification combination may define. */
    public const COMBO_SLOT_LABELS = [
        'intention' => 'النية', 'dhikr' => 'الذكر', 'name' => 'اسم الله ومعناه', 'verse' => 'الآية', 'quote' => 'القول المنقول',
        'benefit' => 'الفائدة', 'preparation' => 'التهيئة للصلاة', 'in_prayer' => 'الاسم في الصلاة', 'life' => 'الاسم في الحياة',
        'meaning' => 'المعنى', 'special' => 'خاص بهذه الصلاة', 'action' => 'التطبيق العملي', 'duha' => 'الضحى', 'line' => 'سطر التذكير',
        'night' => 'قيام الليل', 'sunnah' => 'السنة الراتبة', 'sitting' => 'الجلوس بعد الصلاة', 'witr' => 'الوتر',
    ];

    public const CONTEXTS = [
        'work' => 'العمل', 'income' => 'الكسب الحلال والرزق', 'food' => 'الطعام', 'sleep' => 'النوم', 'travel' => 'السفر',
        'study' => 'الدراسة', 'family' => 'الأسرة', 'wudu' => 'الوضوء', 'mosque' => 'المسجد', 'before_prayer' => 'قبل الصلاة',
        'after_prayer' => 'بعد الصلاة', 'prayer' => 'الصلاة', 'dua' => 'الدعاء', 'dhikr' => 'الذكر', 'quran' => 'القرآن',
        'fasting' => 'الصيام', 'ramadan' => 'رمضان', 'repentance' => 'التوبة والاستغفار', 'hardship' => 'الشدة والهم',
        'sincerity' => 'الإخلاص والعمل الخفي', 'daily' => 'أعمال اليوم',
    ];

    public const REVIEW_STATES = [
        'unreviewed' => 'لم يُراجع',
        'editor_checked' => 'راجعه المحرر على المصدر',
        'scholar_reviewed' => 'راجعه مراجع شرعي مسمّى',
    ];

    public const KINDS = [
        'template' => ['label' => 'قالب إشعار', 'plural' => 'قوالب الإشعارات', 'titleField' => 'label', 'mainField' => 'body'],
        'intention' => ['label' => 'نية', 'plural' => 'النوايا', 'titleField' => 'text', 'mainField' => 'text'],
        'name' => ['label' => 'اسم من أسماء الله', 'plural' => 'أسماء الله الحسنى', 'titleField' => 'name', 'mainField' => 'name'],
        'benefit' => ['label' => 'فائدة', 'plural' => 'الفوائد والفضائل', 'titleField' => 'text', 'mainField' => 'text'],
        // Phase 1 worship library (content/ar): served only by /api/v1/catalog/worship, never by /api/v1/catalog.
        'worship' => ['label' => 'محتوى عبادة', 'plural' => 'مكتبة العبادة', 'titleField' => 'title', 'mainField' => 'full_post'],
        'pool' => ['label' => 'مجموعة تدوير', 'plural' => 'مجموعات التدوير', 'titleField' => 'title', 'mainField' => 'title'],
        'combo' => ['label' => 'تركيبة إشعار', 'plural' => 'تركيبات الإشعارات', 'titleField' => 'label', 'mainField' => 'body'],
    ];

    /** Kinds of the worship library; publishing a `worship` item needs a named scholar review. */
    public const WORSHIP_KINDS = ['worship', 'pool', 'combo'];

    public const WORSHIP_CATEGORIES = [
        'prayer_meanings' => 'معاني الصلاة', 'prayer_khushu' => 'الخشوع', 'prayer_intentions' => 'نوايا الصلاة',
        'prayer_preparation' => 'التهيئة للصلاة', 'prayer_benefits' => 'فضل الصلاة', 'prayer_adhkar' => 'الأذكار بعد الصلاة',
        'allah_names' => 'أسماء الله الحسنى', 'allah_names_posts' => 'منشورات الأسماء', 'work_intentions' => 'نوايا العمل',
        'daily_intentions' => 'نوايا العادات اليومية', 'morning_adhkar' => 'أذكار الصباح', 'evening_adhkar' => 'أذكار المساء',
        'sunrise_duha' => 'الشروق والضحى', 'night_prayer' => 'قيام الليل', 'witr' => 'الوتر', 'sunnah_prayers' => 'السنن الرواتب',
        'after_prayer_intentions' => 'نوايا ما بعد الصلاة', 'dhikr_benefits' => 'فوائد الذكر',
        'sleep_adhkar' => 'أذكار النوم والاستيقاظ', 'general_posts' => 'منشورات إيمانية عامة',
    ];

    public const CONTENT_TYPES = [
        'quran' => 'قرآن', 'hadith' => 'حديث', 'scholarly_explanation' => 'كلام أهل العلم',
        'educational_reflection' => 'تأمل تحريري', 'suggested_intention' => 'نية مقترحة', 'practical_advice' => 'نصيحة عملية',
    ];

    /** Moments a worship notification can be shown at (the app's scheduler events). */
    public const EVENTS = [
        'fajr' => 'الفجر', 'dhuhr' => 'الظهر', 'asr' => 'العصر', 'maghrib' => 'المغرب', 'isha' => 'العشاء',
        'before_prayer' => 'قبل الصلاة', 'after_prayer' => 'بعد الصلاة', 'sunrise' => 'الشروق', 'duha' => 'الضحى',
        'night' => 'قيام الليل', 'last_third' => 'الثلث الأخير', 'witr' => 'الوتر', 'sleep' => 'النوم', 'wake' => 'الاستيقاظ',
        'morning' => 'الصباح', 'evening' => 'المساء', 'work' => 'العمل', 'study' => 'الدراسة', 'daily' => 'اليوم',
    ];

    public const COMBO_OCCASIONS = [
        'prayer_at' => 'عند دخول وقت الصلاة', 'prayer_before' => 'قبل الصلاة', 'prayer_after' => 'بعد الصلاة',
        'sunrise' => 'الشروق', 'duha' => 'الضحى', 'night' => 'قيام الليل', 'last_third' => 'الثلث الأخير', 'witr' => 'الوتر',
        'sleep' => 'النوم', 'wake' => 'الاستيقاظ', 'adhkar_morning' => 'أذكار الصباح', 'adhkar_evening' => 'أذكار المساء',
        'work' => 'العمل', 'study' => 'الدراسة', 'daily' => 'اليوم',
    ];

    /** @return array<string,array<string,mixed>> field key => spec, in form order */
    public static function fields(string $kind): array
    {
        switch ($kind) {
            case 'template':
                return [
                    'label' => ['type' => 'text', 'label' => 'اسم داخلي للقالب', 'max' => 120, 'required' => true, 'public' => false],
                    'occasion' => ['type' => 'enum', 'label' => 'المناسبة', 'options' => self::OCCASIONS, 'required' => true],
                    'prayers' => ['type' => 'multi', 'label' => 'الصلوات (فارغ = كل الصلوات)', 'options' => self::PRAYERS],
                    'weekdays' => ['type' => 'multi', 'label' => 'أيام الأسبوع (فارغ = كل الأيام)', 'options' => self::WEEKDAYS],
                    'fasting_days' => ['type' => 'multi', 'label' => 'مناسبات الصيام (لقوالب الصيام فقط)', 'options' => self::FASTING_DAYS],
                    'title' => ['type' => 'text', 'label' => 'عنوان الإشعار', 'max' => 80, 'slots' => true],
                    'body' => ['type' => 'textarea', 'label' => 'النص المختصر', 'max' => 300, 'required' => true, 'slots' => true, 'rows' => 3],
                    'expanded' => ['type' => 'textarea', 'label' => 'النص الموسّع (اختياري)', 'max' => 1500, 'slots' => true, 'rows' => 5],
                    'cta' => ['type' => 'text', 'label' => 'نص زر المنشور', 'max' => 30, 'hint' => 'يظهر الزر فقط إذا ارتبط القالب بمنشور منشور فعلًا.'],
                    'intention_id' => ['type' => 'item', 'ref' => 'intention', 'label' => 'النية'],
                    'name_id' => ['type' => 'item', 'ref' => 'name', 'label' => 'اسم من أسماء الله'],
                    'benefit_id' => ['type' => 'item', 'ref' => 'benefit', 'label' => 'فائدة أو فضيلة'],
                    'hadith_id' => ['type' => 'hadith', 'label' => 'حديث'],
                    'post_id' => ['type' => 'post', 'label' => 'منشور أو فيديو مرتبط'],
                    'weight' => ['type' => 'int', 'label' => 'الوزن في التدوير (١ إلى ١٠)', 'min' => 1, 'max' => 10, 'default' => 1],
                    'active_from' => ['type' => 'date', 'label' => 'يبدأ من (اختياري)'],
                    'active_until' => ['type' => 'date', 'label' => 'ينتهي في (اختياري)'],
                    'notes' => ['type' => 'textarea', 'label' => 'ملاحظات داخلية', 'max' => 1000, 'public' => false, 'rows' => 2],
                ];
            case 'intention':
                return [
                    'text' => ['type' => 'textarea', 'label' => 'نص النية', 'max' => 300, 'required' => true, 'rows' => 2],
                    'contexts' => ['type' => 'multi', 'label' => 'السياقات', 'options' => self::CONTEXTS, 'required' => true],
                    'prayers' => ['type' => 'multi', 'label' => 'صلوات بعينها (اختياري)', 'options' => self::PRAYERS],
                    'name_id' => ['type' => 'item', 'ref' => 'name', 'label' => 'اسم من أسماء الله'],
                    'benefit_id' => ['type' => 'item', 'ref' => 'benefit', 'label' => 'فائدة أو فضيلة'],
                    'post_id' => ['type' => 'post', 'label' => 'منشور مرتبط'],
                    'weight' => ['type' => 'int', 'label' => 'الوزن في التدوير (١ إلى ١٠)', 'min' => 1, 'max' => 10, 'default' => 1],
                    'notes' => ['type' => 'textarea', 'label' => 'ملاحظات داخلية', 'max' => 1000, 'public' => false, 'rows' => 2],
                ];
            case 'name':
                return [
                    'name' => ['type' => 'text', 'label' => 'الاسم كما يظهر', 'max' => 40, 'required' => true],
                    'vocalized' => ['type' => 'text', 'label' => 'الاسم مشكولًا', 'max' => 60],
                    'aliases' => ['type' => 'text', 'label' => 'كلمات بحث بديلة (مفصولة بفواصل)', 'max' => 300],
                    'meaning' => ['type' => 'textarea', 'label' => 'المعنى المختصر', 'max' => 200, 'required' => true, 'rows' => 2],
                    'explanation' => ['type' => 'textarea', 'label' => 'الشرح التفصيلي', 'max' => 3000, 'rows' => 5],
                    'reflection' => ['type' => 'textarea', 'label' => 'تأمل عملي (كلام تحريري لا نص شرعي)', 'max' => 600, 'rows' => 3],
                    'quran_ref' => ['type' => 'text', 'label' => 'الدليل من القرآن (السورة ورقم الآية)', 'max' => 200],
                    'hadith_ref' => ['type' => 'text', 'label' => 'الدليل من السنة (المصدر والرقم والدرجة)', 'max' => 300],
                    'source_url' => ['type' => 'url', 'label' => 'رابط المصدر', 'max' => 500],
                    'contexts' => ['type' => 'multi', 'label' => 'السياقات المرتبطة', 'options' => self::CONTEXTS],
                    'prayers' => ['type' => 'multi', 'label' => 'صلوات مرتبطة', 'options' => self::PRAYERS],
                    'post_id' => ['type' => 'post', 'label' => 'منشور أو فيديو مرتبط'],
                    'review_state' => ['type' => 'enum', 'label' => 'حالة المراجعة', 'options' => self::REVIEW_STATES, 'required' => true, 'default' => 'unreviewed'],
                    'reviewer' => ['type' => 'text', 'label' => 'اسم المراجع الشرعي', 'max' => 120, 'hint' => 'مطلوب مع «راجعه مراجع شرعي مسمّى».'],
                    'notes' => ['type' => 'textarea', 'label' => 'ملاحظات داخلية', 'max' => 1000, 'public' => false, 'rows' => 2],
                ];
            case 'benefit':
                return [
                    'text' => ['type' => 'textarea', 'label' => 'نص الفائدة', 'max' => 500, 'required' => true, 'rows' => 3],
                    'evidence' => ['type' => 'textarea', 'label' => 'نص الدليل كما في المصدر', 'max' => 1000, 'rows' => 3],
                    'reference' => ['type' => 'text', 'label' => 'المرجع (الكتاب والرقم)', 'max' => 300],
                    'grade' => ['type' => 'text', 'label' => 'الدرجة ومن حكم بها', 'max' => 200],
                    'source_url' => ['type' => 'url', 'label' => 'رابط المصدر', 'max' => 500],
                    'contexts' => ['type' => 'multi', 'label' => 'السياقات', 'options' => self::CONTEXTS],
                    'fasting_days' => ['type' => 'multi', 'label' => 'مناسبات الصيام', 'options' => self::FASTING_DAYS],
                    'prayers' => ['type' => 'multi', 'label' => 'صلوات مرتبطة', 'options' => self::PRAYERS],
                    'post_id' => ['type' => 'post', 'label' => 'منشور مرتبط'],
                    'review_state' => ['type' => 'enum', 'label' => 'حالة المراجعة', 'options' => self::REVIEW_STATES, 'required' => true, 'default' => 'unreviewed'],
                    'reviewer' => ['type' => 'text', 'label' => 'اسم المراجع الشرعي', 'max' => 120],
                    'notes' => ['type' => 'textarea', 'label' => 'ملاحظات داخلية', 'max' => 1000, 'public' => false, 'rows' => 2],
                ];
            case 'worship':
                return [
                    'category' => ['type' => 'enum', 'label' => 'القسم', 'options' => self::WORSHIP_CATEGORIES, 'required' => true],
                    'content_type' => ['type' => 'enum', 'label' => 'نوع المحتوى', 'options' => self::CONTENT_TYPES, 'required' => true],
                    'title' => ['type' => 'text', 'label' => 'العنوان', 'max' => 300, 'required' => true],
                    'notification_title' => ['type' => 'text', 'label' => 'عنوان الإشعار', 'max' => 80],
                    'notification_short' => ['type' => 'textarea', 'label' => 'الإشعار المختصر (بلا مصادر ولا درجات)', 'max' => 200, 'required' => true, 'rows' => 2],
                    'notification_expanded' => ['type' => 'textarea', 'label' => 'الإشعار الموسّع', 'max' => 800, 'rows' => 4],
                    'full_post' => ['type' => 'textarea', 'label' => 'المنشور الكامل (مع الأدلة)', 'max' => 20000, 'required' => true, 'rows' => 10],
                    'practical_action' => ['type' => 'textarea', 'label' => 'تطبيق عملي', 'max' => 500, 'rows' => 2],
                    'arabic_text' => ['type' => 'textarea', 'label' => 'نص الذكر كما في المصدر', 'max' => 8000, 'rows' => 4],
                    'meaning' => ['type' => 'textarea', 'label' => 'المعنى', 'max' => 1500, 'rows' => 2],
                    'count' => ['type' => 'int', 'label' => 'العدد الثابت (٠ إن لم يثبت)', 'min' => 0, 'max' => 1000, 'default' => 0],
                    'count_note' => ['type' => 'text', 'label' => 'ملاحظة العدد', 'max' => 400],
                    'narration_note' => ['type' => 'textarea', 'label' => 'ملاحظة الروايات', 'max' => 800, 'rows' => 2],
                    'events' => ['type' => 'multi', 'label' => 'أوقات العرض', 'options' => self::EVENTS],
                    'prayers' => ['type' => 'multi', 'label' => 'صلوات بعينها', 'options' => self::PRAYERS],
                    'related_items' => ['type' => 'items', 'ref' => 'worship', 'label' => 'محتوى مرتبط (نوايا، أسماء، منشورات)', 'max' => 40],
                    'sources' => ['type' => 'json', 'label' => 'المصادر والدرجات', 'max' => 30000, 'rows' => 8],
                    'extra' => ['type' => 'json', 'label' => 'حقول خاصة بالقسم', 'max' => 20000, 'rows' => 6],
                    'review_state' => ['type' => 'enum', 'label' => 'حالة المراجعة', 'options' => self::REVIEW_STATES, 'required' => true, 'default' => 'unreviewed'],
                    'reviewer' => ['type' => 'text', 'label' => 'اسم المراجع الشرعي', 'max' => 120, 'hint' => 'مطلوب للنشر.'],
                    'reviewed_at' => ['type' => 'date', 'label' => 'تاريخ المراجعة'],
                    'notes' => ['type' => 'textarea', 'label' => 'ملاحظات داخلية', 'max' => 2000, 'public' => false, 'rows' => 2],
                ];
            case 'pool':
                return [
                    'title' => ['type' => 'text', 'label' => 'اسم المجموعة', 'max' => 120, 'required' => true],
                    'members' => ['type' => 'items', 'ref' => 'worship', 'label' => 'العناصر', 'max' => 200],
                    'rotation' => ['type' => 'enum', 'label' => 'طريقة الاختيار', 'options' => ['no_repeat_until_exhausted' => 'بلا تكرار حتى تنتهي المجموعة', 'random' => 'عشوائي'], 'required' => true, 'default' => 'no_repeat_until_exhausted'],
                    'cooldown_days' => ['type' => 'int', 'label' => 'أيام قبل تكرار العنصر نفسه', 'min' => 0, 'max' => 60, 'default' => 3],
                    'notes' => ['type' => 'textarea', 'label' => 'ملاحظات داخلية', 'max' => 1000, 'public' => false, 'rows' => 2],
                ];
            case 'combo':
                return [
                    'label' => ['type' => 'text', 'label' => 'اسم داخلي', 'max' => 120, 'required' => true, 'public' => false],
                    'occasion' => ['type' => 'enum', 'label' => 'المناسبة', 'options' => self::COMBO_OCCASIONS, 'required' => true],
                    'prayers' => ['type' => 'multi', 'label' => 'الصلوات (فارغ = كل الصلوات)', 'options' => self::PRAYERS],
                    'mode' => ['type' => 'enum', 'label' => 'النوع', 'options' => ['editorial' => 'تركيبة تحريرية ثابتة', 'rotating' => 'تدوير من المجموعات'], 'required' => true, 'default' => 'rotating'],
                    'title' => ['type' => 'text', 'label' => 'عنوان الإشعار', 'max' => 120, 'required' => true, 'slots' => true],
                    'body' => ['type' => 'textarea', 'label' => 'النص المختصر', 'max' => 300, 'required' => true, 'slots' => true, 'rows' => 2],
                    'expanded' => ['type' => 'textarea', 'label' => 'النص الموسّع', 'max' => 1200, 'slots' => true, 'rows' => 4],
                    'slots' => ['type' => 'json', 'label' => 'الخانات', 'max' => 4000, 'required' => true, 'rows' => 6],
                    'weight' => ['type' => 'int', 'label' => 'الوزن (١ إلى ١٠)', 'min' => 1, 'max' => 10, 'default' => 1],
                    'notes' => ['type' => 'textarea', 'label' => 'ملاحظات داخلية', 'max' => 1000, 'public' => false, 'rows' => 2],
                ];
        }
        throw new ValidationError('نوع غير معروف.');
    }

    public static function isKind(string $kind): bool
    {
        return isset(self::KINDS[$kind]);
    }

    /**
     * Validates raw form/JSON input into a clean data array. Unknown keys are dropped; every text is
     * trimmed and length-checked; enum/multi values must be in their allowlist; placeholders must be
     * among the slots of the chosen occasion.
     *
     * @param array<string,mixed> $in
     * @return array<string,mixed>
     */
    public static function validate(string $kind, array $in): array
    {
        $out = [];
        foreach (self::fields($kind) as $key => $f) {
            $raw = $in[$key] ?? null;
            $label = (string) $f['label'];
            switch ($f['type']) {
                case 'text':
                case 'textarea':
                case 'url':
                    $v = trim(str_replace("\r\n", "\n", (string) ($raw ?? '')));
                    if ($v === '') {
                        if (!empty($f['required'])) {
                            throw new ValidationError("الحقل «{$label}» مطلوب.");
                        }
                        $out[$key] = '';
                        break;
                    }
                    if (mb_strlen($v, 'UTF-8') > (int) $f['max']) {
                        throw new ValidationError("الحقل «{$label}» أطول من {$f['max']} حرفًا.");
                    }
                    if (!mb_check_encoding($v, 'UTF-8') || preg_match('/[\x00-\x08\x0B\x0C\x0E-\x1F]/', $v)) {
                        throw new ValidationError("الحقل «{$label}» يحتوي على رموز غير مسموحة.");
                    }
                    if ($f['type'] === 'url') {
                        $v = (string) Validation::optionalUrl($v, $label);
                    }
                    $out[$key] = $v;
                    break;
                case 'enum':
                    $v = (string) ($raw ?? ($f['default'] ?? ''));
                    if ($v === '' && empty($f['required'])) {
                        $out[$key] = '';
                        break;
                    }
                    if (!isset($f['options'][$v])) {
                        throw new ValidationError("اختر قيمة صحيحة للحقل «{$label}».");
                    }
                    $out[$key] = $v;
                    break;
                case 'multi':
                    $vals = is_array($raw) ? $raw : ($raw === null || $raw === '' ? [] : explode(',', (string) $raw));
                    $clean = [];
                    foreach ($vals as $v) {
                        $v = trim((string) $v);
                        if ($v === '') {
                            continue;
                        }
                        if (!isset($f['options'][$v])) {
                            throw new ValidationError("قيمة غير معروفة في «{$label}».");
                        }
                        $clean[$v] = true;
                    }
                    // Allowlist order, so the same choice always serialises the same way.
                    $out[$key] = array_values(array_filter(array_keys($f['options']), function ($k) use ($clean) { return isset($clean[$k]); }));
                    if (!$out[$key] && !empty($f['required'])) {
                        throw new ValidationError("اختر قيمة واحدة على الأقل في «{$label}».");
                    }
                    break;
                case 'item':
                    $v = trim((string) ($raw ?? ''));
                    if ($v !== '' && !preg_match('/^[a-z0-9_]{3,64}$/', $v)) {
                        throw new ValidationError("الاختيار في «{$label}» لم يعد موجودًا. اختر من القائمة مرة أخرى.");
                    }
                    $out[$key] = $v;
                    break;
                case 'post':
                case 'hadith':
                    $v = strtolower(trim((string) ($raw ?? '')));
                    if ($v !== '' && !preg_match('/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/', $v)) {
                        throw new ValidationError("الاختيار في «{$label}» لم يعد موجودًا. اختر من القائمة مرة أخرى.");
                    }
                    $out[$key] = $v;
                    break;
                case 'int':
                    $v = $raw === null || $raw === '' ? (int) ($f['default'] ?? 0) : $raw;
                    if (!is_int($v) && !ctype_digit((string) $v)) {
                        throw new ValidationError("الحقل «{$label}» يجب أن يكون رقمًا.");
                    }
                    $v = (int) $v;
                    if ($v < (int) $f['min'] || $v > (int) $f['max']) {
                        throw new ValidationError("الحقل «{$label}» خارج المدى المسموح.");
                    }
                    $out[$key] = $v;
                    break;
                case 'items':
                    $vals = is_array($raw) ? $raw : ($raw === null || trim((string) $raw) === '' ? [] : preg_split('/[\s,،]+/u', trim((string) $raw)));
                    $clean = [];
                    foreach ($vals as $v) {
                        $v = trim((string) $v);
                        if ($v === '') {
                            continue;
                        }
                        if (!preg_match('/^[a-z0-9_]{3,64}$/', $v)) {
                            throw new ValidationError("أحد الاختيارات في «{$label}» لم يعد موجودًا. اختر من القائمة مرة أخرى.");
                        }
                        $clean[$v] = true;
                    }
                    if (count($clean) > (int) $f['max']) {
                        throw new ValidationError("اخترت في «{$label}» أكثر من {$f['max']} عنصرًا. احذف بعضها.");
                    }
                    $out[$key] = array_keys($clean);
                    break;
                case 'json':
                    $v = $raw;
                    if (is_string($v)) {
                        $v = trim($v);
                        $v = $v === '' ? [] : json_decode($v, true);
                        if (!is_array($v)) {
                            throw new ValidationError("تعذّرت قراءة «{$label}». أعد فتح الصفحة ثم عدّل الحقل.");
                        }
                    } elseif ($v === null) {
                        $v = [];
                    } elseif (!is_array($v)) {
                        throw new ValidationError("تعذّرت قراءة «{$label}». أعد فتح الصفحة ثم عدّل الحقل.");
                    }
                    if (!$v && !empty($f['required'])) {
                        throw new ValidationError("الحقل «{$label}» مطلوب.");
                    }
                    $encoded = (string) json_encode($v, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
                    if (strlen($encoded) > (int) $f['max'] * 2) {
                        throw new ValidationError("الحقل «{$label}» أكبر من الحد المسموح.");
                    }
                    $out[$key] = $v;
                    break;
                case 'date':
                    $v = trim((string) ($raw ?? ''));
                    if ($v !== '' && (!preg_match('/^\d{4}-\d{2}-\d{2}$/', $v) || !checkdate((int) substr($v, 5, 2), (int) substr($v, 8, 2), (int) substr($v, 0, 4)))) {
                        throw new ValidationError("التاريخ في «{$label}» غير صالح.");
                    }
                    $out[$key] = $v;
                    break;
            }
        }
        if ($kind === 'template') {
            $allowed = self::OCCASION_SLOTS[$out['occasion']];
            foreach (['title', 'body', 'expanded'] as $k) {
                foreach (TemplateRenderer::slotsIn((string) $out[$k]) as $slot) {
                    if (!in_array($slot, $allowed, true)) {
                        throw new ValidationError("[" . (self::SLOT_LABELS[$slot] ?? $slot) . "] لا يصلح لمناسبة «" . self::OCCASIONS[$out['occasion']] . "». احذفه من النص أو اختر مناسبة أخرى.");
                    }
                }
                if (TemplateRenderer::hasMalformedBraces((string) $out[$k])) {
                    throw new ValidationError('في النص قوس { أو } زائد. احذفه، وأضف الكلمات المتغيّرة من الأزرار التي تحت الحقل.');
                }
            }
            if ($out['active_from'] !== '' && $out['active_until'] !== '' && $out['active_until'] < $out['active_from']) {
                throw new ValidationError('تاريخ الانتهاء قبل تاريخ البدء.');
            }
        }
        if ($kind === 'combo') {
            self::validateSlots($out);
        }
        if (isset($out['review_state']) && $out['review_state'] === 'scholar_reviewed' && trim((string) $out['reviewer']) === '') {
            throw new ValidationError('اكتب اسم المراجع الشرعي قبل اختيار «راجعه مراجع شرعي مسمّى».');
        }
        return $out;
    }

    /**
     * A combo slot is one of {"fixed": id, "field": f}, {"pool": id, "field": f} or
     * {"linked": slot, "via": related_items|self, "field": f}; the text may only use its own slots plus
     * {prayer} and {minutes_phrase}, which the app fills.
     *
     * @param array<string,mixed> $out
     */
    private static function validateSlots(array $out): void
    {
        $fields = ['short', 'action', 'name_prayer', 'name_life', 'name_line', 'verse', 'quote_line'];
        $names = [];
        $label = static function ($name): string { return '«' . (self::COMBO_SLOT_LABELS[$name] ?? $name) . '»'; };
        foreach ($out['slots'] as $name => $spec) {
            if (!is_string($name) || !preg_match('/^[a-z_]{2,24}$/', $name) || !is_array($spec)) {
                throw new ValidationError('اسم خانة غير صالح.');
            }
            if (!in_array($spec['field'] ?? '', $fields, true)) {
                throw new ValidationError('الخانة ' . $label($name) . ': اختر ما الذي يظهر منها.');
            }
            $refs = array_intersect(array_keys($spec), ['fixed', 'pool', 'linked']);
            if (count($refs) !== 1) {
                throw new ValidationError('الخانة ' . $label($name) . ': اختر من أين يأتي نصها.');
            }
            $ref = (string) $spec[reset($refs)];
            if (isset($spec['linked'])) {
                if (!isset($names[$ref]) || !in_array($spec['via'] ?? '', ['related_items', 'self'], true)) {
                    throw new ValidationError('الخانة ' . $label($name) . ': اربطها بخانة تسبقها في القائمة.');
                }
            } elseif (!preg_match('/^[a-z0-9_]{3,64}$/', $ref)) {
                throw new ValidationError('الخانة ' . $label($name) . ': اختر النص أو المجموعة من القائمة.');
            }
            $names[$name] = true;
        }
        foreach (['title', 'body', 'expanded'] as $k) {
            foreach (TemplateRenderer::slotsIn((string) $out[$k]) as $slot) {
                if (!isset($names[$slot]) && !in_array($slot, ['prayer', 'minutes_phrase'], true)) {
                    throw new ValidationError('النص يستعمل ' . $label($slot) . ' ولا توجد خانة بهذا الاسم. أضف الخانة أو احذفها من النص.');
                }
            }
            if (TemplateRenderer::hasMalformedBraces((string) $out[$k])) {
                throw new ValidationError('في النص قوس { أو } زائد. احذفه، وأضف الكلمات المتغيّرة من الأزرار التي تحت الحقل.');
            }
        }
    }

    /** @param array<string,mixed> $data */
    public static function title(string $kind, array $data): string
    {
        $t = trim((string) ($data[self::KINDS[$kind]['titleField']] ?? ''));
        $t = preg_replace('/\s+/u', ' ', $t);
        return mb_substr((string) $t, 0, 300, 'UTF-8');
    }

    /** Normalised main text for duplicate warnings (diacritics, tatweel and alef forms folded). */
    public static function fingerprint(string $kind, array $data): string
    {
        $main = (string) ($data[self::KINDS[$kind]['mainField']] ?? '');
        if ($kind === 'template') {
            $main = $data['occasion'] . '|' . $main;
        }
        return hash('sha256', self::fold($main));
    }

    /** Folds harakat, tatweel, alef/ya/ta-marbuta forms, punctuation and spacing for comparisons and search. */
    public static function fold(string $s): string
    {
        $s = TextNormalizer::normalize($s);
        $s = (string) preg_replace('/[\x{064B}-\x{065F}\x{0670}\x{0640}\x{06D6}-\x{06ED}]/u', '', $s);
        $s = strtr($s, ['أ' => 'ا', 'إ' => 'ا', 'آ' => 'ا', 'ٱ' => 'ا', 'ى' => 'ي', 'ة' => 'ه', 'ؤ' => 'و', 'ئ' => 'ي']);
        $s = (string) preg_replace('/[^\p{L}\p{N}{}]+/u', ' ', $s);
        return trim(mb_strtolower($s, 'UTF-8'));
    }

    /** @return array<int,array{role:string,type:string,id:string,soft?:bool}> */
    public static function links(string $kind, array $data): array
    {
        $links = [];
        foreach (self::fields($kind) as $key => $f) {
            if ($f['type'] === 'items') {
                // Soft links: indexed for "where is this used", never blocking publication.
                foreach ((array) ($data[$key] ?? []) as $v) {
                    $links[] = ['role' => (string) $f['ref'], 'type' => 'item', 'id' => (string) $v, 'soft' => true];
                }
                continue;
            }
            if (!in_array($f['type'], ['item', 'post', 'hadith'], true)) {
                continue;
            }
            $v = (string) ($data[$key] ?? '');
            if ($v === '') {
                continue;
            }
            if ($f['type'] === 'item') {
                $links[] = ['role' => (string) $f['ref'], 'type' => 'item', 'id' => $v];
            } elseif ($f['type'] === 'post') {
                $links[] = ['role' => 'post', 'type' => 'post', 'id' => $v];
            } elseif ($f['type'] === 'hadith') {
                $links[] = ['role' => 'hadith', 'type' => 'hadith', 'id' => $v];
            }
        }
        return $links;
    }
}
