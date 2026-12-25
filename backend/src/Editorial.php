<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * Editorial catalog: templates, intentions, divine names and benefits.
 *
 * Lifecycle: DRAFT -> REVIEW -> PUBLISHED, ARCHIVED from any state, restore to DRAFT. The working copy
 * (`data`) and the public copy (`published_data`) are separate, so saving never changes what users see.
 * Every change writes a full version; rollback writes an old version again as a new one. Publication
 * advances the catalog revision. The public catalog only contains published items, and drops links to
 * anything that is not published (so an archived post never leaves a dead button in the app).
 */
final class Editorial
{
    public const SCHEMA_VERSION = 1;

    public const STATUSES = ['DRAFT' => 'مسودة', 'REVIEW' => 'بانتظار المراجعة', 'PUBLISHED' => 'منشور', 'ARCHIVED' => 'مؤرشف'];

    /** @var PDO */
    private $pdo;
    /** @var ContentService */
    private $content;

    public function __construct(PDO $pdo, ContentService $content)
    {
        $this->pdo = $pdo;
        $this->content = $content;
    }

    private function now(): string
    {
        return gmdate('Y-m-d H:i:s');
    }

    // ---- reading --------------------------------------------------------------------------------

    /** @return array<string,mixed>|null */
    public function row(string $id, bool $lock = false): ?array
    {
        $st = $this->pdo->prepare('SELECT * FROM editorial_items WHERE item_id = ?' . ($lock ? ' FOR UPDATE' : ''));
        $st->execute([$id]);
        $r = $st->fetch();
        if (!$r) {
            return null;
        }
        $r['data'] = json_decode((string) $r['data'], true) ?: [];
        $r['published_data'] = $r['published_data'] === null ? null : (json_decode((string) $r['published_data'], true) ?: []);
        $r['pending'] = $r['status'] === 'PUBLISHED' && $r['published_data'] !== $r['data'];
        return $r;
    }

    /**
     * @param array{q?:string,status?:string,occasion?:string,context?:string} $f
     * @return array{rows:array<int,array<string,mixed>>,total:int}
     */
    public function search(string $kind, array $f, int $page = 1, int $perPage = 25): array
    {
        $where = ['kind = ?'];
        $args = [$kind];
        $status = (string) ($f['status'] ?? '');
        if ($status !== '' && isset(self::STATUSES[$status])) {
            $where[] = 'status = ?';
            $args[] = $status;
        } elseif ($status === '') {
            $where[] = "status <> 'ARCHIVED'";
        }
        $q = trim((string) ($f['q'] ?? ''));
        if ($q !== '') {
            $where[] = 'search_text LIKE ?';
            $args[] = '%' . str_replace(['\\', '%', '_'], ['\\\\', '\\%', '\\_'], EditorialSchema::fold($q)) . '%';
        }
        foreach (['occasion', 'context', 'category'] as $k) {
            $v = (string) ($f[$k] ?? '');
            if ($v !== '' && preg_match('/^[a-z_]{2,24}$/', $v)) {
                // Stored in search_text as a token, e.g. "#occasion:prayer_before".
                $where[] = 'search_text LIKE ?';
                $args[] = '%#' . $k . ':' . $v . ' %';
            }
        }
        $sqlWhere = implode(' AND ', $where);
        $st = $this->pdo->prepare("SELECT COUNT(*) FROM editorial_items WHERE $sqlWhere");
        $st->execute($args);
        $total = (int) $st->fetchColumn();
        $perPage = max(1, min(100, $perPage));
        $offset = (max(1, $page) - 1) * $perPage;
        $st = $this->pdo->prepare("SELECT * FROM editorial_items WHERE $sqlWhere ORDER BY updated_at DESC, item_id LIMIT $perPage OFFSET $offset");
        $st->execute($args);
        $rows = [];
        foreach ($st->fetchAll() as $r) {
            $r['data'] = json_decode((string) $r['data'], true) ?: [];
            $r['published_data'] = $r['published_data'] === null ? null : (json_decode((string) $r['published_data'], true) ?: []);
            $r['pending'] = $r['status'] === 'PUBLISHED' && $r['published_data'] !== $r['data'];
            $rows[] = $r;
        }
        return ['rows' => $rows, 'total' => $total];
    }

    /** Every id matching [f] (for "apply to all matching results" bulk actions). @return array<int,string> */
    public function allIds(string $kind, array $f): array
    {
        $ids = [];
        for ($page = 1; ; $page++) {
            $res = $this->search($kind, $f, $page, 100);
            foreach ($res['rows'] as $r) {
                $ids[] = (string) $r['item_id'];
            }
            if (count($ids) >= $res['total'] || !$res['rows']) {
                return $ids;
            }
        }
    }

    /**
     * Renders a combo from working copies (drafts included) for the dashboard preview. Pools give their
     * first member; a linked slot takes the first related item of the right kind (a name for name_*).
     *
     * @param array<string,mixed> $data validated combo data
     * @return array{title:string,body:string,expanded:string,opens:array<int,string>}
     */
    public function previewCombo(array $data, string $prayer, int $minutes): array
    {
        $chosen = [];
        $values = ['prayer' => EditorialSchema::PRAYERS[$prayer] ?? '', 'minutes_phrase' => TemplateRenderer::minutesPhrase($minutes)];
        foreach ((array) $data['slots'] as $slot => $spec) {
            $row = null;
            if (isset($spec['fixed'])) {
                $row = $this->row((string) $spec['fixed']);
            } elseif (isset($spec['pool'])) {
                $pool = $this->row((string) $spec['pool']);
                $first = $pool !== null ? (string) (((array) $pool['data']['members'])[0] ?? '') : '';
                $row = $first !== '' ? $this->row($first) : null;
            } elseif (isset($spec['linked'], $chosen[$spec['linked']])) {
                $base = $chosen[$spec['linked']];
                if ($spec['via'] === 'self') {
                    $row = $base;
                } else {
                    foreach ((array) ($base['data']['related_items'] ?? []) as $rid) {
                        $cand = $this->row((string) $rid);
                        $wantName = strpos((string) $spec['field'], 'name_') === 0;
                        if ($cand !== null && $cand['kind'] === 'worship' && (!$wantName || ($cand['data']['category'] ?? '') === 'allah_names')) {
                            $row = $cand;
                            break;
                        }
                    }
                }
            }
            if ($row === null || $row['kind'] !== 'worship') {
                $values[$slot] = '';
                continue;
            }
            $chosen[$slot] = $row;
            $d = $row['data'];
            $variations = (array) ($d['extra']['variations'] ?? []);
            switch ($spec['field']) {
                case 'action':
                    $values[$slot] = (string) $d['practical_action'];
                    break;
                case 'name_prayer':
                    $values[$slot] = (string) ($variations[1] ?? $d['notification_short']);
                    break;
                case 'name_life':
                    $values[$slot] = (string) ($variations[2] ?? $d['notification_short']);
                    break;
                case 'name_line':
                    $values[$slot] = (string) ($d['extra']['name_line'] ?? $d['title'] . ' — ' . $d['notification_short']);
                    break;
                case 'verse':
                case 'quote_line':
                    $values[$slot] = (string) ($d['extra'][$spec['field']] ?? '');
                    break;
                default:
                    $values[$slot] = (string) $d['notification_short'];
            }
        }
        // A line whose slots are all empty is dropped together with its label, exactly as the app does.
        $fill = function (string $t) use ($values): string {
            $out = [];
            foreach (explode("\n", $t) as $line) {
                preg_match_all('/\{([a-z_]+)\}/', $line, $m);
                $filled = array_filter($m[1], function ($s) use ($values) { return trim($values[$s] ?? '') !== ''; });
                $line = trim((string) preg_replace_callback('/\{([a-z_]+)\}/', function ($x) use ($values) { return $values[$x[1]] ?? ''; }, $line));
                if ($line !== '' && (!$m[1] || $filled)) {
                    $out[] = $line;
                }
            }
            return implode("\n", $out);
        };
        return ['title' => $fill((string) $data['title']), 'body' => $fill((string) $data['body']), 'expanded' => $fill((string) $data['expanded']),
            'opens' => array_values(array_unique(array_map(function ($r) { return (string) $r['item_id']; }, $chosen)))];
    }

    /** @return array<int,array{item_id:string,title:string,status:string}> items of [kind] for pickers */
    public function options(string $kind): array
    {
        $st = $this->pdo->prepare("SELECT item_id, title, status FROM editorial_items WHERE kind = ? AND status <> 'ARCHIVED' ORDER BY title");
        $st->execute([$kind]);
        return $st->fetchAll();
    }

    /** @return array<string,array<string,int>> kind => status => count */
    public function counts(): array
    {
        $out = [];
        foreach (array_keys(EditorialSchema::KINDS) as $k) {
            $out[$k] = array_fill_keys(array_keys(self::STATUSES), 0);
            $out[$k]['pending'] = 0;
        }
        foreach ($this->pdo->query('SELECT kind, status, COUNT(*) n FROM editorial_items GROUP BY kind, status')->fetchAll() as $r) {
            if (isset($out[$r['kind']][$r['status']])) {
                $out[$r['kind']][$r['status']] = (int) $r['n'];
            }
        }
        foreach ($this->pdo->query("SELECT kind, COUNT(*) n FROM editorial_items WHERE status = 'PUBLISHED' AND published_data <> data GROUP BY kind")->fetchAll() as $r) {
            if (isset($out[$r['kind']])) {
                $out[$r['kind']]['pending'] = (int) $r['n'];
            }
        }
        return $out;
    }

    /** @return array<int,array<string,mixed>> newest first */
    public function history(string $id): array
    {
        $st = $this->pdo->prepare(
            'SELECT v.id, v.version, v.action, v.status, v.data, v.note, v.created_at, e.display_name AS editor
             FROM editorial_versions v LEFT JOIN editor_accounts e ON e.id = v.editor_id WHERE v.item_id = ? ORDER BY v.id DESC'
        );
        $st->execute([$id]);
        $rows = $st->fetchAll();
        foreach ($rows as &$r) {
            $r['data'] = json_decode((string) $r['data'], true) ?: [];
        }
        return $rows;
    }

    /** Items whose working copy links to the target. @return array<int,array<string,mixed>> */
    public function usage(string $targetType, string $targetId): array
    {
        $st = $this->pdo->prepare(
            'SELECT i.item_id, i.kind, i.title, i.status, l.role FROM editorial_links l JOIN editorial_items i ON i.item_id = l.item_id
             WHERE l.target_type = ? AND l.target_id = ? ORDER BY i.kind, i.title'
        );
        $st->execute([$targetType, $targetId]);
        return $st->fetchAll();
    }

    /** Other non-archived items of the same kind with the same normalised main text. */
    public function duplicates(string $kind, array $data, string $exceptId = ''): array
    {
        $st = $this->pdo->prepare("SELECT item_id, title, status FROM editorial_items WHERE kind = ? AND fingerprint = ? AND item_id <> ? AND status <> 'ARCHIVED'");
        $st->execute([$kind, EditorialSchema::fingerprint($kind, $data), $exceptId]);
        return $st->fetchAll();
    }

    /**
     * Links of [data] whose target does not exist or is not published. Shown as warnings on drafts and
     * blocking on publication.
     *
     * @return array<int,string> Arabic messages
     */
    public function missingReferences(string $kind, array $data): array
    {
        $out = [];
        foreach (EditorialSchema::links($kind, $data) as $l) {
            if (!empty($l['soft'])) {
                continue; // related content and pool members are filtered at publication time instead
            }
            $label = (string) EditorialSchema::fields($kind)[$this->fieldFor($kind, $l)]['label'];
            if ($l['type'] === 'item') {
                $t = $this->row($l['id']);
                if ($t === null || $t['kind'] !== $l['role']) {
                    $out[] = "«{$label}»: العنصر المرتبط غير موجود.";
                } elseif ($t['status'] !== 'PUBLISHED') {
                    $out[] = "«{$label}»: «" . $t['title'] . '» غير منشور.';
                }
            } elseif ($l['type'] === 'post') {
                $p = $this->content->postRow($l['id']);
                if ($p === null) {
                    $out[] = "«{$label}»: المنشور غير موجود.";
                } elseif ($p['status'] !== 'PUBLISHED' || ($p['expires_at'] !== null && $p['expires_at'] < $this->now())) {
                    $out[] = "«{$label}»: «" . $p['title'] . '» غير منشور حاليًا.';
                }
            } else {
                $h = $this->content->hadithRow($l['id']);
                if ($h === null) {
                    $out[] = "«{$label}»: الحديث غير موجود.";
                } elseif ($h['status'] !== 'PUBLISHED') {
                    $out[] = "«{$label}»: الحديث غير منشور.";
                }
            }
        }
        return $out;
    }

    private function fieldFor(string $kind, array $link): string
    {
        foreach (EditorialSchema::fields($kind) as $key => $f) {
            if ($link['type'] === 'item' && $f['type'] === 'item' && $f['ref'] === $link['role']) {
                return $key;
            }
            if ($link['type'] !== 'item' && $f['type'] === $link['type']) {
                return $key;
            }
        }
        return '';
    }

    /** Published items with a broken link (target archived, unpublished or deleted since). */
    public function brokenPublished(): array
    {
        $out = [];
        foreach ($this->pdo->query("SELECT item_id FROM editorial_items WHERE status = 'PUBLISHED'")->fetchAll(PDO::FETCH_COLUMN) as $id) {
            $r = $this->row((string) $id);
            $missing = $this->missingReferences($r['kind'], (array) $r['published_data']);
            if ($missing) {
                $out[] = ['item_id' => $r['item_id'], 'kind' => $r['kind'], 'title' => $r['title'], 'problems' => $missing];
            }
        }
        return $out;
    }

    // ---- writing --------------------------------------------------------------------------------

    /** @param array<string,mixed> $in */
    public function create(string $kind, array $in, ?int $uid, string $origin = 'editor', ?string $forcedId = null): string
    {
        if (!EditorialSchema::isKind($kind)) {
            throw new ValidationError('نوع غير معروف.');
        }
        $data = EditorialSchema::validate($kind, $in);
        $id = $forcedId ?? ($kind . '_' . bin2hex(random_bytes(6)));
        if (!preg_match('/^[a-z0-9_]{3,64}$/', $id)) {
            throw new ValidationError('تعذّر حفظ العنصر. أعد فتح الصفحة وحاول مرة أخرى.');
        }
        $this->content->transaction(function () use ($kind, $data, $uid, $origin, $id): void {
            $now = $this->now();
            $this->pdo->prepare(
                'INSERT INTO editorial_items (item_id, kind, status, title, data, version, fingerprint, search_text, origin, created_by, updated_by, created_at, updated_at)
                 VALUES (?, ?, \'DRAFT\', ?, ?, 1, ?, ?, ?, ?, ?, ?, ?)'
            )->execute([$id, $kind, EditorialSchema::title($kind, $data), self::json($data), EditorialSchema::fingerprint($kind, $data),
                self::searchText($kind, $data), $origin, $uid, $uid, $now, $now]);
            $this->reindexLinks($id, $kind, $data);
            $this->version($id, 1, $origin === 'bundled' ? 'import' : 'create', 'DRAFT', $data, $uid, null);
            $this->content->audit($uid, 'editorial.create', $kind, $id, EditorialSchema::title($kind, $data));
        });
        return $id;
    }

    /**
     * Saves the working copy. [expectedVersion] is the version the editor opened; a newer one means
     * someone else saved in between, and nothing is overwritten.
     *
     * @param array<string,mixed> $in
     */
    public function save(string $id, array $in, ?int $uid, int $expectedVersion): int
    {
        return $this->content->transaction(function () use ($id, $in, $uid, $expectedVersion): int {
            $r = $this->lockedRow($id);
            if ($r['status'] === 'ARCHIVED') {
                throw new ValidationError('العنصر مؤرشف. استعده أولًا ثم عدّله.');
            }
            if ((int) $r['version'] !== $expectedVersion) {
                throw new ValidationError('عدّل شخص آخر هذا العنصر بعد أن فتحته. افتحه من جديد لترى آخر نسخة، ثم أعد تعديلك.');
            }
            $data = EditorialSchema::validate($r['kind'], $in);
            if ($data === $r['data']) {
                return (int) $r['version'];
            }
            $v = (int) $r['version'] + 1;
            $this->write($r, $data, $v, $uid);
            $this->version($id, $v, 'save', $r['status'], $data, $uid, null);
            $this->content->audit($uid, 'editorial.save', $r['kind'], $id, 'v' . $v);
            return $v;
        });
    }

    public function submitForReview(string $id, ?int $uid): void
    {
        $this->content->transaction(function () use ($id, $uid): void {
            $r = $this->lockedRow($id);
            if ($r['status'] !== 'DRAFT') {
                throw new ValidationError('يمكن إرسال المسودات فقط إلى المراجعة.');
            }
            $this->setStatus($id, 'REVIEW');
            $this->version($id, (int) $r['version'], 'review', 'REVIEW', $r['data'], $uid, null);
            $this->content->audit($uid, 'editorial.review', $r['kind'], $id, null);
        });
    }

    /** Publishes the working copy. Callers check that the editor has publishing authority. */
    public function publish(string $id, ?int $uid): int
    {
        return $this->content->transaction(function () use ($id, $uid): int {
            $r = $this->lockedRow($id);
            if ($r['status'] === 'ARCHIVED') {
                throw new ValidationError('العنصر مؤرشف. استعده أولًا.');
            }
            $missing = $this->missingReferences($r['kind'], $r['data']);
            if ($missing) {
                throw new ValidationError('لا يمكن النشر قبل إصلاح الروابط: ' . implode(' ', $missing));
            }
            if ($r['kind'] === 'worship' && !self::isReviewed($r['data']) && !LineBook::isPlain(LineBook::publicItem($id, $r['data']))) {
                throw new ValidationError('لا يُنشر محتوى العبادة قبل مراجعة شرعية: اختر «راجعه مراجع شرعي مسمّى» واكتب اسم المراجع وتاريخ المراجعة.');
            }
            return $this->publishRow($r, $uid);
        });
    }

    /** A named scholar's review, with its date. */
    public static function isReviewed(array $data): bool
    {
        return ($data['review_state'] ?? '') === 'scholar_reviewed' && trim((string) ($data['reviewer'] ?? '')) !== '' && ($data['reviewed_at'] ?? '') !== '';
    }

    /** Publishes a notification line. LineBook::publish has checked what may go out and calls nothing else. */
    public function publishLine(string $id, ?int $uid): int
    {
        return $this->content->transaction(function () use ($id, $uid): int {
            return $this->publishRow($this->lockedRow($id), $uid);
        });
    }

    /** Writes a line in the history of an item without changing its text (a line switched on or off). */
    public function note(string $id, string $action, ?int $uid): void
    {
        $r = $this->row($id);
        if ($r !== null) {
            $this->version($id, (int) $r['version'], $action, $r['status'], $r['data'], $uid, null);
        }
    }

    /** Something the phones read changed without a new text: the order of the sections, a line switched off. */
    public function catalogChanged(): int
    {
        return $this->bumpCatalog();
    }

    private function publishRow(array $r, ?int $uid): int
    {
        $id = (string) $r['item_id'];
        if ($r['status'] === 'PUBLISHED' && !$r['pending']) {
            return $this->catalogRevision();
        }
        $this->pdo->prepare(
            "UPDATE editorial_items SET status = 'PUBLISHED', published_data = data, published_version = version, published_by = ?, published_at = ?, updated_at = ? WHERE item_id = ?"
        )->execute([$uid, $this->now(), $this->now(), $id]);
        $this->version($id, (int) $r['version'], 'publish', 'PUBLISHED', $r['data'], $uid, null);
        $this->content->audit($uid, 'editorial.publish', $r['kind'], $id, 'v' . $r['version']);
        return $this->bumpCatalog();
    }

    /** Back to draft: removed from the public catalog, working copy kept. */
    public function unpublish(string $id, ?int $uid): int
    {
        return $this->content->transaction(function () use ($id, $uid): int {
            $r = $this->lockedRow($id);
            if ($r['status'] !== 'PUBLISHED') {
                throw new ValidationError('العنصر غير منشور.');
            }
            $this->pdo->prepare("UPDATE editorial_items SET status = 'DRAFT', published_data = NULL, updated_at = ? WHERE item_id = ?")->execute([$this->now(), $id]);
            $this->version($id, (int) $r['version'], 'unpublish', 'DRAFT', $r['data'], $uid, null);
            $this->content->audit($uid, 'editorial.unpublish', $r['kind'], $id, null);
            return $this->bumpCatalog();
        });
    }

    public function archive(string $id, ?int $uid): void
    {
        $this->content->transaction(function () use ($id, $uid): void {
            $r = $this->lockedRow($id);
            if ($r['status'] === 'ARCHIVED') {
                return;
            }
            $this->pdo->prepare("UPDATE editorial_items SET status = 'ARCHIVED', published_data = NULL, updated_at = ? WHERE item_id = ?")->execute([$this->now(), $id]);
            $this->version($id, (int) $r['version'], 'archive', 'ARCHIVED', $r['data'], $uid, null);
            $this->content->audit($uid, 'editorial.archive', $r['kind'], $id, null);
            if ($r['status'] === 'PUBLISHED') {
                $this->bumpCatalog();
            }
        });
    }

    public function restore(string $id, ?int $uid): void
    {
        $this->content->transaction(function () use ($id, $uid): void {
            $r = $this->lockedRow($id);
            if ($r['status'] !== 'ARCHIVED') {
                throw new ValidationError('العنصر غير مؤرشف.');
            }
            $this->setStatus($id, 'DRAFT');
            $this->version($id, (int) $r['version'], 'restore', 'DRAFT', $r['data'], $uid, null);
            $this->content->audit($uid, 'editorial.restore', $r['kind'], $id, null);
        });
    }

    public function duplicate(string $id, ?int $uid): string
    {
        $r = $this->row($id);
        if ($r === null) {
            throw new ValidationError('العنصر غير موجود.');
        }
        $data = $r['data'];
        $tf = EditorialSchema::KINDS[$r['kind']]['titleField'];
        if ($r['kind'] === 'template') {
            $data[$tf] = mb_substr($data[$tf] . ' (نسخة)', 0, 120, 'UTF-8');
        }
        return $this->create($r['kind'], $data, $uid);
    }

    /** Writes an earlier version's content as a new working version (history stays intact). */
    public function rollback(string $id, int $versionRowId, ?int $uid): int
    {
        return $this->content->transaction(function () use ($id, $versionRowId, $uid): int {
            $r = $this->lockedRow($id);
            if ($r['status'] === 'ARCHIVED') {
                throw new ValidationError('العنصر مؤرشف. استعده أولًا.');
            }
            $st = $this->pdo->prepare('SELECT version, data FROM editorial_versions WHERE id = ? AND item_id = ?');
            $st->execute([$versionRowId, $id]);
            $old = $st->fetch();
            if (!$old) {
                throw new ValidationError('الإصدار غير موجود.');
            }
            // Re-validate: an old version must still satisfy today's rules.
            $data = EditorialSchema::validate($r['kind'], json_decode((string) $old['data'], true) ?: []);
            $v = (int) $r['version'] + 1;
            $this->write($r, $data, $v, $uid);
            $this->version($id, $v, 'rollback', $r['status'], $data, $uid, 'من الإصدار ' . $old['version']);
            $this->content->audit($uid, 'editorial.rollback', $r['kind'], $id, 'v' . $old['version'] . ' -> v' . $v);
            return $v;
        });
    }

    /**
     * Bulk publish / archive / review. Each item is its own transaction; failures are reported per item.
     *
     * @param array<int,string> $ids
     * @return array{done:array<int,string>,failed:array<string,string>}
     */
    public function bulk(string $action, array $ids, ?int $uid): array
    {
        $done = [];
        $failed = [];
        foreach (array_unique($ids) as $id) {
            try {
                if ($action === 'publish') {
                    $this->publish($id, $uid);
                } elseif ($action === 'archive') {
                    $this->archive($id, $uid);
                } elseif ($action === 'review') {
                    $this->submitForReview($id, $uid);
                } elseif ($action === 'unpublish') {
                    $this->unpublish($id, $uid);
                } else {
                    throw new ValidationError('إجراء غير معروف.');
                }
                $done[] = $id;
            } catch (ValidationError $e) {
                $failed[$id] = $e->getMessage();
            }
        }
        return ['done' => $done, 'failed' => $failed];
    }

    /**
     * Imports the app's bundled defaults once. Existing ids are never overwritten (an editor's change
     * wins), and an archived item is never revived. Imported items are published as they are already
     * shown in the app, so the import changes nothing users see.
     *
     * @param array<int,array{id:string,kind:string,data:array<string,mixed>}> $items
     * @return array{imported:array<int,string>,skipped:array<int,string>}
     */
    /**
     * Imports the app's bundled defaults once, as DRAFTS. Nothing is published here: religious text is
     * published only by an editor's explicit action. Existing ids (edited, published, archived) are never
     * touched, so an archived item is never revived.
     *
     * @param array<int,array{id:string,kind:string,data:array<string,mixed>}> $items
     * @return array{imported:array<int,string>,skipped:array<int,string>}
     */
    public function importBundled(array $items): array
    {
        $imported = [];
        $skipped = [];
        $order = ['name' => 0, 'benefit' => 1, 'intention' => 2, 'template' => 3];
        usort($items, function ($a, $b) use ($order) { return ($order[$a['kind']] ?? 9) <=> ($order[$b['kind']] ?? 9); });
        foreach ($items as $it) {
            if ($this->row($it['id']) !== null) {
                $skipped[] = $it['id'];
                continue;
            }
            $this->create($it['kind'], $it['data'], null, 'bundled', $it['id']);
            $imported[] = $it['id'];
        }
        return ['imported' => $imported, 'skipped' => $skipped];
    }

    /**
     * Returns bundled items that were auto-published and never edited (version 1, no editor) to DRAFT.
     * Their data and history are kept; nothing is deleted. With [dryRun] nothing is written.
     *
     * @return array<int,string> affected ids
     */
    public function unpublishUntouchedBundled(bool $dryRun): array
    {
        $ids = $this->pdo->query("SELECT item_id FROM editorial_items WHERE origin = 'bundled' AND status = 'PUBLISHED' AND version = 1 AND updated_by IS NULL ORDER BY item_id")->fetchAll(PDO::FETCH_COLUMN);
        if (!$dryRun) {
            foreach ($ids as $id) {
                $this->unpublish((string) $id, null);
            }
        }
        return array_map('strval', $ids);
    }

    // ---- public catalog -------------------------------------------------------------------------

    public function catalogRevision(): int
    {
        return (int) $this->pdo->query('SELECT revision FROM catalog_state WHERE id = 1')->fetchColumn();
    }

    /** @return array<string,mixed> the public snapshot: published items only, no internal fields */
    public function catalog(?string $today = null): array
    {
        $today = $today ?? gmdate('Y-m-d');
        $rows = $this->pdo->query("SELECT item_id, kind, published_version, published_data FROM editorial_items WHERE status = 'PUBLISHED' ORDER BY kind, item_id")->fetchAll();
        $published = [];
        foreach ($rows as $r) {
            $published[$r['item_id']] = ['kind' => $r['kind'], 'version' => (int) $r['published_version'], 'data' => json_decode((string) $r['published_data'], true) ?: []];
        }
        $postIds = [];
        $hadithIds = [];
        $out = ['templates' => [], 'intentions' => [], 'names' => [], 'benefits' => []];
        $plural = ['template' => 'templates', 'intention' => 'intentions', 'name' => 'names', 'benefit' => 'benefits'];
        foreach ($published as $id => $p) {
            if (!isset($plural[$p['kind']])) {
                continue; // the worship library has its own endpoint; this payload stays as older apps expect
            }
            $d = $p['data'];
            // Expired templates leave the payload a day late, so every time zone has passed the date.
            if (($d['active_until'] ?? '') !== '' && $d['active_until'] < gmdate('Y-m-d', strtotime($today . ' -1 day'))) {
                continue;
            }
            $o = ['id' => $id, 'version' => $p['version']];
            foreach (EditorialSchema::fields($p['kind']) as $key => $f) {
                if (isset($f['public']) && $f['public'] === false || $key === 'reviewer') {
                    continue;
                }
                $v = $d[$key] ?? ($f['type'] === 'multi' ? [] : '');
                if ($f['type'] === 'item') {
                    $v = isset($published[$v]) && $published[$v]['kind'] === $f['ref'] ? $v : '';
                } elseif ($f['type'] === 'post' && $v !== '') {
                    $postIds[$v] = true;
                } elseif ($f['type'] === 'hadith' && $v !== '') {
                    $hadithIds[$v] = true;
                }
                if ($key === 'aliases') {
                    $v = array_values(array_filter(array_map('trim', explode(',', str_replace('،', ',', (string) $v)))));
                }
                $o[self::camel($key)] = $v;
            }
            $out[$plural[$p['kind']]][] = $o;
        }
        // Only published, unexpired posts and published hadith are referenced; other links are cleared.
        $posts = [];
        if ($postIds) {
            $in = implode(',', array_fill(0, count($postIds), '?'));
            $st = $this->pdo->prepare("SELECT post_id, title, type, video_media_id, video_url FROM posts WHERE post_id IN ($in) AND status = 'PUBLISHED' AND (expires_at IS NULL OR expires_at > ?) ORDER BY post_id");
            $st->execute(array_merge(array_keys($postIds), [$this->now()]));
            foreach ($st->fetchAll() as $p) {
                $posts[$p['post_id']] = ['id' => $p['post_id'], 'title' => $p['title'], 'hasVideo' => $p['video_media_id'] !== null || ($p['video_url'] ?? '') !== ''];
            }
        }
        $hadith = [];
        if ($hadithIds) {
            $in = implode(',', array_fill(0, count($hadithIds), '?'));
            $st = $this->pdo->prepare("SELECT hadith_id, collection, number_text, text, grade FROM hadith WHERE hadith_id IN ($in) AND status = 'PUBLISHED' ORDER BY hadith_id");
            $st->execute(array_keys($hadithIds));
            foreach ($st->fetchAll() as $h) {
                $hadith[$h['hadith_id']] = ['id' => $h['hadith_id'], 'text' => $h['text'], 'collection' => $h['collection'], 'number' => (string) $h['number_text'], 'grade' => (string) $h['grade']];
            }
        }
        foreach ($out as $group => $list) {
            foreach ($list as $i => $o) {
                if (isset($o['postId']) && $o['postId'] !== '' && !isset($posts[$o['postId']])) {
                    $out[$group][$i]['postId'] = '';
                }
                if (isset($o['hadithId']) && $o['hadithId'] !== '' && !isset($hadith[$o['hadithId']])) {
                    $out[$group][$i]['hadithId'] = '';
                }
            }
        }
        $out['posts'] = array_values($posts);
        $out['hadith'] = array_values($hadith);
        $checksum = hash('sha256', self::json($out));
        return ['schemaVersion' => self::SCHEMA_VERSION, 'revision' => $this->catalogRevision(), 'checksum' => $checksum] + $out;
    }

    // ---- worship library (Phase 1) ----------------------------------------------------------------

    public const WORSHIP_SCHEMA_VERSION = 1;

    /**
     * GET /api/v1/catalog/worship: published worship items (each one passed a named scholar review),
     * pools reduced to their published members, and combos whose every reference is published.
     *
     * @return array<string,mixed>
     */
    public function worshipCatalog(): array
    {
        $rows = $this->pdo->query("SELECT item_id, kind, published_version, published_data FROM editorial_items WHERE status = 'PUBLISHED' AND kind IN ('worship', 'pool', 'combo') ORDER BY kind, item_id")->fetchAll();
        $items = [];
        $pools = [];
        $combos = [];
        foreach ($rows as $r) {
            $d = json_decode((string) $r['published_data'], true) ?: [];
            $o = ['id' => $r['item_id'], 'version' => (int) $r['published_version']];
            foreach (EditorialSchema::fields($r['kind']) as $key => $f) {
                if (isset($f['public']) && $f['public'] === false) {
                    continue;
                }
                $o[self::camel($key)] = $d[$key] ?? ($f['type'] === 'multi' || $f['type'] === 'items' || $f['type'] === 'json' ? [] : '');
            }
            if ($r['kind'] === 'worship') {
                // A line whose times alone were changed is published for the newer apps (/api/v1/lines) with the text
                // they already have; here only what a scholar reviewed, and plain intentions and advice.
                if (self::isReviewed($d) || LineBook::isPlain(LineBook::publicItem((string) $r['item_id'], $d))) {
                    $items[$r['item_id']] = $o;
                }
            } elseif ($r['kind'] === 'pool') {
                $pools[$r['item_id']] = $o;
            } else {
                $combos[$r['item_id']] = $o;
            }
        }
        foreach ($items as $id => $o) {
            $items[$id]['relatedItems'] = array_values(array_filter($o['relatedItems'], function ($x) use ($items) { return isset($items[$x]); }));
        }
        foreach ($pools as $id => $o) {
            $pools[$id]['members'] = array_values(array_filter($o['members'], function ($x) use ($items) { return isset($items[$x]); }));
            if (!$pools[$id]['members']) {
                unset($pools[$id]);
            }
        }
        foreach ($combos as $id => $o) {
            foreach ((array) $o['slots'] as $spec) {
                if ((isset($spec['fixed']) && !isset($items[$spec['fixed']])) || (isset($spec['pool']) && !isset($pools[$spec['pool']]))) {
                    unset($combos[$id]);
                    break;
                }
            }
        }
        $out = ['items' => array_values($items), 'pools' => array_values($pools), 'combos' => array_values($combos)];
        return ['schemaVersion' => self::WORSHIP_SCHEMA_VERSION, 'revision' => $this->catalogRevision(),
            'checksum' => hash('sha256', self::json($out))] + $out;
    }

    /**
     * Imports content/ar/import_package.json. Everything lands as DRAFT (origin "import"); nothing is
     * published. An existing item is updated as a new working-copy version only when its data changed,
     * so its published copy and its history are kept. With [dryRun] nothing is written.
     *
     * @param array<string,mixed> $package
     * @return array{create:array<int,string>,update:array<int,string>,unchanged:array<int,string>,kept:array<int,string>,errors:array<int,string>}
     */
    public function importWorship(array $package, bool $dryRun, ?int $uid): array
    {
        if (($package['schema'] ?? '') !== 'wadhakkir.worship_content' || (int) ($package['schema_version'] ?? 0) !== 1) {
            throw new ValidationError('ملف الاستيراد ليس حزمة محتوى العبادة (الإصدار 1).');
        }
        $todo = [];
        foreach ((array) ($package['records'] ?? []) as $r) {
            $todo[] = ['worship', (string) ($r['id'] ?? ''), self::worshipData($r)];
        }
        foreach ((array) ($package['pools'] ?? []) as $p) {
            $todo[] = ['pool', (string) ($p['id'] ?? ''), ['title' => $p['title'] ?? '', 'members' => $p['members'] ?? [],
                'rotation' => $p['rotation'] ?? 'no_repeat_until_exhausted', 'cooldown_days' => $p['cooldown_days'] ?? 3, 'notes' => $p['note'] ?? '']];
        }
        foreach ((array) ($package['templates'] ?? []) as $t) {
            $todo[] = ['combo', (string) ($t['id'] ?? ''), ['label' => $t['id'] ?? '', 'occasion' => $t['occasion'] ?? '', 'prayers' => $t['prayers'] ?? [],
                'mode' => ($t['kind'] ?? '') === 'editorial' ? 'editorial' : 'rotating', 'title' => $t['title'] ?? '', 'body' => $t['body'] ?? '',
                'expanded' => $t['expanded'] ?? '', 'slots' => self::comboSlots((array) ($t['slots'] ?? [])), 'weight' => $t['weight'] ?? 1, 'notes' => $t['note'] ?? '']];
        }
        $res = ['create' => [], 'update' => [], 'unchanged' => [], 'kept' => [], 'errors' => []];
        // A line that a person changed in the line editor belongs to that person now.
        $edited = array_flip($this->pdo->query('SELECT item_id FROM line_state WHERE edited = 1')->fetchAll(PDO::FETCH_COLUMN));
        foreach ($todo as [$kind, $id, $in]) {
            try {
                $data = EditorialSchema::validate($kind, $in);
                $existing = $this->row($id);
                if ($existing !== null && $existing['kind'] !== $kind) {
                    throw new ValidationError('يوجد عنصر من نوع آخر بالاسم الداخلي نفسه.');
                }
                if ($existing === null) {
                    $res['create'][] = $id;
                    if (!$dryRun) {
                        $this->create($kind, $data, $uid, 'import', $id);
                    }
                } elseif (self::json($existing['data']) === self::json($data)) {
                    $res['unchanged'][] = $id;
                } elseif (isset($edited[$id])) {
                    $res['kept'][] = $id;
                } else {
                    $res['update'][] = $id;
                    if (!$dryRun) {
                        // A reviewer's decision is never overwritten by an import.
                        foreach (['review_state', 'reviewer', 'reviewed_at'] as $k) {
                            if (isset($existing['data'][$k]) && $existing['data'][$k] !== '' && $existing['data'][$k] !== 'unreviewed') {
                                $data[$k] = $existing['data'][$k];
                            }
                        }
                        $this->save($id, $data, $uid, (int) $existing['version']);
                    }
                }
            } catch (ValidationError $e) {
                $res['errors'][] = $id . ': ' . $e->getMessage();
            }
        }
        if (!$dryRun) {
            $this->content->audit($uid, 'editorial.import_worship', 'worship', '', count($res['create']) . ' new, ' . count($res['update']) . ' updated');
        }
        return $res;
    }

    /** @param array<string,mixed> $r a content/ar record */
    private static function worshipData(array $r): array
    {
        $known = ['id', 'language', 'category', 'content_type', 'title', 'notification_title', 'notification_short',
            'notification_expanded', 'full_post', 'practical_action', 'arabic_text', 'meaning', 'count', 'count_note',
            'narration_note', 'eligible_notification_events', 'prayers', 'related_intentions', 'related_allah_names',
            'related_posts', 'related_prayer_stages', 'sources', 'authenticity', 'review_status', 'reviewer', 'reviewed_at', 'enabled'];
        $extra = array_diff_key($r, array_flip($known));
        $extra['related_prayer_stages'] = $r['related_prayer_stages'] ?? [];
        $extra['authenticity'] = $r['authenticity'] ?? '';
        $events = array_values(array_intersect((array) ($r['eligible_notification_events'] ?? []), array_keys(EditorialSchema::EVENTS)));
        return [
            'category' => $r['category'] ?? '', 'content_type' => $r['content_type'] ?? '', 'title' => $r['title'] ?? '',
            'notification_title' => $r['notification_title'] ?? '', 'notification_short' => $r['notification_short'] ?? '',
            'notification_expanded' => $r['notification_expanded'] ?? '', 'full_post' => $r['full_post'] ?? '',
            'practical_action' => $r['practical_action'] ?? '', 'arabic_text' => $r['arabic_text'] ?? '',
            'meaning' => $r['meaning'] ?? '', 'count' => (int) ($r['count'] ?? 0), 'count_note' => (string) ($r['count_note'] ?? ''),
            'narration_note' => $r['narration_note'] ?? '', 'events' => $events, 'prayers' => $r['prayers'] ?? [],
            'related_items' => array_values(array_unique(array_merge((array) ($r['related_intentions'] ?? []), (array) ($r['related_allah_names'] ?? []), (array) ($r['related_posts'] ?? [])))),
            'sources' => $r['sources'] ?? [], 'extra' => $extra,
            // Imports never carry an approval: a reviewer signs in the dashboard.
            'review_state' => 'unreviewed', 'reviewer' => '', 'reviewed_at' => '', 'notes' => '',
        ];
    }

    /** content/ar slot specs use "via": "related_allah_names"; the catalog links through related_items. */
    private static function comboSlots(array $slots): array
    {
        foreach ($slots as $k => $s) {
            if (isset($s['via']) && $s['via'] !== 'self') {
                $slots[$k]['via'] = 'related_items';
            }
        }
        return $slots;
    }

    // ---- preview --------------------------------------------------------------------------------

    /**
     * The texts a template produces, using the linked items' working copies (so a draft can be
     * previewed before publication).
     *
     * @param array<string,mixed> $data validated template data
     * @return array{title:string,body:string,expanded:string,cta:string,post:?array<string,string>}
     */
    public function previewTemplate(array $data, string $prayer, int $minutes, string $fastingDay = ''): array
    {
        $values = [
            'prayer' => EditorialSchema::PRAYERS[$prayer] ?? '',
            'minutes' => TemplateRenderer::digits($minutes),
            'minutes_phrase' => TemplateRenderer::minutesPhrase($minutes),
            'occasion' => EditorialSchema::FASTING_DAYS[$fastingDay] ?? '',
        ];
        $intention = $this->linked((string) ($data['intention_id'] ?? ''));
        $name = $this->linked((string) ($data['name_id'] ?? ''));
        $benefit = $this->linked((string) ($data['benefit_id'] ?? ''));
        if ($intention) {
            $values['intention'] = (string) $intention['text'];
        }
        if ($name) {
            $values['name'] = (string) $name['name'];
            $values['meaning'] = (string) $name['meaning'];
            $values['reference'] = (string) $name['quran_ref'];
        }
        if ($benefit) {
            $values['benefit'] = (string) $benefit['text'];
            if (!isset($values['reference']) || $values['reference'] === '') {
                $values['reference'] = (string) $benefit['reference'];
            }
        }
        $post = null;
        if (($data['post_id'] ?? '') !== '') {
            $p = $this->content->postRow((string) $data['post_id']);
            if ($p !== null) {
                $values['post_title'] = (string) $p['title'];
                $post = ['id' => (string) $p['post_id'], 'title' => (string) $p['title'], 'status' => (string) $p['status']];
            }
        }
        if (($data['hadith_id'] ?? '') !== '') {
            $h = $this->content->hadithRow((string) $data['hadith_id']);
            if ($h !== null) {
                $values['hadith'] = (string) $h['text'];
                if (!isset($values['reference']) || $values['reference'] === '') {
                    $values['reference'] = trim($h['collection'] . ' ' . $h['number_text']);
                }
            }
        }
        return [
            'title' => TemplateRenderer::render((string) ($data['title'] ?? ''), $values),
            'body' => TemplateRenderer::render((string) ($data['body'] ?? ''), $values),
            'expanded' => TemplateRenderer::render((string) ($data['expanded'] ?? ''), $values),
            'cta' => (string) ($data['cta'] ?? ''),
            'post' => $post,
        ];
    }

    /** @return array<string,mixed>|null working data of a linked item */
    private function linked(string $id): ?array
    {
        if ($id === '') {
            return null;
        }
        $r = $this->row($id);
        return $r === null || $r['status'] === 'ARCHIVED' ? null : $r['data'];
    }

    // ---- internals ------------------------------------------------------------------------------

    private function lockedRow(string $id): array
    {
        $r = $this->row($id, true);
        if ($r === null) {
            throw new ValidationError('العنصر غير موجود.');
        }
        return $r;
    }

    private function write(array $r, array $data, int $version, ?int $uid): void
    {
        $this->pdo->prepare(
            'UPDATE editorial_items SET data = ?, title = ?, version = ?, fingerprint = ?, search_text = ?, updated_by = ?, updated_at = ? WHERE item_id = ?'
        )->execute([self::json($data), EditorialSchema::title($r['kind'], $data), $version, EditorialSchema::fingerprint($r['kind'], $data),
            self::searchText($r['kind'], $data), $uid, $this->now(), $r['item_id']]);
        $this->reindexLinks($r['item_id'], $r['kind'], $data);
    }

    private function setStatus(string $id, string $status): void
    {
        $this->pdo->prepare('UPDATE editorial_items SET status = ?, updated_at = ? WHERE item_id = ?')->execute([$status, $this->now(), $id]);
    }

    private function version(string $id, int $version, string $action, string $status, array $data, ?int $uid, ?string $note): void
    {
        $this->pdo->prepare('INSERT INTO editorial_versions (item_id, version, action, status, data, editor_id, note, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)')
            ->execute([$id, $version, $action, $status, self::json($data), $uid, $note, $this->now()]);
    }

    private function reindexLinks(string $id, string $kind, array $data): void
    {
        $this->pdo->prepare('DELETE FROM editorial_links WHERE item_id = ?')->execute([$id]);
        // One statement for all the links of the item: an import writes hundreds of items.
        foreach (array_chunk(EditorialSchema::links($kind, $data), 200, true) as $links) {
            $values = [];
            foreach ($links as $i => $l) {
                array_push($values, $id, $l['role'], $l['type'], $l['id'], $i);
            }
            $this->pdo->prepare('INSERT IGNORE INTO editorial_links (item_id, role, target_type, target_id, sort_order) VALUES ' . implode(', ', array_fill(0, count($links), '(?, ?, ?, ?, ?)')))->execute($values);
        }
    }

    private function bumpCatalog(): int
    {
        $rev = (int) $this->pdo->query('SELECT revision FROM catalog_state WHERE id = 1 FOR UPDATE')->fetchColumn() + 1;
        $this->pdo->prepare('UPDATE catalog_state SET revision = ?, updated_at = ? WHERE id = 1')->execute([$rev, $this->now()]);
        return $rev;
    }

    private static function searchText(string $kind, array $data): string
    {
        $parts = [];
        $tokens = [];
        foreach (EditorialSchema::fields($kind) as $key => $f) {
            $v = $data[$key] ?? '';
            if (in_array($f['type'], ['text', 'textarea'], true)) {
                $parts[] = (string) $v;
            } elseif ($f['type'] === 'enum' && $v !== '') {
                $tokens[] = '#' . ($key === 'occasion' ? 'occasion' : $key) . ':' . $v . ' ';
            } elseif ($f['type'] === 'multi' && $key === 'contexts') {
                foreach ((array) $v as $c) {
                    $tokens[] = '#context:' . $c . ' ';
                }
            }
        }
        return EditorialSchema::fold(implode(' ', $parts)) . ' ' . implode('', $tokens);
    }

    private static function camel(string $key): string
    {
        return lcfirst(str_replace(' ', '', ucwords(str_replace('_', ' ', $key))));
    }

    /** @param mixed $v */
    public static function json($v): string
    {
        return (string) json_encode($v, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    }
}
