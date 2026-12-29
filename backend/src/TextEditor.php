<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * Correcting and adding texts for the pages of the reader. A correction is only kept: people get it when it is approved
 * (Approvals). An ayah is chosen from the Quran text, and the words of a hadith come from hdith.com; neither is ever taken from
 * what was typed. A field that the page did not send stays as it was.
 */
final class TextEditor
{
    public const KINDS = ['niyyah' => 'نية', 'faidah' => 'فائدة أو ذكر', 'dhikr' => 'ذكر وفائدته', 'moment' => 'سطر لهذا الوقت', 'post' => 'منشور', 'hadith' => 'حديث', 'qawl' => 'قول عالم'];
    public const HADITH_BOOKS = [1 => 'صحيح البخاري', 2 => 'صحيح مسلم'];
    private const SITE = 'https://hdith.com';

    /** @var PDO */
    private $pdo;
    /** @var TextBook */
    private $book;
    /** @var LineBook */
    private $lines;
    /** @var Editorial */
    private $ed;
    /** @var ContentService */
    private $content;
    /** @var DashboardState */
    private $state;
    /** @var callable(string):array{0:int,1:string} address => status and body; replaced in tests */
    private $fetch;
    /** @var MediaService|null */
    private $media;
    /** @var UploadService|null */
    private $uploads;

    public function __construct(PDO $pdo, TextBook $book, LineBook $lines, Editorial $ed, ContentService $content, ?callable $fetch = null, ?MediaService $media = null, ?UploadService $uploads = null)
    {
        $this->media = $media;
        $this->uploads = $uploads;
        $this->pdo = $pdo;
        $this->book = $book;
        $this->lines = $lines;
        $this->ed = $ed;
        $this->content = $content;
        $this->state = new DashboardState($pdo);
        $this->fetch = $fetch ?? [self::class, 'overHttps'];
    }

    // ---- the form -------------------------------------------------------------------------------

    /**
     * What can be corrected: `values` under the names [save] takes, and `fields` in the order of the page, each with
     * {name, label, type: text|area|choice|checks|ayah|hadith, options?, hint?}. `owner` names those under «خيارات أخرى».
     *
     * @return array{values:array<string,mixed>,fields:array<int,array<string,mixed>>,owner:array<int,string>,shown:bool,canHide:bool,version:int}
     */
    public function fields(string $type, string $id): array
    {
        $t = $this->mustGet($type, $id);
        $out = ['values' => [], 'fields' => [], 'owner' => [], 'shown' => $t['shown'], 'canHide' => Approvals::canHide($t), 'version' => (int) ($t['version'] ?? 0)];
        $f = function (string $name, string $label, string $kind, array $more = []): array { return ['name' => $name, 'label' => $label, 'type' => $kind] + $more; };
        if ($type === 'line') {
            $item = $this->lines->all()[$id]['work'];
            $line = $item['extra']['line'];
            $out['values'] = $this->lineValues($id, $item);
            if ($line['type'] === '') {
                $out['fields'] = [$f('title', 'العنوان', 'text'), $f('full_post', 'المنشور كاملًا', 'area')];
                return $out;
            }
            if ($line['type'] === 'name') {
                $out['fields'] = [$f('short', 'السطر المختصر', 'text', ['hint' => 'يبدأ بالاسم نفسه.']), $f('meaning', 'المعنى', 'area'), $f('ayah', 'الآية', 'ayah'),
                    $f('prayer', 'سطر الصلاة', 'area'), $f('prayer_short', 'سطر الصلاة، مختصرًا', 'text'), $f('life', 'سطر الحياة اليومية', 'area'), $f('life_short', 'سطر الحياة اليومية، مختصرًا', 'text')];
            } elseif ($line['type'] === 'qawl') {
                $out['fields'] = [$f('quote', 'القول كما هو في الكتاب', 'area'), $f('by', 'من قاله؟', 'text'), $f('book', 'الكتاب', 'text'), $f('page', 'الصفحة', 'text'), $f('about', 'عن ماذا يتكلم؟', 'text')];
            } else {
                $out['fields'] = [$f('text', 'السطر الكامل', 'area'), $f('short', 'السطر المختصر', 'text')];
                $evidence = $this->evidence($id, $item);
                if ($evidence === 'hadith') {
                    $out['fields'][] = $f('hadith', 'الحديث: الكتاب والرقم', 'hadith');
                } elseif ($evidence === 'quran') {
                    $out['fields'][] = $f('ayah', 'الآية', 'ayah');
                }
                if ($line['type'] === 'moment') {
                    $out['fields'][] = $f('label', 'العنوان فوق السطر', 'choice', ['options' => LineBook::LABELS]);
                    $out['owner'][] = 'label';
                }
            }
            array_push($out['fields'], $f('full_post', 'المنشور كاملًا', 'area'), $f('moments', 'متى يظهر؟', 'checks', ['options' => LineBook::MOMENTS]),
                $f('prayers', 'في أي صلاة؟', 'checks', ['options' => EditorialSchema::PRAYERS, 'hint' => 'إن لم تختر شيئًا ظهر في كل الصلوات.']), $f('title', 'العنوان', 'text'));
            $out['owner'][] = 'title';
        } elseif ($type === 'post') {
            $p = TextBook::postWork($this->content->postRow($id));
            foreach (['title', 'body', 'source', 'author', 'reference_text', 'grade'] as $k) {
                $out['values'][$k] = (string) $p[$k];
            }
            $out['fields'] = [$f('title', 'العنوان', 'text'), $f('body', 'المنشور كاملًا', 'area'), $f('source', 'المصدر', 'text'), $f('author', 'صاحب الكلام', 'text'), $f('reference_text', 'الموضع في المصدر', 'text'), $f('grade', 'الدرجة كما في المصدر', 'text')];
            $out['owner'] = ['author', 'reference_text', 'grade'];
        } elseif ($type === 'hadith') {
            $h = $this->content->hadithRow($id);
            $out['values'] = ['book' => (string) ($h['collection'] ?? ''), 'number' => (string) ($h['number_text'] ?? ''), 'explanation' => (string) ($h['explanation'] ?? '')];
            $out['fields'] = $h === null ? [] : [$f('hadith', 'الكتاب والرقم', 'hadith'), $f('explanation', 'شرحك للحديث', 'area')];
        } elseif ($t['nextVersionOnly']) {
            foreach ($t['parts'] as $p) {
                // Our own words can be written again. An ayah and the words of a hadith or a book cannot: that is what «فيه خطأ» is for.
                if ($p['kind'] === 'plain' && strpos($p['key'], 'dhikr_') !== 0 && strpos($p['key'], 'daily_') !== 0) {
                    $out['values'][$p['key']] = $p['text'];
                    $out['fields'][] = $f($p['key'], $p['label'], 'area');
                }
            }
        }
        return $out;
    }

    /** Whether a line stands on an ayah or a hadith that can be exchanged; also a line in our own words that names one first. @return string quran | hadith | '' */
    private function evidence(string $id, array $item): string
    {
        $origin = LineBook::origin($item);
        $first = (string) ($this->ed->row($id)['data']['sources'][0]['type'] ?? '');
        return in_array($origin, ['quran', 'hadith'], true) ? $origin : (in_array($first, ['quran', 'hadith'], true) ? $first : '');
    }

    /** @return array<string,mixed> the form of a line that nobody touched, under the names LineBook::save takes */
    private function lineValues(string $id, array $item): array
    {
        $line = $item['extra']['line'];
        $row = $this->ed->row($id);
        $d = $row['data'] ?? [];
        $v = ['type' => $line['type'], 'title' => $item['title'], 'full_post' => $item['fullPost'], 'short' => (string) ($line['short'] ?? ''),
            'moments' => (array) $line['moments'], 'prayers' => (array) $line['prayers'], 'posts' => (array) ($line['posts'] ?? []), 'text' => (string) $line['text']];
        if ($line['type'] === 'name') {
            $n = $line['name'] ?? [];
            $at = QuranText::find((string) ($n['ayah'] ?? ''));
            $v += ['meaning' => (string) ($n['meaning'] ?? ''), 'surah' => $at[0] ?? 0, 'ayah' => $at[1] ?? '', 'prayer' => (string) ($n['prayer'] ?? ''), 'life' => (string) ($n['life'] ?? ''),
                'prayer_short' => (string) ($n['prayerShort'] ?? ''), 'life_short' => (string) ($n['lifeShort'] ?? ''), 'prayer_moments' => (array) ($n['prayerMoments'] ?? []),
                'prayer_label' => (string) ($n['prayerLabel'] ?? 'praying'), 'life_moments' => (array) ($n['lifeMoments'] ?? [])];
        } elseif ($line['type'] === 'qawl') {
            $q = $line['quote'] ?? [];
            $v += ['quote' => (string) ($d['extra']['quote'] ?? ''), 'by' => (string) ($q['by'] ?? ''), 'book' => (string) ($q['book'] ?? ''), 'page' => (string) ($q['page'] ?? ''), 'about' => (string) ($q['about'] ?? ''), 'links' => (array) ($q['links'] ?? [])];
        } elseif ($line['type'] !== '') {
            $h = LineBook::hadithSource($item['sources']);
            $grade = '';
            foreach ($item['sources'] as $s) {
                $grade = $h !== null && strpos((string) ($s['citation'] ?? ''), $h[0]) === 0 ? (string) ($s['grade'] ?? '') : $grade;
            }
            $v += ['origin' => LineBook::origin($item), 'book' => $h[0] ?? '', 'number' => $h[1] ?? '', 'grade' => $grade];
            if ($line['type'] === 'moment') {
                $v['label'] = (string) ($line['label'] ?? 'today');
            }
        }
        return $v;
    }

    // ---- saving ---------------------------------------------------------------------------------

    /** @param array<string,mixed> $fields names of [fields]; what is missing stays @return array{type:string,id:string,notice:string} a notice says what the person must still look at */
    public function save(string $type, string $id, array $fields, int $account): array
    {
        $who = $this->person($account);
        $t = $this->mustGet($type, $id);
        if (!$t['editable'] && !$t['nextVersionOnly']) {
            throw new ValidationError('هذا الكلام ليس في اللوحة بعد، فلا يُعدّل من هنا. اكتب «فيه خطأ» ليصلحه صاحب التطبيق.');
        }
        $notice = '';
        $version = isset($fields['_version']) ? (int) $fields['_version'] : null;
        unset($fields['_version'], $fields['_csrf'], $fields['reviewer'], $fields['reviewed_at'], $fields['review_state']);
        if ($type === 'line') {
            $item = $this->lines->all()[$id]['work'];
            $values = $this->lineValues($id, $item);
            $new = array_intersect_key($fields, $values + ['from' => 1, 'to' => 1, 'surah' => 1, 'ayah' => 1, 'hadith_ok' => 1]);
            self::noTypedAyah((string) ($new['full_post'] ?? ''), $values['full_post']);
            if ($values['type'] === '') {
                $this->savePost($id, $new, $who, $version);
            } else {
                $hadith = null;
                if ($this->evidence($id, $item) === 'hadith' && isset($values['book']) && (string) ($new['book'] ?? '') !== '' && [(string) $new['book'], self::latin((string) ($new['number'] ?? ''))] !== [$values['book'], self::latin((string) $values['number'])]) {
                    $hadith = $this->fetched((string) $new['book'], self::latin((string) ($new['number'] ?? '')));
                    $new = self::hadithForLine($hadith, $new);
                }
                $this->lines->save($id, $new + $values, (int) $who['id'], $version ?? $this->lines->all()[$id]['version'], $hadith);
                $notice = $this->lines->notice();
            }
        } elseif ($type === 'post') {
            $this->savePostRow($id, $fields, $who);
        } elseif ($type === 'hadith') {
            $this->saveHadith($id, $fields, $who);
        } else {
            $allowed = $this->fields($type, $id)['values'];
            $clean = [];
            foreach (array_intersect_key($fields, $allowed) as $k => $v) {
                self::noTypedAyah((string) $v, (string) $allowed[$k]);
                $clean[$k] = Validation::text(TextNormalizer::normalize((string) $v), 'النص', 1, 20000);
            }
            $this->keepFirst($type, $id, $allowed);
            $this->keep($type, $id, 'save', $clean + $allowed, $who);
        }
        $this->book->forget();
        return ['type' => $type, 'id' => $id, 'notice' => $notice];
    }

    /** A long post of the library, which has no line. @param array<string,mixed> $new */
    private function savePost(string $id, array $new, array $who, ?int $version): void
    {
        $row = $this->ed->row($id);
        $d = $row['data'];
        foreach (['title' => 'title', 'full_post' => 'full_post'] as $from => $to) {
            if (isset($new[$from])) {
                $d[$to] = TextNormalizer::normalize(trim((string) $new[$from]));
            }
        }
        if ($d !== $row['data']) {
            $d = ['review_state' => 'unreviewed', 'reviewer' => '', 'reviewed_at' => ''] + $d;
            $this->ed->save($id, $d, (int) $who['id'], $version ?? (int) $row['version']);
            $this->pdo->prepare('INSERT INTO line_state (item_id, edited, updated_by, updated_at) VALUES (?, 1, ?, ?) ON DUPLICATE KEY UPDATE edited = 1, updated_by = VALUES(updated_by), updated_at = VALUES(updated_at)')
                ->execute([$id, $who['id'], gmdate('Y-m-d H:i:s')]);
        }
    }

    private const POST_FIELDS = ['title', 'body', 'source', 'author', 'reference_text', 'grade'];

    private function savePostRow(string $id, array $fields, array $who): void
    {
        $now = TextBook::postWork($this->content->postRow($id));
        $new = array_intersect_key($fields, array_flip(self::POST_FIELDS));
        self::noTypedAyah((string) ($new['body'] ?? ''), (string) $now['body']);
        $was = array_intersect_key($now, array_flip(self::POST_FIELDS));
        $this->content->transaction(function () use ($id, $new, $now, $was, $who): void {
            $this->keepFirst('post', $id, $was);
            $this->content->saveDraft($id, array_map(function ($v) { return is_scalar($v) ? (string) $v : ''; }, $new) + $now, (int) $who['id']);
            $this->keep('post', $id, 'save', $new + $was, $who);
        });
    }

    private function saveHadith(string $id, array $fields, array $who): void
    {
        $h = $this->content->hadithRow($id);
        $book = (string) ($fields['book'] ?? $h['collection']);
        $number = self::latin((string) ($fields['number'] ?? $h['number_text']));
        $new = $h;
        if ([$book, $number] !== [(string) $h['collection'], self::latin((string) $h['number_text'])]) {
            $new = $this->fetched($book, $number) + $h;
        }
        if (isset($fields['explanation'])) {
            self::noTypedAyah((string) $fields['explanation'], (string) $h['explanation']);
            $new['explanation'] = (string) $fields['explanation'];
        }
        $keep = array_flip(['collection', 'number_text', 'text', 'grade', 'narrator', 'explanation']);
        $this->content->transaction(function () use ($id, $h, $new, $keep, $who): void {
            $this->keepFirst('hadith', $id, array_intersect_key($h, $keep));
            $this->content->saveHadith($id, $new, (int) $who['id']);
            $this->keep('hadith', $id, 'save', array_intersect_key($new, $keep), $who);
            isset($new['link']) && $this->state->set(0, 'hadith_link:' . $id, $new['link']);
        });
    }

    /** A hadith as this server has just read it from the site. @return array<string,string> the columns of a hadith, and its link */
    private function fetched(string $book, string $number): array
    {
        $x = $this->hadith($book, $number);
        if (!$x['ok']) {
            throw new ValidationError($x['message']);
        }
        return ['collection' => $x['book'], 'number_text' => $x['number'], 'text' => $x['text'], 'grade' => 'صحيح', 'narrator' => $x['narrator'], 'link' => $x['link']];
    }

    /** @param array<string,string> $x a hadith of [fetched] @param array<string,mixed> $new */
    private static function hadithForLine(array $x, array $new): array
    {
        return ['book' => $x['collection'], 'number' => $x['number_text'], 'grade' => 'صحيح'] + $new;
    }

    // ---- earlier texts --------------------------------------------------------------------------

    /** Newest first, each in full. @return array<int,array{version:int,at:string,by:string,parts:array<int,array{label:string,text:string}>,current:bool}> */
    public function versions(string $type, string $id): array
    {
        $out = [];
        $seen = [];
        $push = function (int $v, string $at, string $by, array $parts) use (&$out, &$seen): void {
            $parts = array_values(array_filter($parts, function ($p) { return trim((string) $p['text']) !== ''; }));
            $key = json_encode($parts);
            if (!isset($seen[$key])) { // switching a text on or off also writes a row, with the same words
                $seen[$key] = true;
                $out[] = ['version' => $v, 'at' => $at, 'by' => $by, 'parts' => $parts, 'current' => !$out];
            }
        };
        if ($type === 'line') {
            foreach ($this->ed->history($id) as $h) {
                $item = LineBook::publicItem($id, $h['data']);
                $line = $item['extra']['line'];
                $n = $line['name'] ?? [];
                $push((int) $h['id'], (string) $h['created_at'], (string) $h['editor'], [
                    ['label' => 'السطر المختصر', 'text' => $line['short'] ?? ''], ['label' => 'السطر الكامل', 'text' => $line['type'] === '' ? '' : LineBook::text($line)],
                    ['label' => 'سطر الصلاة', 'text' => $n['prayer'] ?? ''], ['label' => 'سطر الحياة اليومية', 'text' => $n['life'] ?? ''],
                    ['label' => 'العنوان', 'text' => $item['title']], ['label' => 'المنشور كاملًا', 'text' => $item['fullPost']],
                    ['label' => 'المصادر', 'text' => implode("\n", array_map(function ($s) { return trim(($s['citation'] ?? '') . ' ' . ($s['grade'] ?? '')); }, $item['sources']))],
                ]);
            }
            return $out;
        }
        $labels = ['title' => 'العنوان', 'body' => 'المنشور كاملًا', 'source' => 'المصدر', 'author' => 'صاحب الكلام', 'reference_text' => 'الموضع في المصدر', 'grade' => 'الدرجة',
            'collection' => 'الكتاب', 'number_text' => 'الرقم', 'text' => 'النص', 'narrator' => 'الراوي', 'explanation' => 'الشرح'];
        if (!in_array($type, ['post', 'hadith'], true)) {
            $labels = array_column($this->fields($type, $id)['fields'], 'label', 'name') + $labels;
        }
        $st = $this->pdo->prepare('SELECT * FROM text_versions WHERE text_type = ? AND text_id = ? ORDER BY id DESC');
        $st->execute([$type, $id]);
        foreach ($st->fetchAll() as $v) {
            $parts = [];
            foreach ((array) json_decode((string) $v['data'], true) as $k => $text) {
                $parts[] = ['label' => $labels[$k] ?? '', 'text' => (string) $text];
            }
            $push((int) $v['id'], (string) $v['created_at'], (string) $v['account_name'], $parts);
        }
        return $out;
    }

    /** «ارجع إلى الكلام القديم» writes a new version; people get it after an approval. */
    public function restore(string $type, string $id, int $version, int $account): void
    {
        $who = $this->person($account);
        $this->mustGet($type, $id);
        if ($type === 'line') {
            $this->lines->restoreText($id, $version, (int) $who['id']);
            $this->book->forget();
            return;
        }
        $st = $this->pdo->prepare('SELECT data FROM text_versions WHERE id = ? AND text_type = ? AND text_id = ?');
        $st->execute([$version, $type, $id]);
        $old = json_decode((string) $st->fetchColumn(), true);
        if (!is_array($old)) {
            throw new ValidationError('هذا الكلام القديم لم يعد موجودًا.');
        }
        $this->content->transaction(function () use ($type, $id, $old, $who): void {
            if ($type === 'post') {
                $this->content->saveDraft($id, $old + TextBook::postWork($this->content->postRow($id)), (int) $who['id']);
            } elseif ($type === 'hadith') {
                $this->content->saveHadith($id, $old + $this->content->hadithRow($id), (int) $who['id']);
            }
            $this->keep($type, $id, 'restore', $old, $who);
        });
        $this->book->forget();
    }

    private function keepFirst(string $type, string $id, array $data): void
    {
        $st = $this->pdo->prepare('SELECT 1 FROM text_versions WHERE text_type = ? AND text_id = ? LIMIT 1');
        $st->execute([$type, $id]);
        if ($st->fetchColumn() === false) {
            $this->keep($type, $id, 'first', $data, ['id' => null, 'display_name' => '']);
        }
    }

    private function keep(string $type, string $id, string $action, array $data, array $who): void
    {
        $order = array_fill_keys(array_merge(self::POST_FIELDS, ['collection', 'number_text', 'text', 'grade', 'narrator', 'explanation']), null);
        $data = in_array($type, ['post', 'hadith'], true) ? array_merge(array_intersect_key($order, $data), $data) : $data;
        $this->pdo->prepare('INSERT INTO text_versions (text_type, text_id, action, data, account_id, account_name, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)')
            ->execute([$type, $id, $action, Editorial::json($data), $who['id'], $who['display_name'], gmdate('Y-m-d H:i:s')]);
    }

    /** Corrections of texts that are only inside the app, for its next version. @return array<int,array<string,mixed>> */
    public function proposals(): array
    {
        $out = [];
        foreach ($this->book->all() as $t) {
            if ($t['nextVersionOnly'] && $t['pending']) {
                $changes = array_values(array_filter($t['parts'], function ($p) { return $p['text'] !== $p['was']; }));
                $v = $this->versions($t['type'], $t['id'])[0] ?? ['by' => '', 'at' => ''];
                $out[] = ['text' => $t, 'changes' => $changes, 'by' => $v['by'], 'at' => $v['at']];
            }
        }
        return $out;
    }

    // ---- adding ---------------------------------------------------------------------------------

    /** The new text is not shown to anyone before it is approved. @param array<string,mixed> $fields @return array{type:string,id:string} */
    public function add(string $kind, array $fields, int $account): array
    {
        $who = $this->person($account);
        Validation::oneOf($kind, array_keys(self::KINDS), 'ماذا تضيف؟');
        unset($fields['reviewer'], $fields['reviewed_at'], $fields['review_state']);
        if ($kind === 'post') {
            self::noTypedAyah((string) ($fields['body'] ?? ''), '');
            $topic = (string) ($fields['topic_id'] ?? '');
            if ($topic === '' || $this->content->topicRow($topic) === null) {
                $topics = array_values(array_filter($this->content->topics(), function ($t) { return $t['topic_id'] !== ContentService::RAMADAN_TOPIC && $t['status'] !== 'ARCHIVED'; }));
                if (!$topics) {
                    throw new ValidationError('لا يوجد موضوع تُوضع فيه المنشورات بعد. اطلب من صاحب التطبيق أن يضيف موضوعًا أولًا.');
                }
                $topic = (string) $topics[0]['topic_id'];
            }
            // A video was uploaded piece by piece and named by its upload; a picture comes with the form (an entry of $_FILES).
            $upload = trim((string) ($fields['video_upload_id'] ?? ''));
            $video = $upload !== '' && $this->uploads !== null ? $this->uploads->readyMediaId($upload, (int) $who['id']) : null;
            $file = $fields['file'] ?? null;
            $picture = is_array($file) && (int) ($file['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_NO_FILE && $this->media !== null ? $this->media->upload($file, (int) $who['id']) : null;
            $in = $this->content->simplePostInput($topic, $fields, null, $video, false);
            foreach (['source', 'author', 'reference_text', 'grade'] as $k) {
                $in[$k] = (string) ($fields[$k] ?? '');
            }
            $id = $this->content->transaction(function () use ($in, $picture, $who): string {
                $id = $this->content->createPost($in, (int) $who['id']);
                if ($picture !== null) {
                    $this->content->addAttachment($id, $picture, [], (int) $who['id']);
                }
                return $id;
            });
            $this->book->forget();
            return ['type' => 'post', 'id' => $id];
        }
        if ($kind === 'hadith') {
            $x = $this->fetched((string) ($fields['book'] ?? ''), self::latin((string) ($fields['number'] ?? '')));
            foreach ($this->content->hadithList($x['collection']) as $h) {
                if ($h['status'] !== 'ARCHIVED' && self::latin((string) $h['number_text']) === $x['number_text']) {
                    throw new ValidationError('هذا الحديث موجود عندنا من قبل.');
                }
            }
            self::noTypedAyah((string) ($fields['explanation'] ?? ''), '');
            $id = $this->content->transaction(function () use ($x, $fields, $who): string {
                $id = $this->content->saveHadith(null, $x + ['explanation' => (string) ($fields['explanation'] ?? ''), 'source' => (string) ($fields['section'] ?? '')], (int) $who['id']);
                $this->state->set(0, 'hadith_link:' . $id, $x['link']);
                return $id;
            });
            $this->book->forget();
            return ['type' => 'hadith', 'id' => $id];
        }
        $hidden = isset($fields['shown']) && !$fields['shown'];
        $form = ['type' => $kind] + $fields + ['origin' => 'own', 'moments' => [], 'prayers' => []];
        $hadith = null;
        if ($kind !== 'qawl' && $form['origin'] === 'hadith') {
            $hadith = $this->fetched((string) ($form['book'] ?? ''), self::latin((string) ($form['number'] ?? '')));
            $form = self::hadithForLine($hadith, $form);
        }
        self::noTypedAyah((string) ($form['full_post'] ?? ''), '');
        $id = $this->lines->save(null, $form, (int) $who['id'], 0, $hadith);
        $this->state->set(0, 'start_hidden:' . $id, $hidden ? '1' : '0');
        $this->book->forget();
        return ['type' => 'line', 'id' => $id];
    }

    /** «عندنا كلام قريب من هذا»: at most three, the nearest first. @return array<int,array<string,mixed>> */
    public function similar(string $text, string $exceptType = '', string $exceptId = ''): array
    {
        $words = self::words($text);
        if (count($words) < 2) {
            return [];
        }
        $found = [];
        foreach ($this->book->all() as $t) {
            if ($t['type'] === $exceptType && $t['id'] === $exceptId) {
                continue;
            }
            $best = 0.0;
            foreach ($t['parts'] as $p) {
                if ($p['place'] === 'evidence') {
                    continue;
                }
                $other = self::words($p['text']);
                $both = count(array_intersect_key($words, $other));
                $best = max($best, $both / max(1, count($words + $other)), count($words) >= 5 && $both === count($words) ? 0.9 : 0);
            }
            if ($best >= 0.6) {
                $found[] = [$best, $t];
            }
        }
        usort($found, function ($a, $b) { return $b[0] <=> $a[0]; });
        return array_column(array_slice($found, 0, 3), 1);
    }

    /** @return array<string,int> */
    private static function words(string $text): array
    {
        return array_flip(array_filter(explode(' ', TextBook::fold($text)), function ($w) { return mb_strlen($w, 'UTF-8') > 1; }));
    }

    /** Whether a short line fits its row of the notification. @return array{fits:bool,words:int,message:string} */
    public function length(string $short, string $type = 'niyyah', string $moment = 'at'): array
    {
        $over = LineBook::letters(LineBook::rowLabel($type, $moment) . ': ' . $short) - LineBook::LETTERS;
        if ($over <= 0) {
            return ['fits' => true, 'words' => 0, 'message' => 'الطول مناسب للإشعار'];
        }
        $n = 0;
        $cut = 0;
        foreach (array_reverse(preg_split('/\s+/u', trim($short)) ?: []) as $w) {
            if ($cut >= $over) {
                break;
            }
            $cut += LineBook::letters($w) + 1;
            $n++;
        }
        $words = $n === 1 ? 'كلمة واحدة' : ($n === 2 ? 'كلمتين' : TemplateRenderer::digits($n) . ($n <= 10 ? ' كلمات' : ' كلمة'));
        return ['fits' => false, 'words' => $n, 'message' => 'أطول من اللازم بحوالي ' . $words];
    }

    // ---- hdith.com ------------------------------------------------------------------------------

    /**
     * The hadith under its well-known number. The site counts in its own way: its number is only accepted when its text shows
     * both numbers side by side, «5798 6021 -» in al-Bukhari and «2588 6689 -» in Muslim (as in HdithBooks of the app).
     *
     * @return array{ok:bool,message:string,book?:string,number?:string,text?:string,narrator?:string,link?:string}
     */
    public function hadith(string $book, string $number): array
    {
        $bookId = array_search($book, self::HADITH_BOOKS, true);
        $number = self::latin(trim($number));
        if ($bookId === false) {
            return ['ok' => false, 'message' => 'اختر صحيح البخاري أو صحيح مسلم.'];
        }
        if (!preg_match('/^[1-9]\d{0,4}$/', $number)) {
            return ['ok' => false, 'message' => 'اكتب رقم الحديث بالأرقام فقط.'];
        }
        $silent = ['ok' => false, 'message' => 'موقع الأحاديث لا يرد الآن. بقي ما كتبته كما هو. حاول بعد قليل.'];
        $list = $this->ask("/api/v1/hadiths/search?q=$number&book_id=$bookId&per_page=10&page=1");
        if ($list === null || !is_array($list['data'] ?? null)) {
            return $silent;
        }
        foreach (array_slice($list['data'], 0, 6) as $hit) {
            $d = $this->ask('/api/v1/hadiths/' . (int) ($hit['id'] ?? 0));
            if ($d === null || !is_array($d['data'] ?? null)) {
                return $silent;
            }
            $h = $d['data'];
            $site = (string) ($h['number'] ?? '');
            $text = (string) ($h['text'] ?? '');
            if ((int) ($h['book']['id'] ?? 0) !== $bookId || !ctype_digit($site)) {
                continue;
            }
            $sign = $bookId === 1 ? '/(?<!\d)' . $site . '\s+' . $number . '\s*[-–\/]\s*/u' : '/(?<!\d)' . $number . '\s+' . $site . '\s*[-–\/]\s*/u';
            if (!preg_match($sign, $text, $m, PREG_OFFSET_CAPTURE)) {
                continue;
            }
            if (!empty($h['truncated'])) {
                return ['ok' => false, 'message' => 'هذا الحديث طويل، ولم يصل من الموقع كاملًا. لا نضيف حديثًا ناقصًا.'];
            }
            // The heading of the chapter and the two numbers go; not one word of the hadith changes, only the space before a comma.
            $words = trim((string) preg_replace(['/\s+([،؛:.؟!])/u', '/\s+/u'], ['$1', ' '], substr($text, $m[0][1] + strlen($m[0][0]))));
            $chain = $h['chains'][0]['narrators'] ?? [];
            return ['ok' => true, 'message' => '', 'book' => $book, 'number' => $number, 'text' => $words, 'narrator' => (string) ($chain[0]['name'] ?? ''),
                'link' => self::SITE . '/encyclopedia/book/b-' . $bookId . '/h/' . (int) $h['id']];
        }
        return ['ok' => false, 'message' => 'لم نجد في ' . $book . ' حديثًا بهذا الرقم. راجع الرقم في كتابك.'];
    }

    /** @return array<string,mixed>|null null when the site does not answer as expected */
    private function ask(string $path): ?array
    {
        [$status, $body] = ($this->fetch)(self::SITE . $path);
        $v = $status === 200 ? json_decode($body, true) : null;
        return is_array($v) ? $v : null;
    }

    /** @return array{0:int,1:string} */
    private static function overHttps(string $address): array
    {
        $c = stream_context_create(['http' => ['timeout' => 12, 'ignore_errors' => true, 'follow_location' => 0, 'header' => "Accept: application/json\r\nUser-Agent: WaZaker\r\n"]]);
        $body = @file_get_contents($address, false, $c, 0, 2 * 1024 * 1024);
        preg_match('#\s(\d{3})\s#', $http_response_header[0] ?? '', $m);
        return [$body === false ? 0 : (int) ($m[1] ?? 0), (string) $body];
    }

    // ---- internals ------------------------------------------------------------------------------

    /** An ayah that was not in the text before must be word for word one of the Quran text. */
    private static function noTypedAyah(string $new, string $old): void
    {
        preg_match_all('/﴿([^﴾]*)﴾/u', $new, $m);
        foreach ($m[1] as $words) {
            if (strpos($old, $words) === false && !self::isAyah($words)) {
                throw new ValidationError('لا تكتب الآية بيدك. اختر السورة ورقم الآية، ويضعها النظام من نص المصحف في التطبيق.');
            }
        }
    }

    private static function isAyah(string $words): bool
    {
        static $all = null;
        if ($all === null) {
            $all = '';
            foreach (array_keys(QuranText::surahs()) as $s) {
                for ($n = 1; $n <= QuranText::count($s); $n++) {
                    $all .= ' ' . QuranText::ayah($s, $n) . ' |';
                }
            }
            $all = (string) preg_replace('/\s+/u', ' ', (string) preg_replace('/[\x{06D6}-\x{06DB}]/u', '', $all));
        }
        $w = trim((string) preg_replace('/\s+/u', ' ', (string) preg_replace('/[\x{06D6}-\x{06DB}]/u', '', $words)));
        return $w !== '' && strpos($all, ' ' . $w . ' ') !== false;
    }

    private static function latin(string $s): string
    {
        return strtr(trim($s), ['٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4', '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9']);
    }

    /** @return array<string,mixed> */
    private function mustGet(string $type, string $id): array
    {
        $t = $this->book->get($type, $id);
        if ($t === null) {
            throw new ValidationError('هذا الكلام لم يعد موجودًا.');
        }
        return $t;
    }

    /** @return array<string,mixed> */
    private function person(int $account): array
    {
        $st = $this->pdo->prepare('SELECT id, display_name, role, active FROM editor_accounts WHERE id = ?');
        $st->execute([$account]);
        $r = $st->fetch();
        if (!$r || !(int) $r['active']) {
            throw new ValidationError('هذا الحساب متوقف.');
        }
        return $r;
    }
}
