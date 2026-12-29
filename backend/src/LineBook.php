<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * The notification lines: every single text the phones build a notification from, with its fixed number, its
 * type, when it appears, whether it is on, and its source.
 *
 * What a phone shows is the line bundled in the app (data/lines_bundled.json, the app's own file) unless the
 * dashboard published another text for it, and unless it was switched off here. GET /api/v1/lines carries only
 * these differences, so a phone without internet keeps its bundled lines, and phones on 1.0.1 are not affected.
 *
 * An intention or plain advice is published by the owner himself. An ayah, a hadith or a scholar's words need a
 * named scholar's review, unless the text is exactly the one phones already have and only its times changed.
 * Switching a line off needs nothing and works at once.
 */
final class LineBook
{
    public const TYPES = ['niyyah' => 'النية', 'faidah' => 'الفائدة', 'dhikr' => 'الذكر', 'name' => 'الاسم والآية', 'qawl' => 'قول', 'moment' => 'سطر لهذا الوقت'];
    public const MOMENTS = ['before' => 'قبل الصلاة', 'at' => 'عند الأذان', 'after' => 'بعد الصلاة', 'morning' => 'صباحًا', 'evening' => 'مساءً'];
    public const LABELS = ['prepare' => 'قبل الصلاة', 'praying' => 'وأنت تصلي', 'after' => 'بعد الصلاة', 'sunnah' => 'السنة الراتبة', 'today' => 'عمل اليوم', 'tonight' => 'هذه الليلة'];
    /** The sections in the owner's order. */
    public const SECTIONS = ['niyyah' => 'النية', 'faidah' => 'الفائدة أو الذكر', 'name' => 'الاسم والآية', 'qawl' => 'قول', 'moment' => 'سطر لهذا الوقت'];
    /** Where a text comes from. */
    public const ORIGINS = ['own' => 'من كلامنا (نية أو نصيحة)', 'hadith' => 'حديث', 'quran' => 'آية', 'scholar' => 'كلام عالم'];
    public const BOOKS = ['صحيح البخاري', 'صحيح مسلم', 'سنن أبي داود', 'جامع الترمذي', 'سنن النسائي', 'سنن ابن ماجه', 'مسند أحمد', 'موطأ مالك'];
    public const INTENTION_CATEGORIES = ['prayer_intentions', 'after_prayer_intentions', 'work_intentions', 'daily_intentions'];

    // The room of a notification on a current phone, as in the app (AlertRoom.MODERN).
    public const ROOM = 10.45;
    public const LETTERS = 46;
    public const HEADING = 0.8;
    private const FIRST_OWN_NUMBER = 1001;

    /** @var PDO */
    private $pdo;
    /** @var Editorial */
    private $ed;
    /** @var ContentService */
    private $content;
    /** @var array<string,array<string,mixed>>|null */
    private $all;
    /** @var array<string,array<string,mixed>>|null */
    private static $bundled;
    /** @var string see [notice] */
    private $notice = '';
    /** @var (callable(string,array<string,mixed>):bool)|null says whether a live line may be read; null: no such limit */
    private $allow;

    public function __construct(PDO $pdo, Editorial $ed, ContentService $content)
    {
        $this->pdo = $pdo;
        $this->ed = $ed;
        $this->content = $content;
    }

    // ---- reading --------------------------------------------------------------------------------

    /** @return array<string,array<string,mixed>> the app's own lines and posts, by id, in the public shape */
    public static function bundled(): array
    {
        if (self::$bundled === null) {
            self::$bundled = [];
            foreach (json_decode((string) file_get_contents(__DIR__ . '/../data/lines_bundled.json'), true)['items'] as $item) {
                self::$bundled[$item['id']] = $item;
            }
        }
        return self::$bundled;
    }

    /** The public shape of a stored item: what a phone reads. No website, no internal field. @param array<string,mixed> $d */
    public static function publicItem(string $id, array $d): array
    {
        $sources = [];
        foreach ((array) $d['sources'] as $s) {
            if (($s['type'] ?? '') !== 'fatwa') {
                $sources[] = array_filter(['citation' => (string) ($s['citation'] ?? ''), 'grade' => (string) ($s['grade'] ?? '')], 'strlen');
            }
        }
        return [
            'id' => $id, 'category' => (string) $d['category'], 'contentType' => (string) $d['content_type'], 'title' => (string) $d['title'],
            'notificationShort' => (string) $d['notification_short'], 'fullPost' => (string) $d['full_post'],
            'practicalAction' => (string) $d['practical_action'], 'arabicText' => (string) $d['arabic_text'],
            'count' => (int) $d['count'], 'countNote' => (string) $d['count_note'],
            'relatedItems' => array_values((array) $d['related_items']), 'sources' => $sources,
            'extra' => ['line' => self::withShort($id, $d['extra']['line'] ?? self::bundled()[$id]['extra']['line'] ?? ['no' => 0, 'type' => '', 'on' => false, 'moments' => [], 'prayers' => [], 'text' => ''])],
        ];
    }

    /**
     * Lines stored before the short form existed have no short text of their own: the one bundled in the app goes with
     * the text it was made from. A stored one, also an emptied one, always wins.
     */
    private static function withShort(string $id, array $line): array
    {
        $own = self::bundled()[$id]['extra']['line'] ?? null;
        if ($own === null) {
            return $line;
        }
        if (!isset($line['short']) && isset($own['short']) && $line['text'] === $own['text']) {
            $line['short'] = $own['short'];
        }
        foreach (['prayer', 'life'] as $k) {
            if (isset($line['name']) && !isset($line['name'][$k . 'Short']) && isset($own['name'][$k . 'Short']) && $line['name'][$k] === $own['name'][$k]) {
                $line['name'][$k . 'Short'] = $own['name'][$k . 'Short'];
            }
        }
        return $line;
    }

    // ---- «مختصر»: three rows, each on one line of the phone --------------------------------------

    public static function letters(string $text): int
    {
        return mb_strlen(trim((string) preg_replace('/[\x{0610}-\x{061A}\x{064B}-\x{065F}\x{0670}\x{06D6}-\x{06ED}\x{0640}]/u', '', $text)), 'UTF-8');
    }

    /** The name at the start of the row a line of this type takes. */
    public static function rowLabel(string $type, string $moment = 'at'): string
    {
        return ['niyyah' => 'النية', 'name' => 'الاسم'][$type] ?? (['morning' => 'اليوم', 'evening' => 'الليلة'][$moment] ?? 'الصلاة');
    }

    public static function fitsRow(string $type, string $short, string $moment = 'at'): bool
    {
        return self::letters(self::rowLabel($type, $moment) . ': ' . $short) <= self::LETTERS;
    }

    /** The short text a phone can use, or ''. A scholar's words are shown whole or not at all. */
    public static function short(array $line, string $moment = 'at'): string
    {
        $s = trim((string) ($line['short'] ?? ''));
        return $s !== '' && $line['type'] !== 'qawl' && self::fitsRow($line['type'], $s, $moment) ? $s : '';
    }

    /**
     * Every line by id: `work` is the text being edited, `live` the text on the phones (null for a new one).
     *
     * @return array<string,array{id:string,no:int,work:array<string,mixed>,live:?array<string,mixed>,on:bool,dirty:bool,version:int,bundled:bool}>
     */
    public function all(): array
    {
        if ($this->all !== null) {
            return $this->all;
        }
        $state = [];
        foreach ($this->pdo->query('SELECT * FROM line_state')->fetchAll() as $s) {
            $state[$s['item_id']] = $s;
        }
        $rows = [];
        foreach ($this->pdo->query("SELECT item_id, status, version, data, published_data FROM editorial_items WHERE kind = 'worship' AND status <> 'ARCHIVED'")->fetchAll() as $r) {
            $rows[$r['item_id']] = $r;
        }
        $bundled = self::bundled();
        $this->all = [];
        foreach (array_unique(array_merge(array_keys($bundled), array_keys($rows))) as $id) {
            $id = (string) $id;
            $r = $rows[$id] ?? null;
            $work = $r !== null ? self::publicItem($id, json_decode((string) $r['data'], true)) : $bundled[$id];
            $published = $r !== null && $r['status'] === 'PUBLISHED' && $r['published_data'] !== null;
            $live = $published ? self::publicItem($id, json_decode((string) $r['published_data'], true)) : ($bundled[$id] ?? null);
            $no = (int) ($bundled[$id]['extra']['line']['no'] ?? $state[$id]['line_no'] ?? $work['extra']['line']['no'] ?? 0);
            $switched = $state[$id]['is_on'] ?? null;
            $this->all[$id] = [
                'id' => $id, 'no' => $no, 'work' => $work, 'live' => $live, 'bundled' => isset($bundled[$id]),
                'on' => $live !== null && ($switched !== null ? (bool) $switched : !empty($live['extra']['line']['on'])),
                'dirty' => $live !== $work, 'version' => $r !== null ? (int) $r['version'] : 0,
            ];
        }
        return $this->all;
    }

    /** Something was changed outside this class. */
    public function refresh(): void
    {
        $this->forget();
    }

    private function forget(): void
    {
        $this->all = null;
    }

    /** @return array<string,mixed>|null */
    public function byNumber(int $no): ?array
    {
        foreach ($this->all() as $l) {
            if ($l['no'] === $no) {
                return $l;
            }
        }
        return null;
    }

    /** Lines only: a post without a place in the notifications has no type. @return array<string,array<string,mixed>> */
    public function lines(): array
    {
        return array_filter($this->all(), function ($l) { return $l['work']['extra']['line']['type'] !== ''; });
    }

    /** @return array<int,array<string,mixed>> the ninety-nine names, or the intentions, on or off */
    public function names(): array
    {
        return $this->ofCategories(['allah_names']);
    }

    /** @return array<int,array<string,mixed>> */
    public function intentions(): array
    {
        return $this->ofCategories(self::INTENTION_CATEGORIES);
    }

    /** @param array<int,string> $categories @return array<int,array<string,mixed>> */
    private function ofCategories(array $categories): array
    {
        $out = array_filter($this->all(), function ($l) use ($categories) { return in_array($l['work']['category'], $categories, true); });
        usort($out, function ($a, $b) { return $a['no'] <=> $b['no']; });
        return $out;
    }

    /** The text of a line exactly as the notification writes it. A name is never without its ayah. */
    public static function text(array $line): string
    {
        return $line['type'] === 'name' ? $line['text'] . "\n" . ($line['name']['ayah'] ?? '') : (string) $line['text'];
    }

    // ---- how much room a text takes (the same measure as the app) -------------------------------

    public static function rows(string $text): int
    {
        $n = 0;
        foreach (explode("\n", $text) as $line) {
            $n += max(1, (int) ceil(self::letters($line) / self::LETTERS));
        }
        return $n;
    }

    /** The most lines of text a section of this type may take before it stops fitting beside the others. */
    public static function mostRows(string $type): int
    {
        return ['name' => 6, 'qawl' => 4][$type] ?? 3;
    }

    // ---- preview --------------------------------------------------------------------------------

    /** Every line that may appear at this moment, in number order. @return array<int,array<string,mixed>> */
    public function candidates(string $section, string $moment, string $prayer): array
    {
        $type = $section === 'faidah' && !in_array($moment, ['before', 'at'], true) ? 'dhikr' : $section;
        $out = [];
        foreach ($this->lines() as $l) {
            $line = ($l['live'] ?? $l['work'])['extra']['line'];
            if ($l['on'] && $line['type'] === $type && self::fits($line, $moment, $prayer) && ($type !== 'name' || ($line['name']['ayah'] ?? '') !== '')) {
                $out[] = $l;
            }
        }
        usort($out, function ($a, $b) { return $a['no'] <=> $b['no']; });
        return $out;
    }

    public static function fits(array $line, string $moment, string $prayer): bool
    {
        return in_array($moment, (array) $line['moments'], true) && ($prayer === '' || !$line['prayers'] || in_array($prayer, $line['prayers'], true));
    }

    public static function title(string $moment, string $prayer): string
    {
        $name = EditorialSchema::PRAYERS[$prayer] ?? '';
        return ['before' => 'بعد ١٠ دقائق صلاة ' . $name, 'at' => 'حان وقت صلاة ' . $name, 'after' => 'بعد صلاة ' . $name, 'morning' => 'منشور الصباح', 'evening' => 'منشور المساء'][$moment];
    }

    /**
     * One notification of this moment, built by the app's rules. [turn] walks through the examples; [edited] is a
     * line shown in its own section with the text being edited.
     *
     * @param array<string,mixed>|null $edited a public item
     * With [short] the lines are the ones the form «مختصر» would take; `short` holds its three rows, or fewer when a
     * line has no short text.
     *
     * @return array{title:string,sections:array<int,array<string,mixed>>,short:array<int,array<string,mixed>>,related:array<int,array{title:string,text:string}>}
     */
    public function preview(string $moment, string $prayer, int $turn = 0, ?array $edited = null, bool $short = false): array
    {
        $view = $this->build($moment, $prayer, $turn, $edited, false);
        if ($short && count($view['short']) < 3) {
            // As in the app: only when a chosen line has no short text is the next one that has it taken.
            $other = $this->build($moment, $prayer, $turn, $edited, true);
            return count($other['short']) === 3 ? $other : $view;
        }
        return $view;
    }

    private function build(string $moment, string $prayer, int $turn, ?array $edited, bool $shortOnly): array
    {
        $mine = $edited['extra']['line'] ?? null;
        $mineSection = $mine === null ? '' : ($mine['type'] === 'dhikr' ? 'faidah' : $mine['type']);
        $picked = [];
        $room = self::ROOM - 3 * self::HEADING;
        $pools = [];
        foreach (['name', 'niyyah', 'faidah'] as $s) {
            if ($mineSection === $s) {
                $pools[$s] = [['id' => $edited['id'], 'no' => (int) $mine['no'], 'item' => $edited]];
                continue;
            }
            $pools[$s] = array_map(function ($l) { return ['id' => $l['id'], 'no' => $l['no'], 'item' => $l['live']]; }, $this->candidates($s, $moment, $prayer));
            if ($shortOnly) {
                $with = array_values(array_filter($pools[$s], function ($c) use ($moment) { return self::short($c['item']['extra']['line'], $moment) !== ''; }));
                $pools[$s] = $with ?: $pools[$s];
            }
            $n = count($pools[$s]);
            if ($n) {
                $k = ($turn * ($s === 'name' ? 7 : 1)) % $n;
                $pools[$s] = array_merge(array_slice($pools[$s], $k), array_slice($pools[$s], 0, $k));
            }
        }
        $least = array_map(function ($p) { return $p ? min(array_map(function ($c) { return self::rows(self::text($c['item']['extra']['line'])); }, $p)) : 0; }, $pools);
        $left = $room;
        foreach ($pools as $s => $pool) {
            unset($least[$s]);
            $rest = array_sum($least);
            foreach ($pool as $c) {
                if (self::rows(self::text($c['item']['extra']['line'])) + $rest <= $left) {
                    $picked[$s] = $c;
                    break;
                }
            }
            if (!isset($picked[$s]) && $pool) {
                $picked[$s] = $pool[0];
            }
            if (isset($picked[$s])) {
                $left -= self::rows(self::text($picked[$s]['item']['extra']['line']));
            }
        }
        $sections = [];
        foreach ($picked as $s => $c) {
            $sections[$s] = $this->section($s, $c['item'], $c['no']);
        }
        $quote = $mineSection === 'qawl' ? ['item' => $edited, 'no' => (int) $mine['no']] : $this->linkedQuote($picked, $moment, $prayer, $turn);
        if ($quote !== null) {
            $sections['qawl'] = $this->section('qawl', $quote['item'], $quote['no']);
        }
        $extra = $mineSection === 'moment' ? $this->section('moment', $edited, (int) $mine['no']) : $this->momentLine($picked['name'] ?? null, $moment, $prayer, $turn, $shortOnly);
        if ($extra !== null) {
            $sections['moment'] = $extra;
        }
        $ordered = [];
        foreach ($this->order($moment, $prayer) as $s) {
            if (isset($sections[$s])) {
                $ordered[] = $sections[$s];
            }
        }
        if ($edited !== null) {
            foreach ($ordered as $i => $s) {
                $ordered[$i]['edited'] = $s['id'] === $edited['id'];
            }
        }
        return ['title' => self::title($moment, $prayer), 'sections' => self::fitting($ordered), 'short' => self::shortRows($sections, $moment, $edited['id'] ?? null), 'related' => $this->related(array_column($picked, 'item'))];
    }

    /** @param array<string,array<string,mixed>> $sections by section @return array<int,array<string,mixed>> */
    private static function shortRows(array $sections, string $moment, ?string $edited): array
    {
        $row = function (string $s) use ($sections, $moment, $edited): ?array {
            $x = $sections[$s] ?? null;
            if ($x === null || ($s === 'moment' && !in_array($moment, ['morning', 'evening'], true) && $x['about'] === 'today')) {
                return null;
            }
            $line = $x['post']['extra']['line'];
            $type = $x['part'] === 'text' ? $line['type'] : 'moment';
            $text = $x['part'] === 'text' ? self::short($line, $moment) : (string) ($line['name'][$x['part'] . 'Short'] ?? '');
            $mine = $x['id'] === $edited && $x['part'] === 'text';
            if (!$mine && ($text === '' || !self::fitsRow($type, $text, $moment))) {
                return null;
            }
            return ['section' => $s, 'no' => $x['no'], 'label' => self::rowLabel($type, $moment), 'text' => $mine ? trim((string) ($line['short'] ?? '')) : $text, 'edited' => $mine];
        };
        $third = in_array($moment, ['morning', 'evening'], true) ? [$row('moment'), $row('faidah')] : [$row('faidah'), $row('moment')];
        // The line being edited is the one to look at, whatever comes first on the phone.
        if ($third[1] !== null && $third[1]['edited']) {
            $third = array_reverse($third);
        }
        return array_values(array_filter([$row('niyyah'), $row('name'), $third[0] ?? $third[1]]));
    }

    private function section(string $s, array $item, int $no): array
    {
        $line = $item['extra']['line'];
        $label = $s === 'moment' ? (self::LABELS[$line['label'] ?? 'today'] ?? 'عمل اليوم') : ($line['type'] === 'dhikr' ? 'الذكر وفائدته' : self::TYPES[$line['type']]);
        return ['section' => $s, 'id' => $item['id'], 'no' => $no, 'label' => $label, 'text' => self::text($line), 'post' => $item, 'part' => 'text', 'about' => $line['label'] ?? 'today', 'edited' => false, 'shown' => true];
    }

    private function linkedQuote(array $picked, string $moment, string $prayer, int $turn): ?array
    {
        $ids = array_column($picked, 'id');
        $dhikr = isset($picked['faidah']) && $picked['faidah']['item']['extra']['line']['type'] === 'dhikr';
        $list = array_values(array_filter($this->candidates('qawl', $moment, $prayer), function ($l) use ($ids, $dhikr) {
            $links = (array) ($l['live']['extra']['line']['quote']['links'] ?? []);
            return array_intersect($ids, $links) || ($dhikr && in_array('dhikr', $links, true));
        }));
        return $list ? ['item' => $list[$turn % count($list)]['live'], 'no' => $list[$turn % count($list)]['no']] : null;
    }

    private function momentLine(?array $name, string $moment, string $prayer, int $turn, bool $shortOnly = false): ?array
    {
        $usable = function (string $short, string $label) use ($moment, $prayer, $shortOnly): bool {
            return !$shortOnly || ($short !== '' && self::fitsRow('moment', $short, $moment) && ($prayer === '' || $label !== 'today'));
        };
        $own = function (string $text, string $moments, string $label) use ($name, $moment, $usable): ?array {
            $n = $name['item']['extra']['line']['name'] ?? [];
            if (!$usable((string) ($n[$text . 'Short'] ?? ''), $label) || ($n[$text] ?? '') === '' || !in_array($moment, (array) ($n[$moments] ?? []), true)) {
                return null;
            }
            return ['section' => 'moment', 'id' => $name['id'], 'no' => $name['no'], 'label' => self::LABELS[$label] ?? 'عمل اليوم', 'text' => $n[$text],
                'post' => $name['item'], 'part' => $text, 'about' => $label, 'edited' => false, 'shown' => true];
        };
        $prayerLine = $name === null ? null : $own('prayer', 'prayerMoments', (string) ($name['item']['extra']['line']['name']['prayerLabel'] ?? 'praying'));
        $life = $name === null || in_array($prayer, ['maghrib', 'isha'], true) ? null : $own('life', 'lifeMoments', 'today');
        $list = array_values(array_filter($this->candidates('moment', $moment, $prayer), function ($l) use ($usable) {
            $line = $l['live']['extra']['line'];
            return $usable((string) ($line['short'] ?? ''), (string) ($line['label'] ?? 'today'));
        }));
        $line = $list ? $this->section('moment', $list[$turn % count($list)]['live'], $list[$turn % count($list)]['no']) : null;
        if ($moment === 'at') {
            return $prayerLine ?? $line;
        }
        if ($moment === 'morning') {
            return $turn % 2 === 0 ? ($line ?? $life) : ($life ?? $line);
        }
        return $line ?? $prayerLine ?? $life;
    }

    /** Marks the optional sections that the notification has no room for: they appear in the reading window only. */
    private static function fitting(array $sections): array
    {
        $size = function () use (&$sections): float {
            $n = 0.0;
            foreach ($sections as $s) {
                $n += $s['shown'] ? self::rows($s['text']) + self::HEADING : 0;
            }
            return $n;
        };
        for ($i = count($sections) - 1; $i >= 0 && $size() > self::ROOM; $i--) {
            if (in_array($sections[$i]['section'], ['qawl', 'moment'], true) && count(array_filter(array_column($sections, 'shown'))) > 3) {
                $sections[$i]['shown'] = false;
            }
        }
        return $sections;
    }

    /** Posts linked to the intention, the name or the dhikr shown, and nothing else. @return array<int,array{title:string,text:string}> */
    private function related(array $items): array
    {
        $out = [];
        $shown = array_column($items, 'id');
        $all = $this->all();
        foreach ($items as $item) {
            if (!in_array($item['extra']['line']['type'], ['niyyah', 'name', 'dhikr'], true)) {
                continue;
            }
            foreach ((array) ($item['extra']['line']['posts'] ?? []) as $id) {
                $p = $this->content->postRow((string) $id);
                if ($p !== null && $p['status'] === 'PUBLISHED') {
                    $out[$id] = ['title' => (string) $p['title'], 'text' => (string) $p['body']];
                }
            }
            foreach ($item['relatedItems'] as $id) {
                $l = $all[$id] ?? null;
                if ($l !== null && $l['live'] !== null && !in_array($id, $shown, true) && ($l['on'] || $l['work']['extra']['line']['type'] === '')) {
                    $out[$id] = ['title' => $l['live']['title'], 'text' => $l['live']['fullPost']];
                }
            }
        }
        return array_slice(array_values($out), 0, 6);
    }

    // ---- the order of the sections --------------------------------------------------------------

    /** @return array<string,array<int,string>> scope => sections */
    public function layouts(): array
    {
        $out = [];
        foreach ($this->pdo->query('SELECT scope, sections FROM line_layout ORDER BY scope')->fetchAll() as $r) {
            $out[$r['scope']] = explode(',', $r['sections']);
        }
        return $out;
    }

    /** @return array<int,string> the open sections of this moment, in order */
    public function order(string $moment, string $prayer): array
    {
        $l = $this->layouts();
        return $l[$moment . ':' . $prayer] ?? $l[$moment] ?? $l['all'] ?? array_keys(self::SECTIONS);
    }

    /** @param array<int,string> $sections in order; a section left out is closed */
    public function saveOrder(string $scope, array $sections, ?int $uid): void
    {
        $scopes = ['all'];
        foreach (array_keys(self::MOMENTS) as $m) {
            $scopes[] = $m;
            foreach (in_array($m, ['before', 'at', 'after'], true) ? array_keys(EditorialSchema::PRAYERS) : [] as $p) {
                $scopes[] = "$m:$p";
            }
        }
        Validation::oneOf($scope, $scopes, 'أين يُطبّق الترتيب؟');
        $sections = array_values(array_unique(array_intersect($sections, array_keys(self::SECTIONS))));
        if (count(array_diff($sections, ['qawl'])) < 3) {
            throw new ValidationError('يجب أن يبقى في الإشعار ثلاثة أقسام على الأقل غير «قول»، لأن القول لا يظهر إلا إذا ارتبط بغيره.');
        }
        $this->content->transaction(function () use ($scope, $sections, $uid): void {
            $value = implode(',', $sections);
            $this->pdo->prepare('INSERT INTO line_layout (scope, sections, updated_by, updated_at) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE sections = VALUES(sections), updated_by = VALUES(updated_by), updated_at = VALUES(updated_at)')
                ->execute([$scope, $value, $uid, gmdate('Y-m-d H:i:s')]);
            if ($scope === 'all' || strpos($scope, ':') === false) {
                // «لكل الصلوات» means all of them: a narrower order set earlier must not keep winning.
                $narrower = $scope === 'all' ? "scope <> 'all'" : 'scope LIKE ' . $this->pdo->quote($scope . ':%');
                $this->pdo->prepare("UPDATE line_layout SET sections = ?, updated_by = ?, updated_at = ? WHERE $narrower")->execute([$value, $uid, gmdate('Y-m-d H:i:s')]);
            }
            $this->content->audit($uid, 'line.order', 'worship', $scope, implode('، ', array_map(function ($s) { return self::SECTIONS[$s]; }, $sections)));
            $this->ed->catalogChanged();
        });
    }

    // ---- switching on and off -------------------------------------------------------------------

    public function switchLine(string $id, bool $on, ?int $uid): void
    {
        $this->forget();
        $l = $this->all()[$id] ?? null;
        if ($l === null || $l['work']['extra']['line']['type'] === '') {
            throw new ValidationError('السطر غير موجود.');
        }
        if ($on) {
            if ($l['live'] === null) {
                throw new ValidationError('هذا كلام جديد. يظهر للناس بعد أن توافق عليه.');
            }
            $missing = self::missing($l['live']);
            if ($missing) {
                throw new ValidationError('لا يمكن إظهار هذا الكلام الآن: ' . implode(' ', $missing));
            }
        }
        $this->content->transaction(function () use ($l, $id, $on, $uid): void {
            $this->state($id, ['is_on' => $on ? 1 : 0], $uid);
            $this->ed->note($id, $on ? 'on' : 'off', $uid);
            $this->content->audit($uid, $on ? 'line.on' : 'line.off', 'worship', $id, 'سطر ' . $l['no']);
            $this->ed->catalogChanged();
        });
        $this->forget();
    }

    /** @param array<string,int|null> $set */
    private function state(string $id, array $set, ?int $uid): void
    {
        $now = gmdate('Y-m-d H:i:s');
        $this->pdo->prepare('INSERT IGNORE INTO line_state (item_id, updated_by, updated_at) VALUES (?, ?, ?)')->execute([$id, $uid, $now]);
        foreach ($set as $column => $value) {
            $this->pdo->prepare("UPDATE line_state SET $column = ?, updated_by = ?, updated_at = ? WHERE item_id = ?")->execute([$value, $uid, $now, $id]);
        }
    }

    // ---- editing --------------------------------------------------------------------------------

    /** «من كلامنا», a hadith, an ayah or a scholar's words. */
    public static function origin(array $item): string
    {
        $type = $item['extra']['line']['type'];
        if ($type === 'qawl') {
            return 'scholar';
        }
        return ['hadith' => 'hadith', 'quran' => 'quran', 'scholarly_explanation' => 'scholar', 'suggested_intention' => 'own', 'practical_advice' => 'own'][$item['contentType']] ?? 'scholar';
    }

    /** What a line still needs before it can be shown. @return array<int,string> Arabic sentences */
    public static function missing(array $item): array
    {
        $line = $item['extra']['line'];
        $out = [];
        if ($line['type'] === 'name' && ($line['name']['ayah'] ?? '') === '') {
            $out[] = 'اختر آية هذا الاسم، فالاسم وآيته لا يفترقان.';
        }
        if ($line['type'] === 'qawl') {
            $q = $line['quote'] ?? [];
            foreach (['by' => 'اكتب من قال هذا القول.', 'book' => 'اكتب اسم الكتاب.', 'page' => 'اكتب رقم الصفحة.', 'about' => 'اكتب عن ماذا يتكلم القول.'] as $k => $msg) {
                if (trim((string) ($q[$k] ?? '')) === '') {
                    $out[] = $msg;
                }
            }
            if (empty($q['links'])) {
                $out[] = 'اختر ما يرتبط به القول: الذكر، أو اسم، أو نية.';
            }
        } elseif (self::origin($item) === 'hadith' && !self::hadithSource($item['sources'])) {
            $out[] = 'اكتب كتاب الحديث ورقمه.';
        }
        if ($line['type'] !== '' && !$line['moments']) {
            $out[] = 'اختر متى يظهر الكلام.';
        }
        return $out;
    }

    /** @param array<int,array<string,mixed>> $sources @return array{0:string,1:string}|null book and number */
    public static function hadithSource(array $sources): ?array
    {
        foreach ($sources as $s) {
            if (preg_match('/^(.+?)\s*\(([0-9٠-٩]+)\)/u', (string) ($s['citation'] ?? ''), $m) && strpos($m[1], 'سورة') !== 0 && strpos($m[1], '،') === false) {
                return [$m[1], $m[2]];
            }
        }
        return null;
    }

    /** The religious part of an item: everything a scholar reviews. Its times, prayers and links are not in it. */
    private static function sacred(array $item): array
    {
        $l = $item['extra']['line'];
        $q = $l['quote'] ?? [];
        unset($q['links']);
        return [$item['title'], $item['fullPost'], $item['arabicText'], $item['sources'], $l['short'] ?? '', $l['type'] === 'name' ? $l['text'] : [$l['text'], $item['practicalAction']], $l['name']['ayah'] ?? '', $q, $l['type'] === 'qawl' ? 'scholar' : $item['contentType']];
    }

    /** True when the owner may publish this himself. */
    public function ownerMayPublish(array $line): bool
    {
        if (self::isPlain($line['work'])) {
            return true;
        }
        $base = $line['live'];
        return $base !== null && self::sacred($base) === self::sacred($line['work']);
    }

    /** An intention or plain advice, in our own words. */
    public static function isPlain(array $item): bool
    {
        $text = self::text($item['extra']['line']) . ' ' . $item['notificationShort'];
        return in_array($item['contentType'], ['suggested_intention', 'practical_advice'], true) && in_array($item['extra']['line']['type'], ['niyyah', 'faidah', 'moment', ''], true)
            && !preg_match('/﴿|«|قال (الله|رسول|النبي|ابن|الإمام|الشيخ)/u', $text);
    }

    /**
     * Saves the working text of a line from the form. Fields the form did not send stay as they are.
     *
     * @param array<string,mixed> $form
     * @param array<string,string>|null $hadith a hadith as this server has just read it (TextEditor), never words from a form
     * @return string the item id
     */
    public function save(?string $id, array $form, ?int $uid, int $expectedVersion = 0, ?array $hadith = null): string
    {
        $this->notice = '';
        $row = $id !== null ? $this->ed->row($id) : null;
        if ($id !== null && $row === null) {
            throw new ValidationError('السطر غير موجود في اللوحة بعد. اطلب من المطوّر إضافة محتوى التطبيق إليها.');
        }
        $data = $row['data'] ?? null;
        $new = $this->fromForm($id, $form, $data, $hadith);
        $this->content->transaction(function () use (&$id, $new, $row, $uid, $expectedVersion): void {
            if ($row === null) {
                $no = max(self::FIRST_OWN_NUMBER, 1 + (int) $this->pdo->query('SELECT COALESCE(MAX(line_no), 0) FROM line_state FOR UPDATE')->fetchColumn());
                $new['extra']['line']['no'] = $no;
                $id = $this->ed->create('worship', $new, $uid);
                $this->state($id, ['line_no' => $no, 'edited' => 1], $uid);
            } else {
                $this->ed->save((string) $id, $new, $uid, $expectedVersion);
                $this->state((string) $id, ['edited' => 1], $uid);
            }
        });
        $this->forget();
        return (string) $id;
    }

    /** Publishes the working text of a line to the phones. */
    public function publish(string $id, ?int $uid): void
    {
        $this->forget();
        $l = $this->all()[$id] ?? null;
        if ($l === null || $l['version'] === 0) {
            throw new ValidationError('السطر غير موجود.');
        }
        $missing = self::missing($l['work']);
        if ($missing) {
            throw new ValidationError('هذا الكلام محفوظ، ولا يظهر للناس قبل أن يكتمل: ' . implode(' ', $missing));
        }
        if (self::rows(self::text($l['work']['extra']['line'])) > self::mostRows($l['work']['extra']['line']['type'])) {
            throw new ValidationError('هذا الكلام أطول من مساحة الإشعار. اضغط «عدّل» واختصره.');
        }
        if (self::tooLong($l['work']['extra']['line'])) {
            throw new ValidationError('السطر المختصر أطول من مساحته في الإشعار. اضغط «عدّل» واختصره، أو اتركه فارغًا.');
        }
        $row = $this->ed->row($id);
        $reviewed = Editorial::isReviewed($row['data']);
        if (!$reviewed && !$this->ownerMayPublish($l)) {
            throw new ValidationError('هذا الكلام محفوظ، ولم يظهر للناس بعد. فيه آية أو حديث أو قول عالم، فيظهر بعد أن يوافق عليه المراجع الشرعي.');
        }
        $this->content->transaction(function () use ($id, $uid, $l): void {
            $this->ed->publishLine($id, $uid);
            // Publishing a line means that it appears, whatever it was before.
            if (!$l['on']) {
                $this->state($id, ['is_on' => 1], $uid);
            }
        });
        $this->forget();
    }

    /** A short text that does not fit its row at one of its moments. */
    public static function tooLong(array $line): bool
    {
        foreach ($line['type'] === 'qawl' || trim((string) ($line['short'] ?? '')) === '' ? [] : ((array) $line['moments'] ?: ['at']) as $m) {
            if (!self::fitsRow($line['type'], trim((string) $line['short']), $m)) {
                return true;
            }
        }
        foreach (['prayer', 'life'] as $k) {
            if (!self::fitsRow('moment', (string) ($line['name'][$k . 'Short'] ?? ''))) {
                return true;
            }
        }
        return false;
    }

    /** The old text becomes the text being corrected again. People keep theirs until it is approved. */
    public function restoreText(string $id, int $versionRowId, ?int $uid): void
    {
        $this->ed->rollback($id, $versionRowId, $uid);
        $this->state($id, ['edited' => 1], $uid);
        $this->forget();
    }

    /** «رجوع إلى النص السابق»: the old text becomes the current one, and reaches the phones when it may. @return bool published */
    public function goBack(string $id, int $versionRowId, ?int $uid): bool
    {
        $this->ed->rollback($id, $versionRowId, $uid);
        $this->state($id, ['edited' => 1], $uid);
        $this->forget();
        try {
            $this->publish($id, $uid);
            return true;
        } catch (ValidationError $e) {
            return false; // saved; the page says what it is waiting for
        }
    }

    /** @param array<string,mixed> $form @param array<string,mixed>|null $old @return array<string,mixed> */
    private function fromForm(?string $id, array $form, ?array $old, ?array $hadith = null): array
    {
        $clean = function (string $key) use ($form): string { return trim(TextNormalizer::normalize(is_scalar($form[$key] ?? null) ? (string) $form[$key] : '')); };
        $list = function (string $key, array $allowed) use ($form): array { return array_values(array_intersect($allowed, array_filter((array) ($form[$key] ?? []), 'is_string'))); };
        $d = $old ?? [
            'category' => '', 'content_type' => 'suggested_intention', 'title' => '', 'notification_title' => '', 'notification_short' => '', 'notification_expanded' => '',
            'full_post' => '', 'practical_action' => '', 'arabic_text' => '', 'meaning' => '', 'count' => 0, 'count_note' => '', 'narration_note' => '', 'events' => [], 'prayers' => [],
            'related_items' => [], 'sources' => [], 'extra' => [], 'review_state' => 'unreviewed', 'reviewer' => '', 'reviewed_at' => '', 'notes' => '',
        ];
        $line = $d['extra']['line'] ?? ($id !== null ? self::bundled()[$id]['extra']['line'] ?? null : null)
            ?? ['no' => 0, 'type' => 'niyyah', 'on' => true, 'moments' => [], 'prayers' => []];
        $before = $id !== null ? self::sacred(self::publicItem($id, $d)) : null;
        $type = $line['type'] === 'name' ? 'name' : (string) ($form['type'] ?? $line['type']);
        if (!isset(self::TYPES[$type]) || ($type === 'name') !== ($line['type'] === 'name')) {
            throw new ValidationError('اختر نوع السطر.');
        }
        foreach (['text', 'meaning', 'prayer', 'life', 'quote', 'short', 'prayer_short', 'life_short'] as $key) {
            if (preg_match('/[﴿﴾\x{06D6}-\x{06ED}]/u', $clean($key))) {
                throw new ValidationError('لا تكتب الآية بيدك. اختر السورة ورقم الآية، ويضعها النظام من نص المصحف في التطبيق.');
            }
        }
        $line['type'] = $type;
        $line['moments'] = $list('moments', array_keys(self::MOMENTS));
        $line['prayers'] = $list('prayers', array_keys(EditorialSchema::PRAYERS));
        if (count($line['prayers']) === 5) {
            $line['prayers'] = [];
        }
        $line['on'] = true;
        unset($line['why'], $line['label']);
        if ($type === 'moment') {
            $line['label'] = Validation::oneOf((string) ($form['label'] ?? ''), array_keys(self::LABELS), 'العنوان فوق السطر');
        }
        $posts = array_values(array_filter((array) ($form['posts'] ?? []), function ($v) { return is_string($v) && (bool) preg_match('/^[0-9a-f-]{36}$/', $v); }));
        unset($line['posts']);
        if ($posts) {
            $line['posts'] = array_slice($posts, 0, 20);
        }
        if (isset($form['_related'])) {
            $chosen = array_filter((array) ($form['related'] ?? []), 'is_string');
            $was = (array) $d['related_items'];
            $d['related_items'] = array_values(array_unique(array_merge(array_intersect($was, $chosen), $chosen)));
        }
        if ($type === 'name') {
            $d = $this->nameFromForm($d, $line, $form, $clean, $list);
        } elseif ($type === 'qawl') {
            $d = $this->quoteFromForm($d, $line, $clean, array_values(array_filter((array) ($form['links'] ?? []), function ($v) { return is_string($v) && (bool) preg_match('/^[a-z0-9_]{3,64}$/', $v); })));
        } else {
            $d = $this->textFromForm($d, $line, $form, $clean);
        }
        $d['category'] = $d['category'] !== '' ? $d['category'] : self::categoryFor($type, $line['moments']);
        $d['title'] = $clean('title') !== '' ? $clean('title') : ($d['title'] !== '' ? $d['title'] : mb_substr($d['extra']['line']['text'], 0, 80, 'UTF-8'));
        if (isset($form['full_post']) && $clean('full_post') !== TextNormalizer::normalize((string) $d['full_post'])) {
            $d['full_post'] = $clean('full_post');
        }
        if ($d['full_post'] === '') {
            $d['full_post'] = $d['extra']['line']['text'];
        }
        if (!in_array($type, ['name', 'qawl'], true)) {
            if ($hadith !== null) {
                $d = $this->withFetchedHadith($d, $hadith);
            }
            if ((int) ($form['surah'] ?? 0) > 0 && (($form['origin'] ?? '') === 'quran' || in_array('quran', array_column((array) $d['sources'], 'type'), true))) {
                $number = (int) strtr($clean('ayah'), array_combine(['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'], range(0, 9)));
                $d = $this->withAyah($d, (int) $form['surah'], $number, isset($form['from']) ? (int) $form['from'] : null, isset($form['to']) ? (int) $form['to'] : null);
            }
        }
        // The short text. A line that never had one gets no empty field, so that it stays exactly as it was.
        $was = $id !== null ? self::publicItem($id, $old ?? $d)['extra']['line'] : [];
        unset($d['extra']['line']['short']);
        $short = isset($form['short']) ? $clean('short') : (string) ($was['short'] ?? '');
        if ($type !== 'qawl' && ($short !== '' || isset($was['short']))) {
            $name = (string) ($d['extra']['name'] ?? $d['title']);
            if ($type === 'name' && $short !== '' && strpos($short, $name) !== 0) {
                throw new ValidationError('ابدأ النص المختصر بالاسم نفسه، مثل: الرزاق، كثير الرزق.');
            }
            $d['extra']['line']['short'] = Validation::text($short, 'النص المختصر', 0, 120);
        }
        // Always the same order of keys, so that an untouched line is never taken for a changed one.
        $d['extra']['line'] = array_replace(array_intersect_key(array_flip(['no', 'type', 'on', 'moments', 'prayers', 'label', 'why', 'name', 'quote', 'posts', 'text', 'short']), $d['extra']['line']), $d['extra']['line']);
        // The review comes from the approval of a signed-in person (Approvals), never from a name in a form, and it does not
        // outlive a change of the text it was made on.
        if ($before !== null && $before !== self::sacred(self::publicItem((string) $id, $d))) {
            $d['review_state'] = 'unreviewed';
            $d['reviewer'] = '';
            $d['reviewed_at'] = '';
        }
        return $d;
    }

    private function textFromForm(array $d, array $line, array $form, callable $clean): array
    {
        $text = $clean('text');
        if ($text === '') {
            throw new ValidationError('اكتب نص السطر.');
        }
        $same = $d['notification_expanded'] === $d['notification_short'] || $d['notification_expanded'] === '';
        $d['notification_short'] = Validation::text($text, 'نص السطر', 3, 200);
        if ($same) {
            $d['notification_expanded'] = $text;
        }
        $line['text'] = $text;
        $origin = Validation::oneOf((string) ($form['origin'] ?? ''), array_keys(self::ORIGINS), 'من أين هذا الكلام؟');
        $now = ['own' => $line['type'] === 'niyyah' ? 'suggested_intention' : 'practical_advice', 'hadith' => 'hadith', 'quran' => 'quran', 'scholar' => 'scholarly_explanation'][$origin];
        $was = self::origin(['contentType' => $d['content_type'], 'extra' => ['line' => $line]]);
        $d['content_type'] = $was === $origin && $d['content_type'] !== '' && $origin !== 'own' ? $d['content_type'] : $now;
        if ($origin === 'hadith') {
            $d['sources'] = self::withHadith((array) $d['sources'], $clean('book'), $clean('number'), $clean('grade'));
        }
        $d['extra']['line'] = $line;
        return $d;
    }

    /** What the last [save] could not do by itself, in plain words for the person; '' when there is nothing to say. */
    public function notice(): string
    {
        return $this->notice;
    }

    /** Replaces the one place where [old] stands in the post. Anything less certain changes nothing. */
    private static function replaceOnce(string $post, string $old, string $new): ?string
    {
        foreach (array_unique([$old, TextNormalizer::normalize($old)]) as $o) {
            if ($o !== '' && substr_count($post, $o) === 1) {
                return str_replace($o, $new, $post);
            }
        }
        return null;
    }

    /**
     * Another ayah for a line: it takes the place of the first ayah among the sources, and of the same quotation in the post. Its
     * words come from the Quran text. [from] and [to] are parts between stopping marks; null means the whole ayah.
     */
    private function withAyah(array $d, int $surah, int $ayah, ?int $from, ?int $to): array
    {
        $short = QuranText::line($surah, $ayah, $from ?? 0, $to ?? -1); // refuses what does not exist
        $parts = QuranText::parts($surah, $ayah);
        $first = $from ?? 0;
        $last = $to === null || $to < 0 ? count($parts) - 1 : $to;
        $whole = $first === 0 && $last === count($parts) - 1;
        $words = ($whole ? QuranText::ayah($surah, $ayah) : implode(' ', array_slice($parts, $first, $last - $first + 1))) . ($last === count($parts) - 1 ? " ﴿{$ayah}﴾" : '');
        $citation = 'سورة ' . QuranText::surahs()[$surah] . '، الآية ' . $ayah;
        $new = ['type' => 'quran', 'ref' => "$surah:$ayah", 'citation' => $citation, 'text' => $words, 'edition' => 'Tanzil Uthmani (bundled quran_uthmani.json)'];
        $at = array_search('quran', array_column(array_map(function ($s) { return ['type' => $s['type'] ?? '']; }, $d['sources']), 'type'), true);
        if ($at === false) {
            array_unshift($d['sources'], $new);
            if (strpos($d['full_post'], $short) === false) {
                $d['full_post'] = trim($d['full_post'] . "\n\n" . $short);
            }
            return $d;
        }
        $old = $d['sources'][$at];
        preg_match('/^(\d+):(\d+)(?:-(\d+))?$/', (string) ($old['ref'] ?? ''), $ref);
        $bare = function (string $s): string { return trim((string) preg_replace(['/﴿\d+﴾|[\x{06D6}-\x{06DB}]/u', '/\s+/u'], ['', ' '], $s)); };
        // The form sends the ayah that is already there, too. Of several ayat it names only the first.
        if ($ref && [(int) $ref[1], (int) $ref[2]] === [$surah, $ayah] && ($from === null || $bare((string) ($old['text'] ?? '')) === $bare($words) || ($whole && isset($ref[3])))) {
            return $d;
        }
        $d['sources'][$at] = $new;
        $quoted = [['﴿' . ($old['text'] ?? '') . '﴾ [' . ($old['citation'] ?? '') . ']', "﴿{$words}﴾ [$citation]"]];
        if ($ref && !isset($ref[3])) {
            $quoted[] = [QuranText::line((int) $ref[1], (int) $ref[2]), $short];
        }
        foreach ($quoted as [$was, $is]) {
            $post = self::replaceOnce($d['full_post'], $was, $is);
            if ($post !== null) {
                $d['full_post'] = $post;
                return $d;
            }
        }
        $this->notice = 'تغيّرت الآية في المصدر. أما المنشور فبقي كما هو، لأننا لم نجد فيه الآية القديمة بنصها. اضغط «عدّل» وراجع المنشور.';
        return $d;
    }

    /** A hadith with its words, narrator and address as the site gave them, in the place of the first hadith among the sources. */
    private function withFetchedHadith(array $d, array $h): array
    {
        $new = ['type' => 'hadith', 'collection' => $h['collection'], 'number' => (int) $h['number_text'], 'narrator' => $h['narrator'], 'citation' => "{$h['collection']} ({$h['number_text']})",
            'text' => $h['text'], 'url' => $h['link'], 'text_source' => 'hdith.com', 'grade' => $h['grade'], 'number_confirmed' => false];
        foreach ($d['sources'] as $i => $s) {
            if (($s['type'] ?? '') !== 'hadith') {
                continue;
            }
            if (($s['citation'] ?? '') === $new['citation'] && ($s['text'] ?? '') === '') {
                $d['sources'][$i] = $new; // the same hadith, now with its words
                return $d;
            }
            $d['sources'][$i] = $new;
            // Only a quotation that stands alone can be exchanged. One inside a sentence belongs to its narrator and to the words around it.
            $was = '«' . ($s['text'] ?? '') . '» [' . ($s['citation'] ?? '') . ']';
            $rows = explode("\n", $d['full_post']);
            $at = array_keys($rows, $was, true);
            if (count($at) === 1) {
                $rows[$at[0]] = "«{$new['text']}» [{$new['citation']}]";
                $d['full_post'] = implode("\n", $rows);
            } else {
                $this->notice = 'تغيّر الحديث في المصدر. أما المنشور فبقي كما هو. اضغط «عدّل» وراجع المنشور.';
            }
            return $d;
        }
        $d['sources'][] = $new;
        return $d;
    }

    /** Changes the first hadith source, or adds one. The number is kept as typed, without any claim about it. */
    private static function withHadith(array $sources, string $book, string $number, string $grade): array
    {
        $number = strtr($number, array_combine(['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'], range(0, 9)));
        if ($number !== '' && !ctype_digit($number)) {
            throw new ValidationError('اكتب رقم الحديث بالأرقام فقط.');
        }
        foreach ($sources as $i => $s) {
            if (($s['type'] ?? '') !== 'hadith') {
                continue;
            }
            if ($book === '' || $number === '') {
                return $sources; // the form left it alone
            }
            if ($s['citation'] !== "$book ($number)") {
                $sources[$i] = ['type' => 'hadith', 'collection' => $book, 'number' => (int) $number, 'citation' => "$book ($number)", 'number_confirmed' => false]
                    + ($grade !== '' ? ['grade' => $grade] : []) + array_intersect_key($s, ['narrator' => 1, 'text' => 1]);
            } elseif ($grade !== (string) ($s['grade'] ?? '')) {
                $sources[$i]['grade'] = $grade;
            }
            return $sources;
        }
        if ($book !== '' && $number !== '') {
            $sources[] = ['type' => 'hadith', 'collection' => $book, 'number' => (int) $number, 'citation' => "$book ($number)", 'number_confirmed' => false] + ($grade !== '' ? ['grade' => $grade] : []);
        }
        return $sources;
    }

    private function quoteFromForm(array $d, array $line, callable $clean, array $links): array
    {
        $words = $clean('quote');
        if ($words === '') {
            throw new ValidationError('اكتب القول كما هو في الكتاب.');
        }
        $old = $line['quote'] ?? ['by' => '', 'book' => '', 'page' => '', 'about' => ''];
        $q = ['by' => $clean('by'), 'book' => $clean('book'), 'page' => $clean('page'), 'about' => $clean('about'), 'links' => $links];
        $same = $words === TextNormalizer::normalize((string) ($d['extra']['quote'] ?? '')) && [$q['by'], $q['book'], $q['page'], $q['about']] === [$old['by'], $old['book'], $old['page'], $old['about']];
        $line['quote'] = $q;
        if (!$same) {
            $line['text'] = 'قال ' . ($q['by'] !== '' ? $q['by'] : '…') . ' عن ' . ($q['about'] !== '' ? $q['about'] : '…') . ': «' . $words . '»';
            $citation = $q['by'] . '، ' . $q['book'] . ' (' . $q['page'] . ')';
            $d['sources'] = [['type' => 'scholarly', 'author' => $q['by'], 'said_by' => $q['by'], 'book' => $q['book'], 'page' => $q['page'], 'citation' => $citation, 'text' => $words]];
            $d['full_post'] = 'قال ' . $q['by'] . ' عن ' . $q['about'] . ': «' . $words . '» [' . $q['book'] . '، ' . $q['page'] . ']';
            $d['extra']['quote'] = $words;
            $d['extra']['quote_by'] = $q['by'];
            $d['extra']['quote_line'] = $line['text'];
        }
        $d['content_type'] = 'scholarly_explanation';
        $d['notification_short'] = $d['notification_short'] !== '' ? $d['notification_short'] : mb_substr($line['text'], 0, 200, 'UTF-8');
        $d['extra']['line'] = $line;
        return $d;
    }

    private function nameFromForm(array $d, array $line, array $form, callable $clean, callable $list): array
    {
        $n = $line['name'] ?? ['meaning' => '', 'ayah' => '', 'life' => '', 'prayer' => ''];
        $meaning = $clean('meaning');
        if ($meaning === '') {
            throw new ValidationError('اكتب معنى الاسم.');
        }
        $name = (string) ($d['extra']['name'] ?? $d['title']);
        $surah = (int) ($form['surah'] ?? 0);
        if ($surah > 0) {
            $ayah = (int) strtr($clean('ayah'), array_combine(['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'], range(0, 9)));
            $verse = QuranText::line($surah, $ayah, (int) ($form['from'] ?? 0), (int) ($form['to'] ?? -1));
            // The stored line may be cut at words where the ayah has no stopping mark: it stays until another ayah is chosen.
            $was = QuranText::find((string) $n['ayah']);
            $n['ayah'] = $was !== null && [$was[0], $was[1]] === [$surah, $ayah] && !isset($form['from']) ? $n['ayah'] : $verse;
        }
        $n['meaning'] = $meaning;
        $n['prayer'] = $clean('prayer');
        $n['life'] = $clean('life');
        $shorts = ['prayerShort' => $n['prayerShort'] ?? null, 'lifeShort' => $n['lifeShort'] ?? null];
        unset($n['prayerMoments'], $n['prayerLabel'], $n['lifeMoments'], $n['prayerShort'], $n['lifeShort']);
        if ($n['prayer'] !== '') {
            $n['prayerMoments'] = $list('prayer_moments', array_keys(self::MOMENTS)) ?: ['at'];
            $n['prayerLabel'] = isset(self::LABELS[$form['prayer_label'] ?? '']) ? (string) $form['prayer_label'] : 'praying';
        }
        if ($n['life'] !== '') {
            $n['lifeMoments'] = $list('life_moments', array_keys(self::MOMENTS)) ?: ['after', 'morning'];
        }
        foreach (['prayer', 'life'] as $k) {
            $short = isset($form[$k . '_short']) ? $clean($k . '_short') : (string) $shorts[$k . 'Short'];
            if ($short !== '' || $shorts[$k . 'Short'] !== null) {
                $n[$k . 'Short'] = Validation::text($n[$k] !== '' ? $short : '', 'النص المختصر', 0, 120);
            }
        }
        $line['name'] = $n;
        $line['text'] = $name . ' — ' . $meaning;
        $d['extra']['line'] = $line;
        // The older apps read these fields.
        $d['extra']['name_line'] = $line['text'];
        $d['extra']['verse'] = $n['ayah'];
        $v = (array) ($d['extra']['variations'] ?? []) + ['', '', ''];
        ksort($v);
        $v[1] = $n['prayer'] !== '' ? $n['prayer'] : $v[1];
        $v[2] = $n['life'] !== '' ? $n['life'] : $v[2];
        $d['extra']['variations'] = array_values($v);
        return $d;
    }

    /** @param array<int,string> $moments */
    private static function categoryFor(string $type, array $moments): string
    {
        $m = $moments[0] ?? 'before';
        switch ($type) {
            case 'niyyah':
                return $m === 'after' ? 'after_prayer_intentions' : (in_array($m, ['morning', 'evening'], true) ? 'daily_intentions' : 'prayer_intentions');
            case 'dhikr':
                return ['morning' => 'morning_adhkar', 'evening' => 'evening_adhkar'][$m] ?? 'prayer_adhkar';
            case 'qawl':
                return 'dhikr_benefits';
            case 'moment':
                return ['after' => 'sunnah_prayers', 'evening' => 'night_prayer', 'morning' => 'general_posts'][$m] ?? 'prayer_preparation';
        }
        return 'prayer_benefits';
    }

    // ---- finding a line -------------------------------------------------------------------------

    /** Letters only: no marks, no hamza, no alif (the Quran text writes many of them above the line). */
    public static function skeleton(string $s): string
    {
        $s = EditorialSchema::fold(str_replace("\u{0670}", 'ا', $s));
        return (string) preg_replace('/\s+/u', ' ', str_replace(['ا', 'ء', '{', '}'], '', $s));
    }

    /** A few words as they were seen, or the number of the line. @return array<int,array<string,mixed>> best first */
    public function search(string $q): array
    {
        $digits = strtr($q, array_combine(['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'], range(0, 9)));
        if (preg_match('/^\s*(?:سطر|رقم|سطر رقم)?\s*(\d{1,6})\s*$/u', $digits, $m)) {
            $l = $this->byNumber((int) $m[1]);
            return $l === null ? [] : [$l];
        }
        $want = trim(self::skeleton($q));
        if ($want === '') {
            return [];
        }
        $words = explode(' ', $want);
        $exact = [];
        $loose = [];
        foreach ($this->all() as $l) {
            $texts = [];
            foreach (array_filter([$l['work'], $l['live']]) as $item) {
                $line = $item['extra']['line'];
                $texts[] = implode(' ', [self::text($line), $line['name']['prayer'] ?? '', $line['name']['life'] ?? '', $item['title']]);
            }
            $hay = ' ' . self::skeleton(implode(' ', $texts)) . ' ';
            if (strpos($hay, $want) !== false) {
                $exact[] = $l;
            } elseif (count($words) > 1 && !array_filter($words, function ($w) use ($hay) { return strpos($hay, $w) === false; })) {
                $loose[] = $l;
            }
        }
        $lineFirst = function ($a, $b) { return [$a['work']['extra']['line']['type'] === '', $a['no']] <=> [$b['work']['extra']['line']['type'] === '', $b['no']]; };
        usort($exact, $lineFirst);
        usort($loose, $lineFirst);
        return array_slice(array_merge($exact, $loose), 0, 60);
    }

    /** «الظهر · قبل الصلاة، عند الأذان» */
    public static function whenText(array $line): string
    {
        $moments = implode('، ', array_map(function ($m) { return self::MOMENTS[$m]; }, (array) $line['moments']));
        $inPrayer = array_intersect(['before', 'at', 'after'], (array) $line['moments']);
        $prayers = $line['prayers'] ? implode('، ', array_map(function ($p) { return EditorialSchema::PRAYERS[$p]; }, $line['prayers'])) : 'كل الصلوات';
        return $moments === '' ? 'لا يظهر في الإشعارات' : ($inPrayer ? $prayers . ' · ' : '') . $moments;
    }

    public static function ayahHasName(string $name, string $ayah): bool
    {
        $core = $name === 'الله' ? self::skeleton('لله') : self::skeleton((string) preg_replace('/^ال/u', '', $name));
        $core = (string) preg_replace('/وو/u', 'و', $core);
        $body = (string) preg_replace('/وو/u', 'و', self::skeleton((string) strstr($ayah, '﴾', true)));
        foreach (explode(' ', $body) as $word) {
            if ($core !== '' && strpos($word, $core) !== false) {
                return true;
            }
        }
        return false;
    }

    /**
     * The problems the dashboard finds by itself, on lines that are on.
     *
     * @return array<string,array{title:string,items:array<int,array{line:array<string,mixed>,why:string}>}>
     */
    public function problems(): array
    {
        $out = [
            'prayer' => ['title' => 'سطر يذكر صلاة غير صلاته', 'items' => []],
            'long' => ['title' => 'سطر أطول من مساحة الإشعار', 'items' => []],
            'twice' => ['title' => 'نص مكرر في سطرين', 'items' => []],
            'quote' => ['title' => 'قول بلا ارتباط أو بلا مصدر كامل', 'items' => []],
            'ayah' => ['title' => 'آية لا يرد فيها الاسم', 'items' => []],
            'hadith' => ['title' => 'حديث بلا مصدر', 'items' => []],
            'empty' => ['title' => 'وقت لم يبق له سطور كافية', 'items' => []],
            'short' => ['title' => 'سطر بلا نص مختصر', 'items' => []],
            'off' => ['title' => 'سطور موقوفة تنتظر قرارك', 'items' => []],
        ];
        $seen = [];
        $names = ['fajr' => '/(الفجر|الصبح)/u', 'dhuhr' => '/الظهر/u', 'asr' => '/العصر/u', 'maghrib' => '/المغرب/u', 'isha' => '/العشاء/u'];
        foreach ($this->lines() as $l) {
            $item = $l['on'] ? $l['live'] : $l['work'];
            $line = $item['extra']['line'];
            $add = function (string $kind, string $why) use (&$out, $l): void { $out[$kind]['items'][] = ['line' => $l, 'why' => $why]; };
            if (!$l['on']) {
                $why = $line['why'] ?? self::bundled()[$l['id']]['extra']['line']['why'] ?? '';
                if ($why !== '') {
                    $add('off', $why);
                }
                continue;
            }
            $text = self::text($line);
            foreach ($names as $p => $pattern) {
                if ($line['type'] !== 'name' && array_intersect(['before', 'at', 'after'], $line['moments']) && preg_match($pattern, (string) preg_replace('/[\x{064B}-\x{0652}]/u', '', $text)) && $line['prayers'] !== [] && !in_array($p, $line['prayers'], true)) {
                    $add('prayer', 'يذكر ' . EditorialSchema::PRAYERS[$p] . '، ويظهر في: ' . self::whenText($line));
                } elseif ($line['type'] !== 'name' && $line['prayers'] === [] && array_intersect(['before', 'at', 'after'], $line['moments']) && preg_match($pattern, (string) preg_replace('/[\x{064B}-\x{0652}]/u', '', $text))) {
                    $add('prayer', 'يذكر ' . EditorialSchema::PRAYERS[$p] . '، ويظهر في كل الصلوات');
                }
            }
            $rows = self::rows($text);
            if ($rows > self::mostRows($line['type'])) {
                $add('long', 'يأخذ ' . TemplateRenderer::digits($rows) . ' أسطر، والحد ' . TemplateRenderer::digits(self::mostRows($line['type'])) . '.');
            }
            if (self::tooLong($line)) {
                $add('short', 'نصه المختصر أطول من سطر واحد، فلا يظهر في الشكل «مختصر».');
            } elseif ($line['type'] !== 'qawl' && trim((string) ($line['short'] ?? '')) === '') {
                $add('short', 'يظهر في الشكل «كامل» فقط، حتى تكتب له نصًا مختصرًا كامل المعنى.');
            }
            $key = self::skeleton($text);
            if (isset($seen[$key])) {
                $add('twice', 'النص نفسه في سطر ' . TemplateRenderer::digits($seen[$key]) . '.');
            }
            $seen[$key] = $seen[$key] ?? $l['no'];
            if ($line['type'] === 'qawl' && self::missing($item)) {
                $add('quote', implode(' ', self::missing($item)));
            } elseif (self::origin($item) === 'hadith' && !self::hadithSource($item['sources'])) {
                $add('hadith', 'اكتب كتاب الحديث ورقمه.');
            }
            if ($line['type'] === 'name' && !self::ayahHasName($item['title'], (string) $line['name']['ayah'])) {
                $add('ayah', (string) $line['name']['ayah']);
            }
        }
        foreach (['before', 'at', 'after', 'morning', 'evening'] as $m) {
            foreach (in_array($m, ['morning', 'evening'], true) ? [''] : array_keys(EditorialSchema::PRAYERS) as $p) {
                foreach (['niyyah', 'faidah', 'name'] as $s) {
                    $n = count($this->candidates($s, $m, $p));
                    if ($n < 2) {
                        $out['empty']['items'][] = ['line' => null, 'why' => self::title($m, $p) . ': «' . self::SECTIONS[$s] . '» ' . ($n ? 'له سطر واحد فقط، فيتكرر كل يوم.' : 'ليس له أي سطر.')];
                    }
                }
                foreach ($this->shortCounts($m, $p) as $label => $n) {
                    if ($n < 2) {
                        $out['empty']['items'][] = ['line' => null, 'why' => self::title($m, $p) . '، في الشكل «مختصر»: «' . $label . '» ' . ($n ? 'له نص مختصر واحد فقط، فيتكرر كل يوم.' : 'ليس له أي نص مختصر.')];
                    }
                }
            }
        }
        return $out;
    }

    /** How many lines can fill each row of the short form at this moment. @return array<string,int> by the row's label */
    public function shortCounts(string $moment, string $prayer): array
    {
        $out = [self::rowLabel('niyyah') => 0, self::rowLabel('name') => 0, self::rowLabel('moment', $moment) => 0];
        foreach (['niyyah', 'name', 'faidah', 'moment'] as $s) {
            foreach ($this->candidates($s, $moment, $prayer) as $l) {
                $line = $l['live']['extra']['line'];
                if (self::short($line, $moment) !== '' && !($s === 'moment' && $prayer !== '' && ($line['label'] ?? 'today') === 'today')) {
                    $out[self::rowLabel($s, $moment)]++;
                }
            }
        }
        return $out;
    }

    // ---- the phones -----------------------------------------------------------------------------

    /** «أظهر للناس ما وافقت عليه فقط»: a filter while reading. It changes nothing that is stored. */
    public function limitTo(?callable $allow): void
    {
        $this->allow = $allow;
    }

    /** GET /api/v1/lines: only what differs from the lines bundled in the app. @return array<string,mixed> */
    public function payload(): array
    {
        $this->forget();
        $items = [];
        $off = [];
        $on = [];
        $bundled = self::bundled();
        foreach ($this->all() as $id => $l) {
            if ($l['live'] === null) {
                continue;
            }
            $live = $l['live'];
            if ($live !== ($bundled[$id] ?? null)) {
                $live['extra']['line']['no'] = $l['no'];
                $items[] = $live;
            }
            $seen = $l['on'] && ($this->allow === null || ($this->allow)((string) $id, $live));
            if ($live['extra']['line']['type'] !== '' && $seen !== !empty($live['extra']['line']['on'])) {
                if ($seen) {
                    $on[] = (string) $id;
                } else {
                    $off[] = (string) $id;
                }
            }
        }
        $out = ['items' => $items, 'off' => $off, 'on' => $on, 'layout' => (object) $this->layouts()];
        return ['schemaVersion' => 1, 'checksum' => hash('sha256', Editorial::json($out))] + $out;
    }

    // ---- the old pages --------------------------------------------------------------------------

    /**
     * Brings the texts of the two old pages (names and intentions the phones never read) into this book, once. An
     * intention becomes a line that is off; a name's older short meaning is kept in the notes of the same name.
     *
     * @return array<int,string> what was brought in
     */
    public function adoptOldPages(?int $uid): array
    {
        $done = [];
        $byName = [];
        foreach ($this->names() as $n) {
            $byName[self::skeleton($n['work']['title'])] = $n['id'];
        }
        $texts = [];
        foreach ($this->all() as $l) {
            $texts[self::skeleton($l['work']['notificationShort'])] = $l['id'];
        }
        foreach ($this->pdo->query("SELECT item_id, kind, data FROM editorial_items WHERE kind IN ('name', 'intention') ORDER BY item_id")->fetchAll() as $r) {
            $d = json_decode((string) $r['data'], true) ?: [];
            if ($r['kind'] === 'name') {
                $id = $byName[self::skeleton((string) $d['name'])] ?? null;
                $note = 'معنى مختصر من الصفحة السابقة: ' . $d['meaning'] . ' (' . ($d['quran_ref'] ?? '') . ')';
                $row = $id !== null ? $this->ed->row($id) : null;
                if ($row !== null && strpos((string) $row['data']['notes'], $note) === false) {
                    $this->ed->save($id, ['notes' => trim($row['data']['notes'] . "\n" . $note)] + $row['data'], $uid, (int) $row['version']);
                    $done[] = $r['item_id'];
                }
                continue;
            }
            $text = (string) $d['text'];
            $newId = 'old_' . $r['item_id'];
            if (isset($texts[self::skeleton($text)]) || $this->ed->row($newId) !== null) {
                continue;
            }
            $fasting = strpos($r['item_id'], 'fasting') !== false;
            $this->content->transaction(function () use ($newId, $text, $fasting, $uid): void {
                $no = max(self::FIRST_OWN_NUMBER, 1 + (int) $this->pdo->query('SELECT COALESCE(MAX(line_no), 0) FROM line_state FOR UPDATE')->fetchColumn());
                $line = ['no' => $no, 'type' => 'niyyah', 'on' => false, 'moments' => $fasting ? ['morning'] : ['before', 'at'], 'prayers' => [], 'text' => $text,
                    'why' => $fasting ? 'نية صيام من الصفحة السابقة. نوايا الصيام تصل مع تذكير الصيام من داخل التطبيق.' : 'نية من الصفحة السابقة، ولم تكن تصل إلى الهواتف. شغّلها إن أردت.'];
                $this->ed->create('worship', ['category' => $fasting ? 'daily_intentions' : 'prayer_intentions', 'content_type' => 'suggested_intention', 'title' => mb_substr($text, 0, 80, 'UTF-8'),
                    'notification_short' => $text, 'notification_expanded' => $text, 'full_post' => $text, 'extra' => ['line' => $line], 'review_state' => 'unreviewed'], $uid, 'editor', $newId);
                $this->state($newId, ['line_no' => $no], $uid);
            });
            $done[] = $r['item_id'];
        }
        $this->forget();
        return $done;
    }
}
