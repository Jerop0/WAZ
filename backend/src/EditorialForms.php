<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * The structured fields of the editorial forms (sources, extra, slots, linked items) and the bracketed
 * placeholders, as ordinary labelled inputs. Conversion happens only here: storage and the API keep
 * their shape. The rule for every field: what the editor did not change is kept exactly as stored,
 * including its type, its key order and the keys the form does not show.
 */
final class EditorialForms
{
    private const SOURCE_TYPES = ['hadith' => 'حديث', 'quran' => 'قرآن', 'tafsir' => 'تفسير', 'scholarly' => 'كلام عالم', 'fatwa' => 'فتوى'];

    private const STAGES = [
        'wudu' => 'الوضوء', 'walking' => 'المشي إلى الصلاة', 'qibla' => 'استقبال القبلة', 'niyyah' => 'النية', 'takbir' => 'التكبير',
        'istiftah' => 'دعاء الاستفتاح', 'istiadha' => 'الاستعاذة', 'fatiha' => 'الفاتحة', 'ruku' => 'الركوع', 'itidal' => 'الاعتدال',
        'sujud' => 'السجود', 'jalsa' => 'الجلسة بين السجدتين', 'tashahhud' => 'التشهد', 'salawat' => 'الصلاة على النبي',
        'dua_before_salam' => 'الدعاء قبل السلام', 'taslim' => 'التسليم', 'after_prayer' => 'بعد الصلاة',
    ];

    /** key => [type, label]; a stored key missing here is kept but not shown. */
    private const EXTRA = [
        'name' => ['text', 'الاسم'], 'vocalized' => ['text', 'الاسم بالتشكيل'], 'meaning_short' => ['area', 'معنى الاسم'],
        'name_line' => ['area', 'الاسم ومعناه في سطر واحد'], 'verse' => ['area', 'الآية'],
        'variations' => ['list', 'صيغ الإشعار'],
        'worship_by_name' => ['area', 'كيف تعبد الله بهذا الاسم'], 'effect' => ['area', 'أثر الاسم'], 'in_prayer' => ['area', 'في الصلاة'],
        'in_dua' => ['area', 'في الدعاء'], 'in_work' => ['area', 'في العمل'], 'dua' => ['area', 'الدعاء'],
        'dua_type' => ['enum', 'نوع الدعاء', ['content_authored' => 'من صياغة المحرر', "ma'thur" => 'دعاء مأثور']],
        'dua_source' => ['text', 'مصدر الدعاء'],
        'quote' => ['area', 'القول المنقول'], 'quote_by' => ['text', 'صاحب القول'], 'quote_line' => ['area', 'القول مع اسم صاحبه، كما يظهر في الإشعار'],
        'name_id' => ['name', 'الاسم من أسماء الله'], 'occasion' => ['text', 'المناسبة'], 'authenticity' => ['area', 'درجة النص أو نوعه'],
        'contexts' => ['multi', 'المواقف المناسبة', EditorialSchema::CONTEXTS], 'related_prayer_stages' => ['multi', 'مواضع الصلاة', self::STAGES],
        'hisn_ref' => ['int', 'رقم الذكر في حصن المسلم'], 'display_order' => ['int', 'الترتيب في العرض'],
    ];

    /** Fields offered even while empty, by section. */
    private const EXTRA_OFFERED = [
        'allah_names' => ['name', 'vocalized', 'meaning_short', 'name_line', 'verse', 'variations', 'dua', 'dua_source'],
        'dhikr_benefits' => ['quote', 'quote_by', 'quote_line'],
    ];

    private const VARIATIONS = ['الصيغة العامة', 'صيغة الصلاة', 'صيغة الحياة اليومية'];

    private const SLOT_SOURCES = ['fixed' => 'نص ثابت أختاره', 'pool' => 'من مجموعة تتبدّل نصوصها', 'linked' => 'مرتبط بخانة أخرى'];
    private const SLOT_FIELDS = [
        'short' => 'النص المختصر', 'action' => 'التطبيق العملي', 'name_line' => 'الاسم ومعناه', 'name_prayer' => 'صيغة الاسم في الصلاة',
        'name_life' => 'صيغة الاسم في الحياة اليومية', 'verse' => 'الآية', 'quote_line' => 'القول مع اسم صاحبه',
    ];
    private const SLOT_VIA = ['self' => 'من النص نفسه', 'related_items' => 'من محتوى مرتبط به'];

    /** @var Editorial */
    private $ed;
    /** @var array<string,array<string,string>> */
    private $titles = [];

    public function __construct(Editorial $ed)
    {
        $this->ed = $ed;
    }

    private static function h($v): string
    {
        return htmlspecialchars((string) $v, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
    }

    /** What the browser sends back for a stored value: line breaks and outer spaces do not count as a change. */
    private static function norm($v): string
    {
        return trim(str_replace(["\r\n", "\r"], "\n", is_scalar($v) ? (string) $v : ''));
    }

    /**
     * The name of an item on screen. Imported combinations carry only an internal code as their label, so
     * those are described by when they are shown. @param array<string,mixed> $row
     */
    public function title(array $row): string
    {
        $title = (string) $row['title'];
        if (!self::isCode($title)) {
            return $title;
        }
        $data = $row['data'] ?? $this->ed->row((string) $row['item_id'])['data'] ?? [];
        $prayers = array_map(function ($p) { return EditorialSchema::PRAYERS[$p] ?? ''; }, (array) ($data['prayers'] ?? []));
        return (EditorialSchema::COMBO_OCCASIONS[$data['occasion'] ?? ''] ?? 'إشعار') . ($prayers && count($prayers) < 5 ? ' (' . implode('، ', $prayers) . ')' : '')
            . (($data['mode'] ?? '') === 'editorial' ? ' — نص ثابت: ' : ' — نص يتبدّل: ') . self::show('combo', $data, (string) ($data['title'] ?? ''));
    }

    public static function isCode(string $label): bool
    {
        return (bool) preg_match('/^[a-z0-9_]+$/', $label);
    }

    // ---- placeholders ---------------------------------------------------------------------------

    /** @return array<string,string> placeholder key => Arabic name */
    private static function names(string $kind, array $data): array
    {
        if ($kind !== 'combo') {
            return EditorialSchema::SLOT_LABELS;
        }
        $names = ['prayer' => EditorialSchema::SLOT_LABELS['prayer'], 'minutes_phrase' => EditorialSchema::SLOT_LABELS['minutes_phrase']] + EditorialSchema::COMBO_SLOT_LABELS;
        foreach (array_keys((array) ($data['slots'] ?? [])) as $i => $key) {
            if (!isset($names[$key])) {
                $names[(string) $key] = 'خانة ' . TemplateRenderer::digits($i + 1);
            }
        }
        return $names;
    }

    /** `{prayer}` => `[اسم الصلاة]` */
    public static function show(string $kind, array $data, string $text): string
    {
        $names = self::names($kind, $data);
        return (string) preg_replace_callback('/\{([A-Za-z_]{1,24})\}/', function (array $m) use ($names): string {
            $key = TemplateRenderer::ALIASES[$m[1]] ?? $m[1];
            return isset($names[$key]) ? '[' . $names[$key] . ']' : $m[0];
        }, $text);
    }

    /** `[اسم الصلاة]` => `{prayer}` */
    public static function hide(string $kind, array $data, string $text): string
    {
        $map = [];
        foreach (self::names($kind, $data) as $key => $name) {
            $map['[' . $name . ']'] = '{' . $key . '}';
        }
        return strtr($text, $map);
    }

    /** Buttons that insert a placeholder in the field above them. */
    public static function insertButtons(string $kind, array $data): string
    {
        $names = self::names($kind, $data);
        if ($kind === 'combo' && !empty($data['slots'])) {
            $names = array_intersect_key($names, ['prayer' => 1, 'minutes_phrase' => 1] + (array) $data['slots']);
        }
        $o = '<div class="inserts"><span class="hint">أضف كلمة تتغيّر وحدها:</span>';
        foreach ($names as $name) {
            $o .= '<button type="button" class="chip" data-insert="[' . self::h($name) . ']">[' . self::h($name) . ']</button>';
        }
        return $o . '</div>';
    }

    // ---- form => data ---------------------------------------------------------------------------

    /**
     * @param array<string,mixed> $post
     * @param array<string,mixed>|null $old stored working copy, null for a new item
     * @return array<string,mixed> input for EditorialSchema::validate
     */
    public function fromForm(string $kind, array $post, ?array $old): array
    {
        $in = $post;
        if ($kind === 'combo' && self::isCode((string) ($old['label'] ?? '')) && self::norm($post['label'] ?? '') === '') {
            $in['label'] = $old['label']; // the form leaves an internal code out instead of showing it
        }
        $shown = (array) ($post['_shown'] ?? []);
        foreach (EditorialSchema::fields($kind) as $key => $f) {
            $was = $old[$key] ?? null;
            if (!empty($f['slots']) && is_string($post[$key] ?? null)) {
                $unchanged = $was !== null && self::norm($post[$key]) === self::norm(self::show($kind, $old, (string) $was));
                $in[$key] = $unchanged ? $was : self::hide($kind, $old ?? [], $post[$key]);
            } elseif ($f['type'] === 'items' || $f['type'] === 'json') {
                if (!in_array($key, $shown, true)) {
                    // The form did not carry this field: never read that as "emptied".
                    if (!isset($post[$key]) && $was !== null) {
                        $in[$key] = $was;
                    }
                    continue;
                }
                $value = is_array($post[$key] ?? null) ? $post[$key] : [];
                $was = is_array($was) ? $was : [];
                if ($f['type'] === 'items') {
                    $in[$key] = self::picked($was, $value);
                } elseif ($key === 'sources') {
                    $in[$key] = self::sources($was, $value);
                } elseif ($key === 'slots') {
                    $in[$key] = self::slots($was, $value);
                } else {
                    $in[$key] = self::extra($was, $value);
                }
            }
        }
        return $in;
    }

    /** Kept choices stay in their stored order (a rotation depends on it); new ones go last. */
    private static function picked(array $was, array $now): array
    {
        $now = array_values(array_filter($now, 'is_string'));
        return array_values(array_unique(array_merge(array_values(array_intersect($was, $now)), $now)));
    }

    /** @param mixed $value */
    private static function put(array $row, string $key, $value): array
    {
        $old = $row[$key] ?? null;
        $value = self::norm($value);
        if (is_array($old) || $value === self::norm($old)) {
            return $row;
        }
        if (is_int($old)) {
            $value = strtr($value, ['٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4', '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9']);
            if ($value === '') {
                unset($row[$key]);
                return $row;
            }
            if (!ctype_digit($value) || strlen($value) > 9) {
                throw new ValidationError('اكتب رقمًا صحيحًا في خانة الرقم.');
            }
            $value = (int) $value;
        }
        $row[$key] = $value;
        return $row;
    }

    private static function sources(array $was, array $rows): array
    {
        $out = [];
        foreach ($was as $i => $source) {
            $row = $rows[$i] ?? null;
            if (!is_array($row) || !is_array($source)) {
                $out[] = $source;
            } elseif (empty($row['remove'])) {
                $out[] = self::source($source, $row);
            }
        }
        $new = is_array($rows['new'] ?? null) ? $rows['new'] : [];
        if (self::norm($new['citation'] ?? '') . self::norm($new['text'] ?? '') . self::norm($new['grade'] ?? '') . self::norm($new['url'] ?? '') !== '') {
            if (self::norm($new['citation'] ?? '') === '') {
                throw new ValidationError('اكتب الكتاب والرقم للمصدر الجديد.');
            }
            $out[] = self::source([], $new);
        }
        return $out;
    }

    private static function source(array $old, array $row): array
    {
        $new = $old;
        if (isset($row['type']) && isset(self::SOURCE_TYPES[$row['type']])) {
            $new = self::put($new, 'type', $row['type']);
        }
        foreach (['citation', 'text', 'grade'] as $key) {
            $new = self::put($new, $key, $row[$key] ?? $old[$key] ?? '');
        }
        $url = self::norm($row['url'] ?? $old['url'] ?? '');
        if ($url !== self::norm($old['url'] ?? '')) {
            $new['url'] = Validation::optionalUrl($url, 'رابط المصدر');
        }
        // The stored number parts describe the old reference. Once its numbers change they would contradict it.
        $digits = function ($s): string { return (string) preg_replace('/\D+/u', ' ', strtr(self::norm($s), ['٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4', '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9'])); };
        if (($new['type'] ?? '') === 'hadith' && ($new['citation'] ?? '') !== ($old['citation'] ?? '')) {
            if (preg_match('/^(.+?)\s*\(([0-9]+)\)$/u', (string) $new['citation'], $m)) {
                $new['collection'] = $m[1];
                $new['number'] = (int) $m[2];
            }
        }
        if ($old && $digits($new['citation'] ?? '') !== $digits($old['citation'] ?? '')) {
            unset($new['ref'], $new['page']);
            if (isset($new['number_confirmed'])) {
                $new['number_confirmed'] = false;
            }
        }
        return $new;
    }

    private static function extra(array $was, array $form): array
    {
        $out = $was;
        foreach ($form as $key => $value) {
            $spec = self::EXTRA[$key] ?? null;
            if ($spec === null) {
                continue;
            }
            $old = $was[$key] ?? null;
            if ($spec[0] === 'list' || $spec[0] === 'multi') {
                if (!is_array($value) || ($old !== null && !is_array($old))) {
                    continue;
                }
                $old = $old ?? [];
                if ($spec[0] === 'multi') {
                    $value = array_values(array_filter($value, 'is_string'));
                    $value = array_filter($value, function ($v) use ($spec, $old) { return isset($spec[2][$v]) || in_array($v, $old, true); });
                    $new = self::picked($old, $value);
                } else {
                    $new = [];
                    foreach (array_values($value) as $i => $v) {
                        $new[] = isset($old[$i]) && self::norm($old[$i]) === self::norm($v) ? $old[$i] : self::norm($v);
                    }
                    // Positions carry meaning, so only the empty tail is dropped.
                    while ($new && end($new) === '' && ($old[count($new) - 1] ?? null) !== '') {
                        array_pop($new);
                    }
                }
                if ($new !== $old) {
                    $out[$key] = $new;
                }
                continue;
            }
            if (!is_scalar($value) || ($spec[0] === 'enum' && $value !== '' && $value !== $old && !isset($spec[2][$value]))) {
                continue;
            }
            $out = self::put($out, $key, $value);
        }
        return $out;
    }

    private static function slots(array $was, array $rows): array
    {
        $out = [];
        foreach ($was as $key => $spec) {
            $row = $rows[$key] ?? null;
            if (!is_array($row) || !is_array($spec)) {
                $out[$key] = $spec;
            } elseif (empty($row['remove'])) {
                $out[$key] = self::slot($spec, $row);
            }
        }
        $new = is_array($rows['+'] ?? null) ? $rows['+'] : [];
        $name = (string) ($new['name'] ?? '');
        if ($name !== '') {
            if (isset($out[$name])) {
                throw new ValidationError('الخانة «' . (EditorialSchema::COMBO_SLOT_LABELS[$name] ?? '') . '» موجودة من قبل. عدّلها بدل إضافتها مرة أخرى.');
            }
            $out[$name] = self::slot([], $new);
        }
        return $out;
    }

    private static function slot(array $old, array $row): array
    {
        $source = (string) ($row['source'] ?? '');
        $target = (string) ($row[$source] ?? '');
        if (!isset(self::SLOT_SOURCES[$source]) || $target === '') {
            throw new ValidationError('اختر لكل خانة من أين يأتي نصها.');
        }
        $new = [$source => $target] + ($source === 'linked' ? ['via' => (string) ($row['via'] ?? 'self')] : []) + ['field' => (string) ($row['field'] ?? '')];
        $same = true;
        foreach (['fixed', 'pool', 'linked', 'via', 'field'] as $key) {
            $same = $same && ($new[$key] ?? null) === ($old[$key] ?? null);
        }
        return $same ? $old : $new + array_diff_key($old, array_flip(['fixed', 'pool', 'linked', 'via', 'field']));
    }

    // ---- data => form ---------------------------------------------------------------------------

    /** @param mixed $value */
    public function field(string $kind, string $key, array $f, $value, array $data): string
    {
        $value = is_array($value) ? $value : [];
        $legend = '<fieldset class="choice"><legend>' . self::h($f['label']) . (!empty($f['required']) ? ' <span class="req">*</span>' : '')
            . '</legend><input type="hidden" name="_shown[]" value="' . self::h($key) . '">';
        if ($f['type'] === 'items') {
            return $legend . $this->picker($key, (string) $f['ref'], $value) . '</fieldset>';
        }
        if ($key === 'sources') {
            return $legend . $this->sourceRows($value) . '</fieldset>';
        }
        if ($key === 'slots') {
            return $legend . $this->slotRows($value) . '</fieldset>';
        }
        return $legend . $this->extraRows($value, (string) ($data['category'] ?? '')) . '</fieldset>';
    }

    /** @return array<string,string> */
    private function titles(string $kind): array
    {
        if (!isset($this->titles[$kind])) {
            $this->titles[$kind] = [];
            foreach ($this->ed->options($kind) as $o) {
                $this->titles[$kind][$o['item_id']] = $o['title'];
            }
        }
        return $this->titles[$kind];
    }

    /** A stored target that is archived or gone still needs a name in its list. */
    private function titleOf(string $kind, string $id): string
    {
        $row = isset($this->titles($kind)[$id]) ? null : $this->ed->row($id);
        return $this->titles($kind)[$id] ?? ($row !== null ? $row['title'] . ' (مؤرشف)' : 'عنصر لم يعد موجودًا');
    }

    private function picker(string $key, string $ref, array $value): string
    {
        $chosen = [];
        foreach ($value as $id) {
            $chosen[(string) $id] = $this->titleOf($ref, (string) $id);
        }
        $rows = [];
        foreach ($chosen + $this->titles($ref) as $id => $title) {
            $rows[] = ['value' => (string) $id, 'label' => $title, 'on' => isset($chosen[$id])];
        }
        return self::checklist($key . '[]', $rows, 'المحدّد الآن: ' . TemplateRenderer::digits(count($chosen)));
    }

    /** @param array<int,array{value:string,label:string,on:bool}> $rows a searchable list of titles with checkboxes */
    public static function checklist(string $name, array $rows, string $note = ''): string
    {
        $o = '<div class="picker"><input type="search" data-filter placeholder="ابحث في العناوين" aria-label="ابحث في العناوين">'
            . ($note !== '' ? '<span class="hint">' . self::h($note) . '</span>' : '') . '<div class="picklist">';
        foreach ($rows as $r) {
            $o .= '<label class="check" data-row><input type="checkbox" name="' . self::h($name) . '" value="' . self::h($r['value']) . '"' . ($r['on'] ? ' checked' : '') . '> ' . self::h($r['label']) . '</label>';
        }
        return $o . '</div></div>';
    }

    /** @param array<string,string> $options */
    private static function select(string $name, array $options, string $selected, string $attrs = ''): string
    {
        $o = '<select name="' . self::h($name) . '"' . $attrs . '>';
        foreach ($options as $k => $l) {
            $o .= '<option value="' . self::h($k) . '"' . ((string) $k === $selected ? ' selected' : '') . '>' . self::h($l) . '</option>';
        }
        return $o . '</select>';
    }

    private static function input(string $name, string $label, string $value, bool $area = false, string $attrs = ''): string
    {
        return '<label>' . self::h($label) . ($area
            ? '<textarea name="' . self::h($name) . '" rows="2">' . "\n" . self::h($value) . '</textarea>'
            : '<input name="' . self::h($name) . '" value="' . self::h($value) . '"' . $attrs . '>') . '</label>';
    }

    private function sourceRows(array $sources): string
    {
        $o = '';
        $row = function (string $i, array $s): string {
            $type = (string) ($s['type'] ?? '');
            $types = self::SOURCE_TYPES + ($type !== '' && !isset(self::SOURCE_TYPES[$type]) ? [$type => 'نوع آخر'] : []);
            $n = 'sources[' . $i . ']';
            return '<label>النوع' . self::select($n . '[type]', $types, $type) . '</label>'
                . self::input($n . '[citation]', 'الكتاب والرقم', (string) ($s['citation'] ?? ''))
                . self::input($n . '[text]', 'النص كما في المصدر', (string) ($s['text'] ?? ''), true)
                . self::input($n . '[grade]', 'الدرجة (من المصدر فقط)', (string) ($s['grade'] ?? ''))
                . self::input($n . '[url]', 'الرابط', (string) ($s['url'] ?? ''), false, ' type="url" dir="ltr"');
        };
        foreach ($sources as $i => $s) {
            if (!is_array($s)) {
                continue;
            }
            $o .= '<details class="rowcard"><summary>' . self::h((self::SOURCE_TYPES[$s['type'] ?? ''] ?? 'مصدر') . ': ' . ($s['citation'] ?? '')) . '</summary>' . $row((string) $i, $s)
                . '<label class="check"><input type="checkbox" name="sources[' . (int) $i . '][remove]" value="1"> احذف هذا المصدر عند الحفظ</label></details>';
        }
        return $o . '<details class="rowcard add"><summary>إضافة مصدر</summary>' . $row('new', []) . '</details>';
    }

    private function extraRows(array $extra, string $category): string
    {
        $offered = $category === '' ? array_merge(...array_values(self::EXTRA_OFFERED)) : (self::EXTRA_OFFERED[$category] ?? []);
        $o = '';
        foreach (self::EXTRA as $key => $spec) {
            $has = array_key_exists($key, $extra);
            if (!$has && !in_array($key, $offered, true)) {
                continue;
            }
            $v = $extra[$key] ?? null;
            $list = $spec[0] === 'list' || $spec[0] === 'multi';
            if ($has && ($list ? !is_array($v) : ($v !== null && !is_scalar($v)))) {
                continue;
            }
            $n = 'extra[' . $key . ']';
            switch ($spec[0]) {
                case 'list':
                    $o .= '<div class="field"><span class="flabel">' . $spec[1] . '</span>';
                    for ($i = 0, $count = max(count((array) $v), count(self::VARIATIONS)); $i < $count; $i++) {
                        $o .= self::input($n . '[' . $i . ']', self::VARIATIONS[$i] ?? 'صيغة ' . TemplateRenderer::digits($i + 1), (string) ($v[$i] ?? ''), true);
                    }
                    $o .= '</div>';
                    break;
                case 'multi':
                    $options = $spec[2];
                    foreach ((array) $v as $code) {
                        $options += [(string) $code => 'اختيار محفوظ'];
                    }
                    $o .= '<div class="field"><span class="flabel">' . $spec[1] . '</span><input type="hidden" name="' . $n . '[]" value=""><div class="chips">';
                    foreach ($options as $k => $l) {
                        $o .= '<label class="check chip"><input type="checkbox" name="' . $n . '[]" value="' . self::h($k) . '"' . (in_array($k, (array) $v, true) ? ' checked' : '') . '>' . self::h($l) . '</label>';
                    }
                    $o .= '</div></div>';
                    break;
                case 'enum':
                    $options = $spec[2] + ($v !== null && !isset($spec[2][$v]) ? [(string) $v => 'اختيار محفوظ'] : []);
                    $o .= '<label>' . $spec[1] . self::select($n, ['' => '— بدون —'] + $options, (string) $v) . '</label>';
                    break;
                case 'name':
                    $names = array_filter($this->titles('worship'), function ($id) { return strpos((string) $id, 'name_') === 0; }, ARRAY_FILTER_USE_KEY);
                    $o .= '<label>' . $spec[1] . self::select($n, ['' => '— بدون —'] + ((string) $v !== '' ? [(string) $v => $this->titleOf('worship', (string) $v)] : []) + $names, (string) $v) . '</label>';
                    break;
                default:
                    $o .= self::input($n, $spec[1], (string) $v, $spec[0] === 'area', $spec[0] === 'int' ? ' inputmode="numeric"' : '');
            }
        }
        return $o !== '' ? $o : '<p class="sub">لا توجد حقول إضافية لهذا القسم.</p>';
    }

    private function slotRows(array $slots): string
    {
        $names = self::names('combo', ['slots' => $slots]);
        $labels = [];
        foreach (array_keys($slots) as $key) {
            $labels[$key] = $names[$key];
        }
        $row = function (string $i, array $spec, array $others): string {
            $n = 'slots[' . $i . ']';
            $source = (string) (array_values(array_intersect(['fixed', 'pool', 'linked'], array_keys($spec)))[0] ?? 'fixed');
            $o = '<label>من أين يأتي النص؟' . self::select($n . '[source]', self::SLOT_SOURCES, $source, ' data-switch') . '</label>';
            foreach (['fixed' => ['worship', 'النص'], 'pool' => ['pool', 'المجموعة']] as $key => $target) {
                $id = (string) ($spec[$key] ?? '');
                $o .= '<label data-when="' . $key . '">' . $target[1] . self::select($n . '[' . $key . ']',
                    ['' => '— اختر —'] + ($id !== '' ? [$id => $this->titleOf($target[0], $id)] : []) + $this->titles($target[0]), $id) . '</label>';
            }
            return $o . '<label data-when="linked">الخانة' . self::select($n . '[linked]', ['' => '— اختر —'] + $others, (string) ($spec['linked'] ?? '')) . '</label>'
                . '<label data-when="linked">يؤخذ' . self::select($n . '[via]', self::SLOT_VIA, (string) ($spec['via'] ?? 'self')) . '</label>'
                . '<label>ما الذي يظهر منه؟' . self::select($n . '[field]', self::SLOT_FIELDS, (string) ($spec['field'] ?? 'short')) . '</label>';
        };
        $o = '';
        foreach ($slots as $key => $spec) {
            if (!is_array($spec)) {
                continue;
            }
            $o .= '<details class="rowcard"><summary>' . self::h($labels[$key]) . '</summary>' . $row((string) $key, $spec, array_diff_key($labels, [$key => 1]))
                . '<label class="check"><input type="checkbox" name="slots[' . self::h($key) . '][remove]" value="1"> احذف هذه الخانة عند الحفظ</label></details>';
        }
        return $o . '<details class="rowcard add"' . ($slots ? '' : ' open') . '><summary>إضافة خانة</summary><label>اسم الخانة'
            . self::select('slots[+][name]', ['' => '— اختر —'] + array_diff_key(EditorialSchema::COMBO_SLOT_LABELS, $slots), '') . '</label>' . $row('+', [], $labels) . '</details>';
    }

    /** One line of a history comparison: never codes or raw structures. @param mixed $value */
    public function describe(string $kind, string $key, array $f, $value, array $data): string
    {
        switch ($f['type']) {
            case 'json':
                return 'تغيّر محتواها';
            case 'items':
                return TemplateRenderer::digits(count((array) $value)) . ' عنصر';
            case 'multi':
                return implode('، ', array_map(function ($v) use ($f) { return $f['options'][$v] ?? ''; }, (array) $value));
            case 'enum':
                return (string) ($f['options'][$value] ?? '');
            case 'item':
                return (string) $value === '' ? 'بدون' : $this->titleOf((string) $f['ref'], (string) $value);
            case 'post':
            case 'hadith':
                return (string) $value === '' ? 'بدون' : 'تغيّر الاختيار';
        }
        return empty($f['slots']) ? (string) $value : self::show($kind, $data, (string) $value);
    }
}
