<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * One list of every text that people can read, wherever it is stored: the lines of the notifications, the long posts, the
 * hadiths, and the texts that are only inside the app. It stores nothing itself.
 *
 * What stands here is the text as it was last corrected; `pending` says that people still have an earlier one. Approved and
 * shown are two different things: `state` is the approval (see Approvals), `shown` whether people see the text.
 */
final class TextBook
{
    public const GROUPS = [
        'niyyah' => ['النوايا', 'السطر الأول في الإشعار'],
        'names' => ['أسماء الله', 'السطر الثاني في الإشعار'],
        'benefits' => ['الفوائد والأذكار', 'السطر الثالث في الإشعار'],
        'posts' => ['المنشورات', 'الكلام الطويل'],
        'quotes' => ['أقوال العلماء', 'من الكتب'],
        'hadith' => ['الأحاديث', 'البخاري ومسلم'],
        'app' => ['الأذكار والصيام', 'داخل التطبيق'],
        // Texts that fit none of the seven. They have no card of their own and appear under «كل شيء».
        'other' => ['نصوص أخرى', 'لا تدخل في الأقسام السابقة'],
    ];
    public const STATES = ['new' => 'لم توافق بعد', 'approved' => 'وافقت عليه', 'mistake' => 'فيه خطأ'];
    public const SHOWN = ['yes' => 'يظهر للناس', 'no' => 'لا يظهر'];
    public const SOURCES = ['quran' => 'قرآن', 'hadith' => 'حديث', 'scholar' => 'كلام عالم', 'ours' => 'من كلامنا'];
    private const LINE_GROUPS = ['niyyah' => 'niyyah', 'name' => 'names', 'faidah' => 'benefits', 'dhikr' => 'benefits', 'moment' => 'benefits', 'qawl' => 'quotes', '' => 'posts'];
    private const SOURCE_KINDS = ['quran' => 'quran', 'hadith' => 'hadith', 'scholarly' => 'scholar', 'tafsir' => 'scholar', 'fatwa' => 'scholar'];

    /** @var PDO */
    private $pdo;
    /** @var LineBook */
    private $lines;
    /** @var Editorial */
    private $ed;
    /** @var ContentService */
    private $content;
    /** @var array<int,array<string,mixed>>|null */
    private $texts;
    /** @var array<string,string> "type:id" => folded text */
    private $folded = [];

    public function __construct(PDO $pdo, LineBook $lines, Editorial $ed, ContentService $content)
    {
        $this->pdo = $pdo;
        $this->lines = $lines;
        $this->ed = $ed;
        $this->content = $content;
    }

    /** After a change by this same request. */
    public function forget(): void
    {
        $this->texts = null;
        $this->folded = [];
        $this->lines->refresh();
    }

    // ---- the list -------------------------------------------------------------------------------

    /** @param array<string,mixed> $filter q, group, state, shown, moment, prayer, source @return array<int,array<string,mixed>> */
    public function all(array $filter = []): array
    {
        $f = self::clean($filter);
        return $f ? array_values(array_filter($this->every(), function ($t) use ($f) { return $this->matches($t, $f); })) : $this->every();
    }

    /** @return array<string,mixed>|null */
    public function get(string $type, string $id): ?array
    {
        foreach ($this->every() as $t) {
            if ($t['type'] === $type && $t['id'] === $id) {
                return $t;
            }
        }
        return null;
    }

    /**
     * For each question, how many texts each of its answers gives together with the other choices. '' is «everything».
     *
     * @param array<string,mixed> $filter
     * @return array{total:int,group:array<string,array{label:string,hint:string,count:int}>,state:array<string,array{label:string,count:int}>,shown:array<string,array{label:string,count:int}>,moment:array<string,array{label:string,count:int}>,prayer:array<string,array{label:string,count:int}>,source:array<string,array{label:string,count:int}>}
     */
    public function counts(array $filter = []): array
    {
        $f = self::clean($filter);
        $out = ['total' => count($this->all($f))];
        $questions = [
            'group' => array_map(function ($g) { return $g[0]; }, self::GROUPS), 'state' => self::STATES, 'shown' => self::SHOWN,
            'moment' => LineBook::MOMENTS, 'prayer' => EditorialSchema::PRAYERS, 'source' => self::SOURCES,
        ];
        foreach ($questions as $name => $answers) {
            $rest = array_diff_key($f, [$name => 1]);
            $list = $this->all($rest);
            $out[$name] = ['' => ['label' => 'كل شيء', 'count' => count($list)]];
            foreach ($answers as $key => $label) {
                $n = 0;
                foreach ($list as $t) {
                    $n += self::answers($t, $name, (string) $key) ? 1 : 0;
                }
                $out[$name][$key] = ['label' => $label, 'count' => $n] + ($name === 'group' ? ['hint' => self::GROUPS[$key][1]] : []);
            }
            if ($name === 'group') {
                $out['group']['']['hint'] = '';
            }
        }
        return $out;
    }

    /** Only choices that exist. @param array<string,mixed> $in @return array<string,string> */
    public static function clean(array $in): array
    {
        $allowed = ['group' => self::GROUPS, 'state' => self::STATES, 'shown' => self::SHOWN, 'moment' => LineBook::MOMENTS, 'prayer' => EditorialSchema::PRAYERS, 'source' => self::SOURCES];
        $out = [];
        foreach ($allowed as $k => $values) {
            if (is_string($in[$k] ?? null) && isset($values[$in[$k]])) {
                $out[$k] = $in[$k];
            }
        }
        $q = is_string($in['q'] ?? null) ? self::fold($in['q']) : '';
        if (mb_strlen(str_replace(' ', '', $q), 'UTF-8') >= 2 || preg_match('/^\d+$/', $q)) {
            $out['q'] = $q;
        }
        return $out;
    }

    /** @param array<string,string> $f a cleaned filter */
    private function matches(array $t, array $f): bool
    {
        foreach ($f as $name => $value) {
            if ($name === 'q' ? !$this->contains($t, $value) : !self::answers($t, $name, $value)) {
                return false;
            }
        }
        return true;
    }

    private static function answers(array $t, string $question, string $value): bool
    {
        switch ($question) {
            case 'shown':
                return $t['shown'] === ($value === 'yes');
            case 'moment':
                return in_array($value, $t['moments'], true);
            case 'prayer':
                return array_intersect(['before', 'at', 'after'], $t['moments']) && (!$t['prayers'] || in_array($value, $t['prayers'], true));
            case 'source':
                return in_array($value, $t['kinds'], true);
        }
        return $t[$question] === $value;
    }

    /** No marks, no hamza, one form of ا ة ى, no «ال», Latin digits. */
    public static function fold(string $s): string
    {
        $s = EditorialSchema::fold(strtr($s, array_combine(['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'], ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9'])));
        $s = str_replace('ء', '', $s);
        return trim((string) preg_replace('/(?<!\p{L})(و|ف|ب|ك)?ال(?=\p{L}{2})/u', '$1', $s));
    }

    private function contains(array $t, string $q): bool
    {
        $key = $t['type'] . ':' . $t['id'];
        if (!isset($this->folded[$key])) {
            $s = [$t['title'], $t['groupLabel']];
            foreach ($t['parts'] as $p) {
                array_push($s, $p['text'], $p['reference']);
            }
            foreach ($t['sources'] as $x) {
                array_push($s, $x['text'], $x['reference'], $x['book'], $x['number'], $x['narrator'] ?? '');
            }
            $this->folded[$key] = ' ' . self::fold(implode(' ', $s)) . ' ';
        }
        $hay = $this->folded[$key];
        if (preg_match('/^\d+$/', $q)) {
            return (bool) preg_match('/(?<!\d)' . $q . '(?!\d)/', $hay);
        }
        foreach (explode(' ', $q) as $word) {
            if (strpos($hay, $word) === false) {
                return false;
            }
        }
        return true;
    }

    // ---- reading each place ---------------------------------------------------------------------

    /** @return array<int,array<string,mixed>> */
    private function every(): array
    {
        if ($this->texts !== null) {
            return $this->texts;
        }
        $rows = array_merge($this->fromLines(), $this->fromPosts(), $this->fromHadith(), $this->fromApp(), $this->fromOldPages());
        $last = [];
        foreach ($this->pdo->query('SELECT a.* FROM text_approvals a JOIN (SELECT MAX(id) id FROM text_approvals GROUP BY text_type, text_id) m ON m.id = a.id')->fetchAll() as $a) {
            $last[$a['text_type'] . ':' . $a['text_id']] = $a;
        }
        $order = array_flip(array_keys(self::GROUPS));
        foreach ($rows as $i => $t) {
            $rows[$i] = self::withState($t, $last[$t['type'] . ':' . $t['id']] ?? null) + ['_i' => [$order[$t['group']], $i]];
        }
        usort($rows, function ($a, $b) { return $a['_i'] <=> $b['_i']; });
        foreach ($rows as $i => $t) {
            unset($rows[$i]['_i']);
        }
        return $this->texts = $rows;
    }

    /** @param array<string,mixed>|null $a the newest decision about the text */
    private static function withState(array $t, ?array $a): array
    {
        $same = $a !== null && $a['fingerprint'] === $t['fingerprint'];
        $decided = $a !== null && in_array($a['state'], ['approved', 'mistake'], true);
        $approved = $same && $a['state'] === 'approved';
        // Approved, but people cannot have it yet: the text holds an ayah, a hadith or a scholar's words and waits for the scholar.
        $waiting = $approved && (int) $a['waits'] === 1;
        return array_merge($t, [
            'state' => $approved && !$waiting ? 'approved' : ($same && $a['state'] === 'mistake' ? 'mistake' : 'new'),
            'changed' => $decided && !$same, 'waiting' => $waiting,
            'by' => $decided ? (string) $a['account_name'] : '', 'at' => $decided ? (string) $a['created_at'] : '',
            'wrong' => $same && $a['state'] === 'mistake' ? (string) $a['wrong'] : '', 'note' => $same && $a['state'] === 'mistake' ? (string) $a['note'] : '',
        ]);
    }

    private static function text(string $type, string $id, string $group, string $title, array $parts, array $sources, array $more): array
    {
        $kinds = [];
        foreach ($sources as $s) {
            $kinds[$s['kind']] = true;
        }
        foreach ($parts as $p) {
            $kinds += ['ayah' => ['quran' => true], 'hadith' => ['hadith' => true], 'quote' => ['scholar' => true]][$p['kind']] ?? [];
        }
        $sources = array_map(function ($s) { return $s + ['narrator' => '', 'ref' => '']; }, $sources);
        return $more + [
            'type' => $type, 'id' => $id, 'group' => $group, 'groupLabel' => self::GROUPS[$group][0], 'title' => $title,
            'parts' => array_values(array_filter($parts, function ($p) { return trim($p['text']) !== ''; })), 'sources' => $sources,
            'moments' => [], 'prayers' => [], 'whenLabel' => '', 'kinds' => array_keys($kinds ? array_intersect_key(self::SOURCES, $kinds) : ['ours' => 1]),
            'shown' => false, 'editable' => true, 'nextVersionOnly' => false, 'pending' => false, 'isNew' => false,
        ];
    }

    private static function part(string $place, string $label, string $kind, string $text, string $reference = '', string $link = ''): array
    {
        return ['place' => $place, 'label' => $label, 'kind' => $kind, 'text' => $text, 'reference' => $reference, 'link' => $link];
    }

    private function fromLines(): array
    {
        $raw = [];
        foreach ($this->pdo->query("SELECT item_id, data FROM editorial_items WHERE kind = 'worship' AND status <> 'ARCHIVED'")->fetchAll() as $r) {
            $raw[$r['item_id']] = (array) (json_decode((string) $r['data'], true)['sources'] ?? []);
        }
        $out = [];
        foreach ($this->lines->all() as $id => $l) {
            $item = $l['work'];
            $line = $item['extra']['line'];
            $type = (string) $line['type'];
            $sources = self::itemSources($raw[$id] ?? $item['sources']);
            $parts = [];
            if ($type === 'name') {
                $n = $line['name'] ?? [];
                $parts[] = self::part('name', 'الاسم', 'plain', $item['title']);
                $parts[] = self::part('notice', 'السطر المختصر', 'line', (string) ($line['short'] ?? ''));
                $parts[] = self::part('notice', 'الاسم ومعناه', 'line', (string) $line['text']);
                $parts[] = self::part('notice', 'الآية', 'ayah', (string) ($n['ayah'] ?? ''));
                foreach (['prayer' => 'سطر الصلاة', 'life' => 'سطر الحياة اليومية'] as $k => $label) {
                    $parts[] = self::part('notice', $label, 'line', (string) ($n[$k] ?? ''));
                    $parts[] = self::part('notice', $label . '، مختصرًا', 'line', (string) ($n[$k . 'Short'] ?? ''));
                }
            } else {
                $parts[] = self::part('notice', 'السطر المختصر', 'line', (string) ($line['short'] ?? ''));
                $parts[] = self::part('notice', 'السطر الكامل', $type === 'qawl' ? 'quote' : 'line', (string) $line['text'],
                    $type === 'qawl' ? implode('، ', array_filter([$line['quote']['by'] ?? '', $line['quote']['book'] ?? '', ($line['quote']['page'] ?? '') !== '' ? 'صفحة ' . $line['quote']['page'] : ''])) : '');
            }
            $seen = array_column($parts, 'text');
            if (!in_array($item['notificationShort'], $seen, true)) {
                $parts[] = self::part('notice', 'السطر في النسخ القديمة من التطبيق', 'line', $item['notificationShort']);
            }
            $count = $item['count'] > 1 ? 'العدد: ' . TemplateRenderer::digits($item['count']) : '';
            $parts[] = self::part('post', 'الذكر', 'plain', $item['arabicText'], trim($count . ($item['countNote'] !== '' ? ' · ' . $item['countNote'] : ''), ' ·'));
            $parts[] = self::part('post', 'المنشور كاملًا', 'post', $item['fullPost']);
            $parts[] = self::part('post', 'تطبيق عملي', 'plain', $item['practicalAction']);
            $out[] = self::text('line', (string) $id, self::LINE_GROUPS[$type] ?? 'other', $item['title'], array_merge($parts, self::evidence($sources)), $sources, [
                'moments' => array_values((array) $line['moments']), 'prayers' => array_values((array) $line['prayers']),
                'whenLabel' => $type === '' ? 'في المنشورات ومكتبة العبادة' : LineBook::whenText($line),
                'shown' => $type === '' ? $l['live'] !== null : $l['on'], 'editable' => $l['version'] > 0, 'no' => $l['no'], 'lineType' => $type,
                'pending' => $l['live'] !== null ? $l['dirty'] : true, 'isNew' => $l['live'] === null, 'version' => $l['version'],
                'fingerprint' => self::lineFingerprint($item),
            ]);
        }
        return $out;
    }

    /** Everything people read of a line or of its post. Its times, prayers and links are not in it. @param array<string,mixed> $item a public item */
    public static function lineFingerprint(array $item): string
    {
        $l = $item['extra']['line'];
        $n = $l['name'] ?? [];
        $q = $l['quote'] ?? [];
        return self::print(['line', $item['title'], $item['notificationShort'], $l['text'] ?? '', $l['short'] ?? '',
            $n['ayah'] ?? '', $n['prayer'] ?? '', $n['prayerShort'] ?? '', $n['life'] ?? '', $n['lifeShort'] ?? '',
            $q['by'] ?? '', $q['book'] ?? '', $q['page'] ?? '', $item['fullPost'], $item['practicalAction'], $item['arabicText'], $item['count'], $item['countNote'],
            array_map(function ($s) { return [$s['citation'] ?? '', $s['grade'] ?? '']; }, $item['sources'])]);
    }

    private static function print(array $all): string
    {
        return hash('sha256', Editorial::json($all));
    }

    /** @param array<int,array<string,mixed>> $list sources as the editorial items store them */
    private static function itemSources(array $list): array
    {
        $out = [];
        foreach ($list as $s) {
            $citation = (string) ($s['citation'] ?? '');
            $kind = self::SOURCE_KINDS[$s['type'] ?? ''] ?? (strpos($citation, 'سورة') === 0 ? 'quran' : (LineBook::hadithSource([$s]) !== null ? 'hadith' : 'scholar'));
            $second = is_array($s['second_source'] ?? null) ? (string) ($s['second_source']['url'] ?? '') : (string) ($s['second_source'] ?? '');
            $out[] = [
                'kind' => $kind, 'text' => (string) ($s['text'] ?? ''), 'reference' => $citation, 'grade' => (string) ($s['grade'] ?? ''), 'link' => self::web((string) ($s['url'] ?? '')) ?: self::web($second),
                'book' => (string) ($s['collection'] ?? $s['book'] ?? $s['title'] ?? ''), 'page' => (string) ($s['page'] ?? ''), 'number' => (string) ($s['number'] ?? ''),
                'narrator' => (string) ($s['narrator'] ?? $s['said_by'] ?? $s['mufti'] ?? ''), 'ref' => $kind === 'quran' ? (string) ($s['ref'] ?? '') : '',
            ];
        }
        return $out;
    }

    private static function web(string $url): string
    {
        return preg_match('#^https://[^\s"<>]+$#', $url) ? $url : '';
    }

    private static function evidence(array $sources): array
    {
        $out = [];
        foreach ($sources as $s) {
            $out[] = self::part('evidence', self::SOURCES[$s['kind']], ['quran' => 'ayah', 'hadith' => 'hadith', 'scholar' => 'quote'][$s['kind']] ?? 'plain',
                $s['text'] !== '' ? $s['text'] : $s['reference'], $s['text'] !== '' ? $s['reference'] . ($s['grade'] !== '' ? ' · ' . $s['grade'] : '') : $s['grade'], $s['link']);
        }
        return $out;
    }

    /** The post as it was last saved: an edit that is not public yet stands in draft_payload. */
    public static function postWork(array $row): array
    {
        $draft = json_decode((string) ($row['draft_payload'] ?? ''), true);
        return is_array($draft) ? $draft + $row : $row;
    }

    /** The words that people had last of each post, also of one that is hidden now. @return array<string,array<string,mixed>> post id => its fields */
    public static function livePosts(PDO $pdo, ?string $id = null): array
    {
        $st = $pdo->prepare("SELECT c.entity_id, c.payload FROM content_changes c JOIN (SELECT entity_id, MAX(revision) r FROM content_changes WHERE entity_type = 'post' AND operation = 'upsert'"
            . ($id === null ? '' : ' AND entity_id = ?') . " GROUP BY entity_id) m ON m.entity_id = c.entity_id AND m.r = c.revision WHERE c.entity_type = 'post' AND c.operation = 'upsert'");
        $st->execute($id === null ? [] : [$id]);
        $out = [];
        foreach ($st->fetchAll() as $c) {
            $p = json_decode((string) $c['payload'], true);
            if (is_array($p)) {
                $out[$c['entity_id']] = ['title' => $p['title'], 'body' => $p['body'], 'source' => $p['source'], 'author' => $p['author'], 'reference_text' => $p['reference'], 'grade' => $p['grade']];
            }
        }
        return $out;
    }

    public static function postFingerprint(array $p): string
    {
        return self::print(['post', $p['title'], $p['body'], (string) $p['source'], (string) $p['author'], (string) $p['reference_text'], (string) $p['grade']]);
    }

    private function fromPosts(): array
    {
        $out = [];
        $slots = [];
        foreach ($this->pdo->query("SELECT context_key, post_ids FROM worship_library WHERE kind = 'slots' AND enabled = 1")->fetchAll() as $s) {
            foreach ((array) json_decode((string) $s['post_ids'], true) as $id) {
                $slots[$id][] = $s['context_key'] === '07:00' ? 'morning' : 'evening';
            }
        }
        $last = array_map([self::class, 'postFingerprint'], self::livePosts($this->pdo));
        foreach ($this->pdo->query("SELECT * FROM posts WHERE status <> 'ARCHIVED' ORDER BY sort_order, created_at, post_id")->fetchAll() as $row) {
            $p = self::postWork($row);
            $sources = [];
            if (trim($p['source'] . $p['reference_text'] . $p['author']) !== '') {
                $quran = strpos((string) $p['reference_text'], 'سورة') !== false;
                $hadith = !$quran && (trim((string) $p['grade']) !== '' || preg_match('/صحيح (البخاري|مسلم)|سنن|مسند/u', $p['source'] . $p['reference_text']));
                $sources[] = ['kind' => $quran ? 'quran' : ($hadith ? 'hadith' : 'scholar'), 'text' => '', 'reference' => implode(' · ', array_filter([(string) $p['source'], (string) $p['reference_text'], (string) $p['author']])),
                    'grade' => (string) $p['grade'], 'link' => '', 'book' => (string) $p['source'], 'page' => '', 'number' => ''];
            }
            $live = $row['status'] === 'PUBLISHED';
            $moments = array_values(array_unique($slots[$row['post_id']] ?? []));
            $parts = [self::part('post', 'العنوان', 'plain', (string) $p['title']), self::part('post', 'المنشور كاملًا', 'post', (string) $p['body'])];
            if (strpos((string) $p['body'], '﴿') !== false) {
                $more = ['quran'];
            }
            $t = self::text('post', (string) $row['post_id'], 'posts', (string) $p['title'], array_merge($parts, self::evidence($sources)), $sources, [
                'moments' => $moments, 'whenLabel' => $moments ? implode('، ', array_map(function ($m) { return LineBook::MOMENTS[$m]; }, $moments)) : 'في المنشورات', 'shown' => $live,
                'pending' => $live ? self::postFingerprint($p) !== self::postFingerprint($row) : ($last[$row['post_id']] ?? '') !== self::postFingerprint($p), 'isNew' => (int) $row['post_revision'] === 0, 'fingerprint' => self::postFingerprint($p),
                'video' => (string) ($p['video_media_id'] ?? ''), 'image' => (string) ($p['thumbnail_media_id'] ?? ''),
            ]);
            if (isset($more)) {
                $t['kinds'] = array_values(array_unique(array_merge($more, array_diff($t['kinds'], ['ours']))));
                unset($more);
            }
            $out[] = $t;
        }
        return $out;
    }

    public static function hadithFingerprint(array $h): string
    {
        return self::print(['hadith', $h['collection'], (string) $h['number_text'], $h['text'], (string) $h['grade'], (string) $h['narrator'], (string) $h['explanation']]);
    }

    private function fromHadith(): array
    {
        $links = [];
        $bundled = [];
        foreach (json_decode((string) file_get_contents(__DIR__ . '/../data/hadith_80.json'), true) as $i => $h) {
            $links[$h['book'] . ' ' . $h['number']] = (string) $h['url'];
            $bundled[Uuid::fromName('hadith-80:' . ($i + 1))] = ['collection' => $h['book'], 'number_text' => (string) $h['number'], 'text' => $h['textAr'], 'grade' => 'صحيح',
                'narrator' => $h['narrator'], 'source' => $h['section'], 'explanation' => null, 'status' => 'APP', 'revision' => 1];
        }
        // What the phones have of a hadith stands in the change log; the row is the text being corrected.
        $live = [];
        foreach ($this->pdo->query("SELECT c.entity_id, c.payload FROM content_changes c JOIN (SELECT entity_id, MAX(revision) r FROM content_changes WHERE entity_type = 'hadith' AND operation = 'upsert' GROUP BY entity_id) m
            ON m.entity_id = c.entity_id AND m.r = c.revision WHERE c.entity_type = 'hadith' AND c.operation = 'upsert'")->fetchAll() as $c) {
            $p = json_decode((string) $c['payload'], true);
            if (is_array($p)) {
                $live[$c['entity_id']] = self::hadithFingerprint(['collection' => $p['collection'], 'number_text' => $p['number'], 'text' => $p['text'], 'grade' => $p['grade'], 'narrator' => $p['narrator'], 'explanation' => $p['explanation']]);
            }
        }
        $rows = [];
        foreach ($this->pdo->query('SELECT * FROM hadith ORDER BY collection, sort_order, hadith_id')->fetchAll() as $h) {
            $retired = in_array($h['collection'], ContentService::RETIRED_COLLECTIONS, true);
            if (!($retired && $h['status'] === 'ARCHIVED')) {
                $rows[$h['hadith_id']] = $h;
            }
        }
        $saved = [];
        foreach ($this->pdo->query("SELECT name, value FROM dashboard_state WHERE account_id = 0 AND name LIKE 'hadith_link:%'")->fetchAll() as $s) {
            $saved[substr($s['name'], 12)] = $s['value'];
        }
        $out = [];
        foreach ($rows + $bundled as $id => $h) {
            $fp = self::hadithFingerprint($h);
            $inApp = $h['status'] === 'APP';
            $reference = trim($h['collection'] . ($h['number_text'] !== null && $h['number_text'] !== '' ? '، رقم ' . TemplateRenderer::arabicDigits((string) $h['number_text']) : ''));
            $link = self::web($saved[$id] ?? $links[$h['collection'] . ' ' . $h['number_text']] ?? '');
            $source = ['kind' => 'hadith', 'text' => $h['text'], 'reference' => $reference, 'grade' => (string) $h['grade'], 'link' => $link, 'book' => $h['collection'], 'page' => '',
                'number' => (string) $h['number_text'], 'narrator' => (string) $h['narrator']];
            $shown = $inApp || $h['status'] === 'PUBLISHED';
            $out[] = self::text('hadith', (string) $id, 'hadith', $reference, [
                self::part('post', 'الحديث', 'hadith', (string) $h['text'], implode(' · ', array_filter([$h['narrator'] ? 'عن ' . $h['narrator'] : '', $reference, (string) $h['grade']])), $link),
                self::part('post', 'الشرح', 'plain', (string) $h['explanation']),
            ], [$source], ['whenLabel' => 'في الأحاديث', 'shown' => $shown, 'editable' => !$inApp, 'pending' => !$inApp && ($live[$id] ?? '') !== $fp,
                'isNew' => !$inApp && (int) $h['revision'] === 0, 'fingerprint' => $fp]);
        }
        return $out;
    }

    /** The newest proposal for a text that is only inside the app. @return array<string,array<string,string>> "type:id" => part key => text */
    private function proposed(): array
    {
        $out = [];
        foreach ($this->pdo->query("SELECT v.text_type, v.text_id, v.data FROM text_versions v JOIN (SELECT MAX(id) id FROM text_versions WHERE text_type IN ('dhikr', 'fasting', 'other') GROUP BY text_type, text_id) m ON m.id = v.id")->fetchAll() as $v) {
            $out[$v['text_type'] . ':' . $v['text_id']] = (array) json_decode((string) $v['data'], true);
        }
        return $out;
    }

    private function fromApp(): array
    {
        $proposed = $this->proposed();
        $out = [];
        foreach (AppTexts::all() as $type => $list) {
            foreach ($list as $id => $x) {
                $mine = $proposed["$type:$id"] ?? [];
                $differs = false;
                $parts = [];
                foreach ($x['parts'] as $p) {
                    $text = (string) ($mine[$p['key']] ?? $p['text']);
                    $differs = $differs || $text !== $p['text'];
                    $evidence = in_array($p['kind'], ['ayah', 'hadith', 'quote'], true) && $type !== 'other';
                    $parts[] = self::part($evidence ? 'evidence' : 'post', $p['label'], $p['kind'], $text, $p['reference']) + ['key' => $p['key'], 'was' => $p['text']];
                }
                $t = self::text($type, (string) $id, $type === 'other' ? 'other' : 'app', $x['title'], $parts, $x['sources'],
                    ['whenLabel' => $x['when'], 'shown' => true, 'nextVersionOnly' => true, 'pending' => $differs]);
                $t['fingerprint'] = self::print(['app', $t['title'], array_map(function ($p) { return [$p['label'], $p['text'], $p['reference']]; }, $t['parts'])]);
                $out[] = $t;
            }
        }
        return $out;
    }

    /** The templates, combos and older pages of the editorial catalog. The app does not read them today; the owner has them under the advanced pages. */
    private function fromOldPages(): array
    {
        $out = [];
        foreach ($this->pdo->query("SELECT item_id, kind, status, title, data, published_data FROM editorial_items WHERE kind NOT IN ('worship', 'pool') AND status <> 'ARCHIVED' ORDER BY kind, item_id")->fetchAll() as $r) {
            $d = (array) json_decode((string) $r['data'], true);
            $parts = [];
            foreach (EditorialSchema::fields((string) $r['kind']) as $key => $f) {
                if (in_array($f['type'], ['text', 'textarea'], true) && ($f['public'] ?? true) !== false && $key !== 'reviewer' && is_string($d[$key] ?? null)) {
                    $parts[] = self::part('notice', (string) $f['label'], 'plain', $d[$key]);
                }
            }
            $out[] = self::text('page', (string) $r['item_id'], 'other', (string) $r['title'], $parts, [], [
                'whenLabel' => 'لا تصل إلى الهواتف الآن', 'shown' => $r['status'] === 'PUBLISHED', 'editable' => false, 'isNew' => $r['status'] !== 'PUBLISHED',
                'address' => '/admin/e/' . $r['kind'] . '/' . $r['item_id'], 'fingerprint' => self::print(['page', $r['kind'], $parts]),
            ]);
        }
        return $out;
    }
}
