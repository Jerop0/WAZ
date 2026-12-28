<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * The content domain: topics, posts, revisions, reposts and the global change log.
 *
 * Invariants (enforced here, tested in tests/run.php):
 *  - post_id is a permanent UUID. Edits raise post_revision; they never create a new post.
 *  - Every visible change is one row of content_changes with a strictly increasing global revision,
 *    written in the SAME transaction as the data it describes, so a client that sees revision N can
 *    rely on everything up to N being complete (atomic publication).
 *  - A normal edit is NOT re-delivered to users. Only an explicit "notify" choice (or a repost)
 *    creates a repost event, which is the only thing that makes an already-delivered post deliverable.
 *  - Archiving writes a tombstone and keeps the row. Permanent deletion (ContentLifecycle) is a
 *    separate, explicit operation with its own tombstone and a deletion record.
 */
final class ContentService
{
    public const SCHEMA_VERSION = 1;

    /** @var PDO */
    private $pdo;
    /** @var string */
    private $publicUrl;

    public function __construct(PDO $pdo, string $publicUrl)
    {
        $this->pdo = $pdo;
        $this->publicUrl = rtrim($publicUrl, '/');
    }

    // ---- time and transactions ---------------------------------------------------------------

    public function worship(): WorshipLibrary
    {
        return new WorshipLibrary($this->pdo, $this);
    }

    private function now(): string
    {
        return gmdate('Y-m-d H:i:s');
    }

    public static function iso(?string $dt): ?string
    {
        if ($dt === null || $dt === '') {
            return null;
        }
        return gmdate('Y-m-d\TH:i:s\Z', (int) strtotime($dt . ' UTC'));
    }

    /**
     * @template T
     * @param callable():T $fn
     * @return T
     */
    public function transaction(callable $fn)
    {
        if ($this->pdo->inTransaction()) {
            return $fn();
        }
        $this->pdo->beginTransaction();
        try {
            $result = $fn();
            $this->pdo->commit();
            return $result;
        } catch (\Throwable $e) {
            if ($this->pdo->inTransaction()) {
                $this->pdo->rollBack();
            }
            throw $e;
        }
    }

    /** Allocate the next global revision. Must run inside a transaction (row lock serialises writers). */
    private function nextRevision(): int
    {
        $row = $this->pdo->query('SELECT revision FROM content_manifest WHERE id = 1 FOR UPDATE')->fetch();
        $next = (int) $row['revision'] + 1;
        $stmt = $this->pdo->prepare('UPDATE content_manifest SET revision = ?, updated_at = ? WHERE id = 1');
        $stmt->execute([$next, $this->now()]);
        return $next;
    }

    /**
     * Append one change to the global log. Must run inside a transaction. Public only for
     * ContentLifecycle, which writes its tombstones in the same transaction as the data it removes.
     *
     * @param array<string,mixed>|null $payload
     */
    public function recordChange(string $type, string $id, string $op, int $entityRevision, ?string $checksum, ?array $payload): int
    {
        $rev = $this->nextRevision();
        $stmt = $this->pdo->prepare(
            'INSERT INTO content_changes (revision, entity_type, entity_id, operation, entity_revision, checksum, payload, created_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([
            $rev, $type, $id, $op, $entityRevision, $checksum,
            $payload === null ? null : json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES),
            $this->now(),
        ]);
        return $rev;
    }

    public function audit(?int $editorId, string $action, ?string $type, ?string $id, ?string $details, ?string $ip = null): void
    {
        $stmt = $this->pdo->prepare(
            'INSERT INTO audit_logs (editor_id, action, entity_type, entity_id, details, ip, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)'
        );
        $stmt->execute([$editorId, $action, $type, $id, $details === null ? null : mb_substr($details, 0, 1000, 'UTF-8'), $ip, $this->now()]);
    }

    // ---- public read API ------------------------------------------------------------------------

    /** @return array{schemaVersion:int,revision:int,updatedAt:string} */
    public function manifest(): array
    {
        $row = $this->pdo->query('SELECT revision, updated_at FROM content_manifest WHERE id = 1')->fetch();
        return [
            'schemaVersion' => self::SCHEMA_VERSION,
            'revision' => (int) $row['revision'],
            'updatedAt' => (string) self::iso((string) $row['updated_at']),
        ];
    }

    /**
     * Changes strictly after $since, ascending. `revision` is the highest revision this response covers:
     * the last returned change, or the current manifest revision when nothing is pending.
     *
     * @return array<string,mixed>
     */
    public function changesSince(int $since, int $limit): array
    {
        $limit = max(1, min(500, $limit));
        $since = max(0, $since);
        $stmt = $this->pdo->prepare(
            'SELECT revision, entity_type, entity_id, operation, entity_revision, checksum, payload
             FROM content_changes WHERE revision > ? ORDER BY revision ASC LIMIT ' . ($limit + 1)
        );
        $stmt->execute([$since]);
        $rows = $stmt->fetchAll();
        $hasMore = count($rows) > $limit;
        if ($hasMore) {
            array_pop($rows);
        }
        $changes = [];
        foreach ($rows as $r) {
            $changes[] = [
                'revision' => (int) $r['revision'],
                'entityType' => $r['entity_type'],
                'entityId' => $r['entity_id'],
                'operation' => $r['operation'],
                'entityRevision' => (int) $r['entity_revision'],
                'checksum' => $r['checksum'],
                'payload' => $r['payload'] === null ? null : json_decode((string) $r['payload'], true),
            ];
        }
        $covered = $changes ? (int) end($changes)['revision'] : max($since, $this->manifest()['revision']);
        if (!$changes && $covered < $since) {
            $covered = $since;
        }
        return [
            'schemaVersion' => self::SCHEMA_VERSION,
            'since' => $since,
            'revision' => $covered,
            'hasMore' => $hasMore,
            'changes' => $changes,
        ];
    }

    /** @return array<string,mixed>|null null when unknown; ['archived'=>true] for a tombstoned post */
    public function publicPost(string $postId): ?array
    {
        $row = $this->postRow($postId);
        if ($row === null || (int) $row['post_revision'] === 0) {
            return null;
        }
        if ($row['status'] === 'ARCHIVED') {
            return ['archived' => true, 'postId' => $postId];
        }
        return ['payload' => $this->postPayload($row), 'checksum' => $row['checksum']];
    }

    // ---- topics ---------------------------------------------------------------------------------

    /** @param array<string,mixed> $in @return array<string,mixed> */
    public function saveTopic(array $in, ?int $editorId, bool $create): array
    {
        $rawId = trim((string) ($in['topic_id'] ?? ''));
        // The code is internal and permanent; editors may leave it empty and one is generated.
        $id = Validation::topicId($rawId === '' && $create ? 'topic_' . str_replace('-', '', Uuid::v4()) : $rawId);
        $title = Validation::text($in['title'] ?? '', 'عنوان الموضوع', 2, 200);
        $desc = Validation::optionalText($in['description'] ?? '', 'الوصف', 2000);
        $section = Validation::section($in['section'] ?? 'POSTS');
        $sort = (int) ($in['sort_order'] ?? 0);
        $now = $this->now();

        return $this->transaction(function () use ($id, $title, $desc, $section, $sort, $now, $editorId, $create) {
            $existing = $this->topicRow($id);
            if ($create) {
                if ($existing !== null) {
                    throw new ValidationError('يوجد موضوع بهذا الاسم من قبل. اختر اسمًا آخر.');
                }
                $stmt = $this->pdo->prepare(
                    'INSERT INTO topics (topic_id, section, title, description, current_version, status, sort_order, created_at, updated_at)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)'
                );
                $stmt->execute([$id, $section, $title, $desc, '1.0', 'DRAFT', $sort, $now, $now]);
                $this->audit($editorId, 'topic.create', 'topic', $id, $title);
            } else {
                if ($existing === null) {
                    throw new ValidationError('الموضوع غير موجود.');
                }
                $stmt = $this->pdo->prepare(
                    'UPDATE topics SET section = ?, title = ?, description = ?, sort_order = ?, updated_at = ? WHERE topic_id = ?'
                );
                $stmt->execute([$section, $title, $desc, $sort, $now, $id]);
                $this->audit($editorId, 'topic.update', 'topic', $id, $title);
            }
            return $this->topicRow($id) ?? [];
        });
    }

    /**
     * Publish a topic and its display version ("1.0" -> "1.1" -> "2.0"). The version is editorial and
     * independent of every post revision and of the global manifest revision.
     */
    public function publishTopic(string $topicId, ?string $version, ?int $editorId): int
    {
        return $this->transaction(function () use ($topicId, $version, $editorId): int {
            $topic = $this->topicRow($topicId, true);
            if ($topic === null) {
                throw new ValidationError('الموضوع غير موجود.');
            }
            $v = $version !== null && $version !== '' ? Validation::version($version) : (string) $topic['current_version'];
            $now = $this->now();
            $this->pdo->prepare('UPDATE topics SET status = ?, current_version = ?, updated_at = ? WHERE topic_id = ?')
                ->execute(['PUBLISHED', $v, $now, $topicId]);
            $topic = $this->topicRow($topicId) ?? $topic;
            $rev = $this->recordChange('topic', $topicId, 'upsert', 0, null, $this->topicPayload($topic));
            $this->audit($editorId, 'topic.publish', 'topic', $topicId, "version $v");
            return $rev;
        });
    }

    public function archiveTopic(string $topicId, ?int $editorId): int
    {
        return $this->transaction(function () use ($topicId, $editorId): int {
            if ($this->topicRow($topicId, true) === null) {
                throw new ValidationError('الموضوع غير موجود.');
            }
            $this->pdo->prepare('UPDATE topics SET status = ?, updated_at = ? WHERE topic_id = ?')
                ->execute(['ARCHIVED', $this->now(), $topicId]);
            $rev = $this->recordChange('topic', $topicId, 'tombstone', 0, null, null);
            $this->audit($editorId, 'topic.archive', 'topic', $topicId, null);
            return $rev;
        });
    }

    /** @return array<string,mixed>|null */
    public function topicRow(string $topicId, bool $lock = false): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM topics WHERE topic_id = ?' . ($lock ? ' FOR UPDATE' : ''));
        $stmt->execute([$topicId]);
        $row = $stmt->fetch();
        return $row === false ? null : $row;
    }

    /** @return array<int,array<string,mixed>> */
    public function topics(): array
    {
        return $this->pdo->query('SELECT * FROM topics ORDER BY sort_order, topic_id')->fetchAll();
    }

    /** @param array<string,mixed> $t @return array<string,mixed> */
    private function topicPayload(array $t): array
    {
        return [
            'topicId' => $t['topic_id'],
            'section' => $t['section'],
            'title' => $t['title'],
            'description' => $t['description'],
            'currentVersion' => $t['current_version'],
            'status' => $t['status'],
            'sortOrder' => (int) $t['sort_order'],
            'updatedAt' => self::iso((string) $t['updated_at']),
        ];
    }

    // ---- posts ----------------------------------------------------------------------------------

    /** @return array<string,mixed>|null */
    public function postRow(string $postId, bool $lock = false): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM posts WHERE post_id = ?' . ($lock ? ' FOR UPDATE' : ''));
        $stmt->execute([$postId]);
        $row = $stmt->fetch();
        return $row === false ? null : $row;
    }

    /** @return array<int,array<string,mixed>> */
    public function posts(?string $topicId = null, ?string $status = null): array
    {
        $sql = 'SELECT * FROM posts WHERE 1=1';
        $args = [];
        if ($topicId !== null && $topicId !== '') {
            $sql .= ' AND topic_id = ?';
            $args[] = $topicId;
        }
        if ($status !== null && $status !== '') {
            $sql .= ' AND status = ?';
            $args[] = $status;
        }
        $stmt = $this->pdo->prepare($sql . ' ORDER BY updated_at DESC LIMIT 500');
        $stmt->execute($args);
        return $stmt->fetchAll();
    }

    /**
     * Validate editable post fields. Returns a normalised array keyed by column name.
     *
     * @param array<string,mixed> $in @return array<string,mixed>
     */
    public function validatePostInput(array $in, bool $legacyImport = false): array
    {
        $topic = Validation::topicId((string) ($in['topic_id'] ?? ''));
        if ($this->topicRow($topic) === null) {
            throw new ValidationError('الموضوع غير موجود.');
        }
        $category = trim((string) ($in['category'] ?? ''));
        $thumb = $this->optionalMediaId($in['thumbnail_media_id'] ?? '', 'IMAGE', 'الصورة المصغّرة');
        $video = $this->optionalMediaId($in['video_media_id'] ?? '', 'VIDEO', 'الفيديو');
        // External video links are not content: only videos uploaded through the dashboard are allowed.
        // The one-off legacy import may keep a bundled post's old link as an internal note; it is
        // never published (see postPayload) and such a post needs an uploaded video or archiving.
        if (trim((string) ($in['video_url'] ?? '')) !== '' && !$legacyImport) {
            throw new ValidationError('روابط الفيديو الخارجية غير مسموحة؛ ارفع ملف الفيديو من لوحة المحتوى.');
        }
        $videoUrl = $legacyImport ? Validation::optionalUrl($in['video_url'] ?? '', 'رابط الفيديو') : null;
        $type = Validation::oneOf($in['type'] ?? 'ARTICLE', Validation::TYPES, 'النوع');
        $bodyMin = ($type === 'VIDEO' && ($video !== null || $videoUrl !== null)) ? 0 : 1;
        return [
            'topic_id' => $topic,
            'section' => Validation::section($in['section'] ?? 'POSTS'),
            'type' => $type,
            // Pasted markup (e.g. <br>) becomes plain text before validation; wording is unchanged.
            'title' => self::clean(Validation::text($in['title'] ?? '', 'العنوان', 2, 300), 'العنوان'),
            'body' => $bodyMin === 0 ? TextNormalizer::normalize(trim((string) ($in['body'] ?? ''))) : self::clean(Validation::text($in['body'] ?? '', 'النص', 1, 20000), 'النص'),
            'category' => $category === '' ? null : Validation::oneOf($category, Validation::CATEGORIES, 'التصنيف'),
            'language' => Validation::oneOf($in['language'] ?? 'ar', ['ar', 'en'], 'اللغة'),
            'source' => self::cleanOptional(Validation::optionalText($in['source'] ?? '', 'المصدر', 500)),
            'author' => self::cleanOptional(Validation::optionalText($in['author'] ?? '', 'المؤلف', 200)),
            'reference_text' => self::cleanOptional(Validation::optionalText($in['reference_text'] ?? '', 'المرجع', 500)),
            'grade' => self::cleanOptional(Validation::optionalText($in['grade'] ?? '', 'الدرجة', 200)),
            'thumbnail_media_id' => $thumb,
            'video_media_id' => $video,
            'video_url' => $videoUrl,
            'notification_eligible' => !empty($in['notification_eligible']) ? 1 : 0,
            'sort_order' => (int) ($in['sort_order'] ?? 0),
            'expires_at' => Validation::optionalDate($in['expires_at'] ?? '', 'تاريخ الانتهاء'),
        ];
    }

    private function optionalMediaId($v, string $kind, string $label): ?string
    {
        $v = trim((string) $v);
        if ($v === '') {
            return null;
        }
        if (!Uuid::isValid($v)) {
            throw new ValidationError("$label: الملف لم يعد موجودًا. ارفعه مرة أخرى.");
        }
        $stmt = $this->pdo->prepare('SELECT kind FROM media_assets WHERE media_id = ?');
        $stmt->execute([$v]);
        $row = $stmt->fetch();
        if ($row === false || $row['kind'] !== $kind) {
            throw new ValidationError("$label: الملف غير موجود أو نوعه غير مناسب.");
        }
        return $v;
    }

    /**
     * The editor's whole input is title, text and an optional uploaded video; everything else is
     * decided here. The topic comes from the page the editor started on (or the existing post), the
     * section from that topic, and any other stored field (sources, eligibility, order, expiry) of an
     * existing post is kept unchanged.
     *
     * @param array<string,mixed> $form title/body
     * @param array<string,mixed>|null $existing current row (pending draft already merged)
     * @return array<string,mixed> full input for createPost()/saveDraft()
     */
    /** The app reads the posts of this topic in «الاستعداد لرمضان» and nowhere else. */
    public const RAMADAN_TOPIC = 'ramadan_prep';

    /** Its id, creating and publishing the topic the first time a post is put there. */
    public function ramadanTopic(?int $editorId): string
    {
        if ($this->topicRow(self::RAMADAN_TOPIC) === null) {
            $this->saveTopic(['topic_id' => self::RAMADAN_TOPIC, 'title' => 'الاستعداد لرمضان', 'section' => 'POSTS', 'sort_order' => 90], $editorId, true);
        }
        if ($this->topicRow(self::RAMADAN_TOPIC)['status'] !== 'PUBLISHED') {
            $this->publishTopic(self::RAMADAN_TOPIC, null, $editorId);
        }
        return self::RAMADAN_TOPIC;
    }

    public function simplePostInput(string $topicId, array $form, ?array $existing, ?string $newVideoId, bool $removeVideo): array
    {
        $topic = $this->topicRow($existing !== null ? (string) $existing['topic_id'] : $topicId);
        if ($topic === null) {
            throw new ValidationError('الموضوع غير موجود.');
        }
        $base = $existing ?? [
            'category' => '', 'language' => 'ar', 'source' => '', 'author' => '', 'reference_text' => '', 'grade' => '',
            'thumbnail_media_id' => '', 'video_media_id' => '', 'notification_eligible' => 1, 'sort_order' => 0, 'expires_at' => '',
            'type' => 'ARTICLE',
        ];
        $video = (string) ($base['video_media_id'] ?? '');
        $thumb = (string) ($base['thumbnail_media_id'] ?? '');
        if ($removeVideo) {
            $video = '';
            $thumb = '';
        }
        if ($newVideoId !== null) {
            $video = $newVideoId;
            $stmt = $this->pdo->prepare('SELECT thumbnail_media_id FROM media_assets WHERE media_id = ?');
            $stmt->execute([$newVideoId]);
            $thumb = (string) ($stmt->fetchColumn() ?: '');
        }
        $type = (string) ($base['type'] ?? 'ARTICLE');
        if ($video !== '') {
            $type = 'VIDEO';
        } elseif ($type === 'VIDEO') {
            $type = 'ARTICLE';
        }
        return [
            'topic_id' => $topic['topic_id'],
            'section' => $topic['section'],
            'type' => $type,
            'title' => (string) ($form['title'] ?? ''),
            'body' => (string) ($form['body'] ?? ''),
            'category' => (string) ($base['category'] ?? ''),
            'language' => (string) ($base['language'] ?? 'ar'),
            'source' => (string) ($base['source'] ?? ''),
            'author' => (string) ($base['author'] ?? ''),
            'reference_text' => (string) ($base['reference_text'] ?? ''),
            'grade' => (string) ($base['grade'] ?? ''),
            'thumbnail_media_id' => $thumb,
            'video_media_id' => $video,
            // Every published post, whatever its topic, can enter the general notification rotation.
            // The editor has no switch for it, so an old stored 0 must never silently survive an edit.
            'notification_eligible' => 1,
            'sort_order' => (int) ($base['sort_order'] ?? 0),
            'expires_at' => (string) ($base['expires_at'] ?? ''),
        ];
    }

    /** @param array<string,mixed> $in */
    public function createPost(array $in, ?int $editorId, ?string $forcedId = null, ?int $legacyLocalId = null): string
    {
        $f = $this->validatePostInput($in, $legacyLocalId !== null);
        $id = $forcedId ?? Uuid::v4();
        $now = $this->now();
        if ($legacyLocalId !== null) {
            $f['legacy_local_id'] = $legacyLocalId;
        }
        $cols = array_keys($f);
        $sql = 'INSERT INTO posts (post_id, status, post_revision, created_by, created_at, updated_at, ' . implode(', ', $cols) . ')
                VALUES (?, ?, 0, ?, ?, ?, ' . implode(', ', array_fill(0, count($cols), '?')) . ')';
        $this->transaction(function () use ($sql, $id, $editorId, $now, $f) {
            $this->pdo->prepare($sql)->execute(array_merge([$id, 'DRAFT', $editorId, $now, $now], array_values($f)));
            $this->audit($editorId, 'post.create', 'post', $id, (string) $f['title']);
        });
        return $id;
    }

    /**
     * Save edits without publishing. A DRAFT row is edited in place; a PUBLISHED post keeps serving its
     * live text and stores the pending edit in draft_payload until publishPost().
     *
     * @param array<string,mixed> $in
     */
    public function saveDraft(string $postId, array $in, ?int $editorId): void
    {
        $f = $this->validatePostInput($in);
        $this->transaction(function () use ($postId, $f, $editorId) {
            $row = $this->postRow($postId, true);
            if ($row === null) {
                throw new ValidationError('المنشور غير موجود.');
            }
            if ($row['status'] === 'PUBLISHED') {
                $this->pdo->prepare('UPDATE posts SET draft_payload = ?, updated_at = ? WHERE post_id = ?')
                    ->execute([json_encode($f, JSON_UNESCAPED_UNICODE), $this->now(), $postId]);
            } else {
                $sets = implode(', ', array_map(function ($c) { return "$c = ?"; }, array_keys($f)));
                $this->pdo->prepare("UPDATE posts SET $sets, updated_at = ? WHERE post_id = ?")
                    ->execute(array_merge(array_values($f), [$this->now(), $postId]));
            }
            $this->audit($editorId, 'post.draft', 'post', $postId, (string) $f['title']);
        });
    }

    /**
     * Publish the current draft (or the current text) as the next post revision.
     *
     * @param bool $notify true = "notify users about this update": also records a repost event so the
     *                     edited post becomes deliverable again. Ignored for the first publication.
     * @return int global revision of the post change
     */
    public function publishPost(string $postId, ?int $editorId, string $summary = '', bool $notify = false): int
    {
        return $this->transaction(function () use ($postId, $editorId, $summary, $notify): int {
            $row = $this->postRow($postId, true);
            if ($row === null) {
                throw new ValidationError('المنشور غير موجود.');
            }
            if ($row['draft_payload'] !== null && $row['draft_payload'] !== '') {
                $draft = json_decode((string) $row['draft_payload'], true);
                if (!is_array($draft)) {
                    throw new ValidationError('المسودة تالفة.');
                }
                $f = $this->validatePostInput($draft);
                $sets = implode(', ', array_map(function ($c) { return "$c = ?"; }, array_keys($f)));
                $this->pdo->prepare("UPDATE posts SET $sets WHERE post_id = ?")->execute(array_merge(array_values($f), [$postId]));
                $row = $this->postRow($postId, true) ?? $row;
            } else {
                // Re-validate the stored row so an invalid draft can never be published.
                $this->validatePostInput($row, !empty($row['legacy_local_id']));
            }

            $previous = (int) $row['post_revision'];
            $revision = $previous + 1;
            $checksum = Checksum::post($postId, $revision, (string) $row['title'], (string) $row['body']);
            $now = $this->now();
            $this->pdo->prepare(
                'UPDATE posts SET status = ?, post_revision = ?, checksum = ?, draft_payload = NULL, updated_at = ?,
                 published_at = COALESCE(published_at, ?) WHERE post_id = ?'
            )->execute(['PUBLISHED', $revision, $checksum, $now, $now, $postId]);

            $this->pdo->prepare(
                'INSERT INTO content_revisions (post_id, editor_id, change_summary, previous_revision, current_revision, notify_users, title, body, created_at)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)'
            )->execute([$postId, $editorId, mb_substr($summary, 0, 500, 'UTF-8'), $previous, $revision, $notify ? 1 : 0, $row['title'], $row['body'], $now]);

            $fresh = $this->postRow($postId) ?? $row;
            $this->emitMedia($fresh);
            $changeRev = $this->recordChange('post', $postId, 'upsert', $revision, $checksum, $this->postPayload($fresh));

            if ($notify && $previous > 0) {
                $this->recordRepost($postId, 'update', $editorId);
            }
            $this->audit($editorId, $previous === 0 ? 'post.publish' : 'post.revise', 'post', $postId, "rev $revision" . ($notify ? ' notify' : ''));
            return $changeRev;
        });
    }

    public function archivePost(string $postId, ?int $editorId): int
    {
        return $this->transaction(function () use ($postId, $editorId): int {
            $row = $this->postRow($postId, true);
            if ($row === null) {
                throw new ValidationError('المنشور غير موجود.');
            }
            if ((int) $row['post_revision'] === 0) {
                $this->pdo->prepare("UPDATE scheduled_publications SET status = 'cancelled' WHERE post_id = ? AND status = 'pending'")->execute([$postId]);
                // Never published: nothing for clients to tombstone.
                $this->pdo->prepare('UPDATE posts SET status = ?, updated_at = ? WHERE post_id = ?')->execute(['ARCHIVED', $this->now(), $postId]);
                $this->audit($editorId, 'post.archive', 'post', $postId, 'unpublished draft');
                return 0;
            }
            $this->pdo->prepare('UPDATE posts SET status = ?, updated_at = ? WHERE post_id = ?')->execute(['ARCHIVED', $this->now(), $postId]);
            $this->pdo->prepare("UPDATE scheduled_publications SET status = 'cancelled' WHERE post_id = ? AND status = 'pending'")->execute([$postId]);
            $rev = $this->recordChange('post', $postId, 'tombstone', (int) $row['post_revision'], null, self::tombstonePayload($row, null));
            $this->audit($editorId, 'post.archive', 'post', $postId, null);
            return $rev;
        });
    }

    /**
     * Tombstone payload. A post adopted from the app's bundled content carries its legacy id, so a fresh
     * install (which seeds the bundled copy before syncing) can hide that copy too.
     *
     * @param array<string,mixed> $row @return array<string,mixed>|null
     */
    public static function tombstonePayload(array $row, ?string $reason): ?array
    {
        $p = [];
        if ($reason !== null) {
            $p['reason'] = $reason;
        }
        if (isset($row['legacy_local_id']) && $row['legacy_local_id'] !== null) {
            $p['legacyLocalId'] = (int) $row['legacy_local_id'];
        }
        return $p ?: null;
    }

    /** Validated text -> plain text (markup removed). Markup-only input is refused, not stored empty. */
    private static function clean(string $validated, string $label): string
    {
        $t = TextNormalizer::normalize($validated);
        if ($t === '') {
            throw new ValidationError("$label: النص فارغ بعد إزالة التنسيق.");
        }
        return $t;
    }

    private static function cleanOptional(?string $validated): ?string
    {
        $t = TextNormalizer::normalizeOrNull($validated);
        return $t === '' ? null : $t;
    }

    /**
     * One-time repair: make every PUBLISHED post notification-eligible. A post without a pending edit
     * is republished as its next revision (no repost, no re-notification) so installed apps receive the
     * new flag through the normal change feed; a post with a pending edit only gets the flag in that
     * edit, which ships when the editor publishes it. Idempotent: nothing left to do returns zeros.
     *
     * @return array{republished:string[],draftOnly:string[]}
     */
    public function enableNotificationsForAllPublished(?int $editorId): array
    {
        return $this->transaction(function () use ($editorId): array {
            $rows = $this->pdo->query(
                "SELECT post_id, draft_payload FROM posts WHERE status = 'PUBLISHED' AND notification_eligible = 0 ORDER BY post_id FOR UPDATE"
            )->fetchAll();
            $out = ['republished' => [], 'draftOnly' => []];
            foreach ($rows as $r) {
                $id = (string) $r['post_id'];
                $this->pdo->prepare('UPDATE posts SET notification_eligible = 1 WHERE post_id = ?')->execute([$id]);
                $draft = $r['draft_payload'] !== null && $r['draft_payload'] !== '' ? json_decode((string) $r['draft_payload'], true) : null;
                if (is_array($draft)) {
                    $draft['notification_eligible'] = 1;
                    $this->pdo->prepare('UPDATE posts SET draft_payload = ? WHERE post_id = ?')
                        ->execute([json_encode($draft, JSON_UNESCAPED_UNICODE), $id]);
                    $out['draftOnly'][] = $id;
                    continue;
                }
                $this->publishPost($id, $editorId, 'تفعيل الإشعارات', false);
                $out['republished'][] = $id;
            }
            return $out;
        });
    }

    /**
     * Publish a curated collection. Post ids derive from each item's stable key; an id that already
     * exists (published, edited, archived) or was permanently deleted is skipped, so the editor's later
     * decisions always win and a re-run never duplicates.
     *
     * @param array<int,array<string,mixed>> $items
     * @return array{published:string[],skipped:string[]}
     */
    public function publishCollection(array $items, ?int $editorId): array
    {
        $out = ['published' => [], 'skipped' => []];
        foreach ($items as $item) {
            $key = (string) ($item['key'] ?? '');
            if ($key === '') {
                throw new ValidationError('عنصر بلا مفتاح.');
            }
            $id = Uuid::fromName('wadhakkir-collection:' . $key);
            $deleted = $this->pdo->prepare("SELECT 1 FROM deletion_records WHERE entity_type = 'post' AND entity_id = ?");
            $deleted->execute([$id]);
            if ($this->postRow($id) !== null || $deleted->fetchColumn()) {
                $out['skipped'][] = $key;
                continue;
            }
            $topic = $this->topicRow((string) ($item['topic_id'] ?? ''));
            if ($topic === null) {
                throw new ValidationError('الموضوع غير موجود: ' . (string) ($item['topic_id'] ?? ''));
            }
            $this->transaction(function () use ($item, $topic, $id, $editorId): void {
                $this->createPost([
                    'topic_id' => $topic['topic_id'], 'section' => $topic['section'], 'type' => 'ARTICLE',
                    'title' => (string) $item['title'], 'body' => (string) $item['body'],
                    'category' => (string) ($item['category'] ?? ''), 'language' => 'ar',
                    'source' => (string) ($item['source'] ?? ''), 'author' => '',
                    'reference_text' => (string) ($item['reference_text'] ?? ''), 'grade' => (string) ($item['grade'] ?? ''),
                    'notification_eligible' => 1, 'sort_order' => (int) ($item['sort_order'] ?? 0),
                ], $editorId, $id);
                $this->publishPost($id, $editorId, 'نشر مجموعة', false);
            });
            $out['published'][] = $key;
        }
        return $out;
    }

    /** An explicit repost: a distinct event on the same stable post. */
    public function repost(string $postId, ?int $editorId): string
    {
        return $this->transaction(function () use ($postId, $editorId): string {
            $row = $this->postRow($postId, true);
            if ($row === null || $row['status'] !== 'PUBLISHED') {
                throw new ValidationError('يمكن إعادة نشر المنشورات المنشورة فقط.');
            }
            return $this->recordRepost($postId, 'repost', $editorId);
        });
    }

    private function recordRepost(string $postId, string $reason, ?int $editorId): string
    {
        $eventId = Uuid::v4();
        $now = $this->now();
        $rev = $this->recordChange('repost', $eventId, 'upsert', 1, null, [
            'eventId' => $eventId, 'postId' => $postId, 'reason' => $reason, 'createdAt' => self::iso($now),
        ]);
        $this->pdo->prepare(
            'INSERT INTO repost_events (event_id, post_id, reason, editor_id, change_revision, created_at) VALUES (?, ?, ?, ?, ?, ?)'
        )->execute([$eventId, $postId, $reason, $editorId, $rev, $now]);
        $this->audit($editorId, 'post.' . $reason, 'post', $postId, $eventId);
        return $eventId;
    }

    // ---- scheduling -----------------------------------------------------------------------------

    public function schedule(string $postId, string $publishAtUtc, bool $notify, ?int $editorId): int
    {
        if (strtotime($publishAtUtc . ' UTC') <= time()) {
            throw new ValidationError('وقت النشر المجدول يجب أن يكون في المستقبل.');
        }
        if ($this->postRow($postId) === null) {
            throw new ValidationError('المنشور غير موجود.');
        }
        $this->pdo->prepare(
            'INSERT INTO scheduled_publications (post_id, publish_at, status, notify, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?)'
        )->execute([$postId, $publishAtUtc, 'pending', $notify ? 1 : 0, $editorId, $this->now()]);
        $id = (int) $this->pdo->lastInsertId();
        $this->audit($editorId, 'post.schedule', 'post', $postId, $publishAtUtc);
        return $id;
    }

    /** [runScheduled] for web requests: skipped while another request is doing it, and never breaks the request itself. */
    public function runScheduledOnce(): int
    {
        try {
            $due = $this->pdo->prepare("SELECT 1 FROM scheduled_publications WHERE status = 'pending' AND publish_at <= ? LIMIT 1");
            $due->execute([$this->now()]);
            $lock = "CONCAT(DATABASE(), '.schedule')";
            if ($due->fetchColumn() === false || (int) $this->pdo->query("SELECT GET_LOCK($lock, 0)")->fetchColumn() !== 1) {
                return 0;
            }
            try {
                return $this->runScheduled();
            } finally {
                $this->pdo->query("SELECT RELEASE_LOCK($lock)")->fetchColumn();
            }
        } catch (\Throwable $e) {
            error_log('scheduled run failed: ' . get_class($e));
            return 0;
        }
    }

    /** Publish everything that is due. Each post is its own transaction; one failure never blocks the rest. */
    public function runScheduled(): int
    {
        $stmt = $this->pdo->prepare("SELECT id, post_id, notify FROM scheduled_publications WHERE status = 'pending' AND publish_at <= ? ORDER BY publish_at, id");
        $stmt->execute([$this->now()]);
        $done = 0;
        foreach ($stmt->fetchAll() as $job) {
            try {
                $this->publishPost((string) $job['post_id'], null, 'نشر مجدول', (bool) $job['notify']);
                $status = 'done';
                $done++;
            } catch (\Throwable $e) {
                error_log('scheduled publication failed: ' . get_class($e));
                $status = 'failed';
            }
            $this->pdo->prepare('UPDATE scheduled_publications SET status = ?, done_at = ? WHERE id = ?')->execute([$status, $this->now(), $job['id']]);
        }
        return $done;
    }

    // ---- payloads and media ---------------------------------------------------------------------

    /** @return array<string,mixed>|null */
    public function mediaRow(string $mediaId): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM media_assets WHERE media_id = ?');
        $stmt->execute([$mediaId]);
        $row = $stmt->fetch();
        return $row === false ? null : $row;
    }

    public function mediaUrl(string $mediaId): string
    {
        return $this->publicUrl . '/api/v1/media/' . $mediaId;
    }

    /** @param array<string,mixed> $p @return array<string,mixed> */
    public function postPayload(array $p): array
    {
        $thumb = $p['thumbnail_media_id'] ? $this->mediaRow((string) $p['thumbnail_media_id']) : null;
        $video = $p['video_media_id'] ? $this->mediaRow((string) $p['video_media_id']) : null;
        return [
            'postId' => $p['post_id'],
            'topicId' => $p['topic_id'],
            'section' => $p['section'],
            'type' => $p['type'],
            'title' => $p['title'],
            'body' => $p['body'],
            'category' => $p['category'],
            'language' => $p['language'],
            'source' => $p['source'],
            'author' => $p['author'],
            'reference' => $p['reference_text'],
            'grade' => $p['grade'],
            'thumbnailUrl' => $thumb ? $this->mediaUrl((string) $thumb['media_id']) : null,
            // Only an uploaded video is ever published; legacy external links stay internal.
            'videoUrl' => $video ? $this->mediaUrl((string) $video['media_id']) : null,
            'videoSha256' => $video ? $video['sha256'] : null,
            'videoSizeBytes' => $video ? (int) $video['size_bytes'] : null,
            'notificationEligible' => (bool) $p['notification_eligible'],
            'publishedAt' => self::iso($p['published_at'] ?? null),
            'expiresAt' => self::iso($p['expires_at'] ?? null),
            'sortOrder' => (int) $p['sort_order'],
            'postRevision' => (int) $p['post_revision'],
            // Lets an app that already ships this post adopt the server copy instead of duplicating it.
            'legacyLocalId' => isset($p['legacy_local_id']) && $p['legacy_local_id'] !== null ? (int) $p['legacy_local_id'] : null,
            // Optional ordered image/audio attachments; bytes travel only as media downloads.
            'attachments' => $this->attachmentPayloads((string) $p['post_id']),
        ];
    }

    // ---- attachments (image / audio) -----------------------------------------------------------

    /** @return array<int,array<string,mixed>> ordered attachment rows joined with their media */
    public function attachments(string $postId): array
    {
        $stmt = $this->pdo->prepare(
            'SELECT a.*, m.mime, m.size_bytes, m.sha256, m.width, m.height, m.duration_sec
             FROM post_attachments a JOIN media_assets m ON m.media_id = a.media_id
             WHERE a.post_id = ? ORDER BY a.sort_order, a.created_at, a.media_id'
        );
        $stmt->execute([$postId]);
        return $stmt->fetchAll();
    }

    /** @return array<int,array<string,mixed>> */
    private function attachmentPayloads(string $postId): array
    {
        $out = [];
        foreach ($this->attachments($postId) as $a) {
            $out[] = [
                'mediaId' => $a['media_id'], 'kind' => $a['kind'], 'url' => $this->mediaUrl((string) $a['media_id']),
                'sha256' => $a['sha256'], 'sizeBytes' => (int) $a['size_bytes'], 'mime' => $a['mime'],
                'width' => $a['width'] !== null ? (int) $a['width'] : null, 'height' => $a['height'] !== null ? (int) $a['height'] : null,
                'durationSec' => $a['duration_sec'] !== null ? (int) $a['duration_sec'] : null,
                'sortOrder' => (int) $a['sort_order'], 'primary' => (bool) $a['is_primary'],
                'altText' => $a['alt_text'], 'caption' => $a['caption'], 'transcript' => $a['transcript'],
            ];
        }
        return $out;
    }

    /** Attach an uploaded IMAGE or AUDIO asset. The first attachment becomes the primary one. */
    public function addAttachment(string $postId, string $mediaId, array $meta, ?int $editorId): void
    {
        $this->transaction(function () use ($postId, $mediaId, $meta, $editorId): void {
            if ($this->postRow($postId, true) === null) {
                throw new ValidationError('المنشور غير موجود.');
            }
            $m = $this->mediaRow($mediaId);
            if ($m === null || !in_array($m['kind'], ['IMAGE', 'AUDIO'], true)) {
                throw new ValidationError('المرفق يجب أن يكون صورة أو ملفًا صوتيًا.');
            }
            $count = (int) $this->pdo->query('SELECT COUNT(*) FROM post_attachments WHERE post_id = ' . $this->pdo->quote($postId))->fetchColumn();
            $f = self::attachmentMeta($meta);
            $this->pdo->prepare(
                'INSERT INTO post_attachments (post_id, media_id, kind, sort_order, is_primary, alt_text, caption, transcript, created_at)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)'
            )->execute([$postId, $mediaId, $m['kind'], $count, $count === 0 ? 1 : 0, $f['alt_text'], $f['caption'], $f['transcript'], $this->now()]);
            $this->audit($editorId, 'post.attach', 'post', $postId, $mediaId);
            $this->republishCurrent($postId, $editorId, 'إضافة مرفق');
        });
    }

    public function updateAttachment(string $postId, string $mediaId, array $meta, ?int $editorId): void
    {
        $this->transaction(function () use ($postId, $mediaId, $meta, $editorId): void {
            $f = self::attachmentMeta($meta);
            $st = $this->pdo->prepare('UPDATE post_attachments SET alt_text = ?, caption = ?, transcript = ? WHERE post_id = ? AND media_id = ?');
            $st->execute([$f['alt_text'], $f['caption'], $f['transcript'], $postId, $mediaId]);
            $this->audit($editorId, 'post.attach.edit', 'post', $postId, $mediaId);
            $this->republishCurrent($postId, $editorId, 'تعديل مرفق');
        });
    }

    /** Move one place up (-1) or down (+1); order is renumbered 0..n-1. */
    public function moveAttachment(string $postId, string $mediaId, int $dir, ?int $editorId): void
    {
        $this->transaction(function () use ($postId, $mediaId, $dir, $editorId): void {
            $ids = array_column($this->attachments($postId), 'media_id');
            $i = array_search($mediaId, $ids, true);
            $j = $i === false ? false : $i + ($dir < 0 ? -1 : 1);
            if ($i === false || $j < 0 || $j >= count($ids)) {
                return;
            }
            [$ids[$i], $ids[$j]] = [$ids[$j], $ids[$i]];
            $this->renumber($postId, $ids);
            $this->republishCurrent($postId, $editorId, 'ترتيب المرفقات');
        });
    }

    public function setPrimaryAttachment(string $postId, string $mediaId, ?int $editorId): void
    {
        $this->transaction(function () use ($postId, $mediaId, $editorId): void {
            $this->pdo->prepare('UPDATE post_attachments SET is_primary = (media_id = ?) WHERE post_id = ?')->execute([$mediaId, $postId]);
            $this->republishCurrent($postId, $editorId, 'المرفق الرئيسي');
        });
    }

    /** Detach (the media asset itself stays in the library until deleted there). */
    public function removeAttachment(string $postId, string $mediaId, ?int $editorId): void
    {
        $this->transaction(function () use ($postId, $mediaId, $editorId): void {
            $wasPrimary = (int) $this->pdo->query('SELECT is_primary FROM post_attachments WHERE post_id = ' . $this->pdo->quote($postId)
                . ' AND media_id = ' . $this->pdo->quote($mediaId))->fetchColumn();
            $this->pdo->prepare('DELETE FROM post_attachments WHERE post_id = ? AND media_id = ?')->execute([$postId, $mediaId]);
            $ids = array_column($this->attachments($postId), 'media_id');
            $this->renumber($postId, $ids);
            if ($wasPrimary && $ids) {
                $this->pdo->prepare('UPDATE post_attachments SET is_primary = 1 WHERE post_id = ? AND media_id = ?')->execute([$postId, $ids[0]]);
            }
            $this->audit($editorId, 'post.detach', 'post', $postId, $mediaId);
            $this->republishCurrent($postId, $editorId, 'إزالة مرفق');
        });
    }

    /** @param string[] $ids */
    private function renumber(string $postId, array $ids): void
    {
        $st = $this->pdo->prepare('UPDATE post_attachments SET sort_order = ? WHERE post_id = ? AND media_id = ?');
        foreach (array_values($ids) as $n => $id) {
            $st->execute([$n, $postId, $id]);
        }
    }

    /** @return array{alt_text:?string,caption:?string,transcript:?string} */
    private static function attachmentMeta(array $meta): array
    {
        $t = static function ($v, int $max): ?string {
            $v = trim((string) $v);
            return $v === '' ? null : mb_substr($v, 0, $max, 'UTF-8');
        };
        return ['alt_text' => $t($meta['alt_text'] ?? '', 500), 'caption' => $t($meta['caption'] ?? '', 500), 'transcript' => $t($meta['transcript'] ?? '', 20000)];
    }

    /**
     * A content change that is not an edit of the text (attachments): a PUBLISHED post is republished as
     * its next revision from its stored row, so phones sync it. Never a notification event, and a pending
     * draft is left untouched (it ships only when the editor publishes it).
     */
    private function republishCurrent(string $postId, ?int $editorId, string $summary): void
    {
        $row = $this->postRow($postId, true);
        if ($row === null || $row['status'] !== 'PUBLISHED') {
            return;
        }
        $previous = (int) $row['post_revision'];
        $revision = $previous + 1;
        $checksum = Checksum::post($postId, $revision, (string) $row['title'], (string) $row['body']);
        $now = $this->now();
        $this->pdo->prepare('UPDATE posts SET post_revision = ?, checksum = ?, updated_at = ? WHERE post_id = ?')
            ->execute([$revision, $checksum, $now, $postId]);
        $this->pdo->prepare(
            'INSERT INTO content_revisions (post_id, editor_id, change_summary, previous_revision, current_revision, notify_users, title, body, created_at)
             VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?)'
        )->execute([$postId, $editorId, $summary, $previous, $revision, $row['title'], $row['body'], $now]);
        $fresh = $this->postRow($postId) ?? $row;
        $this->emitMedia($fresh);
        $this->recordChange('post', $postId, 'upsert', $revision, $checksum, $this->postPayload($fresh));
    }

    /** Emit media metadata changes for the files attached to a post. Large bytes are never in the feed. */
    private function emitMedia(array $post): void
    {
        $pairs = [['thumbnail_media_id', 'THUMBNAIL'], ['video_media_id', 'VIDEO']];
        foreach ($this->attachments((string) $post['post_id']) as $a) {
            $post['att_' . $a['media_id']] = $a['media_id'];
            $pairs[] = ['att_' . $a['media_id'], (string) $a['kind']];
        }
        foreach ($pairs as $pair) {
            $id = $post[$pair[0]];
            if (!$id) {
                continue;
            }
            $m = $this->mediaRow((string) $id);
            if ($m === null) {
                continue;
            }
            $this->recordChange('media', (string) $id, 'upsert', 1, (string) $m['sha256'], [
                'mediaId' => $id,
                'postId' => $post['post_id'],
                'kind' => $pair[1],
                'url' => $this->mediaUrl((string) $id),
                'sha256' => $m['sha256'],
                'sizeBytes' => (int) $m['size_bytes'],
                'contentType' => $m['mime'],
            ]);
        }
    }

    // ---- hadith ---------------------------------------------------------------------------------

    /** @return array<string,mixed>|null */
    public function hadithRow(string $id, bool $lock = false): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM hadith WHERE hadith_id = ?' . ($lock ? ' FOR UPDATE' : ''));
        $stmt->execute([$id]);
        $row = $stmt->fetch();
        return $row === false ? null : $row;
    }

    /** @return array<int,array<string,mixed>> */
    public function hadithList(?string $collection = null): array
    {
        if ($collection !== null && $collection !== '') {
            $stmt = $this->pdo->prepare('SELECT * FROM hadith WHERE collection = ? ORDER BY sort_order, hadith_id LIMIT 1000');
            $stmt->execute([$collection]);
            return $stmt->fetchAll();
        }
        return $this->pdo->query('SELECT * FROM hadith ORDER BY collection, sort_order LIMIT 1000')->fetchAll();
    }

    /** @return array<int,string> */
    public function hadithCollections(): array
    {
        return $this->pdo->query('SELECT DISTINCT collection FROM hadith ORDER BY collection')->fetchAll(PDO::FETCH_COLUMN);
    }

    /**
     * Source and grade are stored exactly as supplied. They are never inferred: an empty grade stays empty.
     *
     * @param array<string,mixed> $in
     */
    public function saveHadith(?string $id, array $in, ?int $editorId, ?string $forcedId = null): string
    {
        $f = [
            'collection' => Validation::text($in['collection'] ?? '', 'الكتاب/المجموعة', 2, 200),
            'number_text' => Validation::optionalText($in['number_text'] ?? '', 'رقم الحديث', 40),
            'text' => self::clean(Validation::text($in['text'] ?? '', 'نص الحديث', 5, 20000), 'نص الحديث'),
            'grade' => self::cleanOptional(Validation::optionalText($in['grade'] ?? '', 'الدرجة', 300)),
            'narrator' => self::cleanOptional(Validation::optionalText($in['narrator'] ?? '', 'الراوي', 300)),
            'source' => self::cleanOptional(Validation::optionalText($in['source'] ?? '', 'المصدر', 500)),
            'explanation' => self::cleanOptional(Validation::optionalText($in['explanation'] ?? '', 'الشرح', 20000)),
            'topic_id' => Validation::optionalText($in['topic_id'] ?? '', 'الموضوع', 64),
            'sort_order' => (int) ($in['sort_order'] ?? 0),
        ];
        $now = $this->now();
        return $this->transaction(function () use ($id, $f, $editorId, $forcedId, $now): string {
            if ($id === null) {
                $id = $forcedId ?? Uuid::v4();
                $cols = array_keys($f);
                $this->pdo->prepare('INSERT INTO hadith (hadith_id, status, revision, created_at, updated_at, ' . implode(', ', $cols) . ')
                    VALUES (?, ?, 0, ?, ?, ' . implode(', ', array_fill(0, count($cols), '?')) . ')')
                    ->execute(array_merge([$id, 'DRAFT', $now, $now], array_values($f)));
            } else {
                if ($this->hadithRow($id, true) === null) {
                    throw new ValidationError('الحديث غير موجود.');
                }
                $sets = implode(', ', array_map(function ($c) { return "$c = ?"; }, array_keys($f)));
                $this->pdo->prepare("UPDATE hadith SET $sets, updated_at = ? WHERE hadith_id = ?")
                    ->execute(array_merge(array_values($f), [$now, $id]));
            }
            $this->audit($editorId, 'hadith.save', 'hadith', $id, (string) $f['collection']);
            return $id;
        });
    }

    public function publishHadith(string $id, ?int $editorId): int
    {
        return $this->transaction(function () use ($id, $editorId): int {
            $h = $this->hadithRow($id, true);
            if ($h === null) {
                throw new ValidationError('الحديث غير موجود.');
            }
            $rev = (int) $h['revision'] + 1;
            $checksum = Checksum::post($id, $rev, (string) $h['collection'], (string) $h['text']);
            $this->pdo->prepare('UPDATE hadith SET status = ?, revision = ?, checksum = ?, updated_at = ? WHERE hadith_id = ?')
                ->execute(['PUBLISHED', $rev, $checksum, $this->now(), $id]);
            $h = $this->hadithRow($id) ?? $h;
            $change = $this->recordChange('hadith', $id, 'upsert', $rev, $checksum, [
                'hadithId' => $id, 'collection' => $h['collection'], 'number' => $h['number_text'], 'text' => $h['text'],
                'grade' => $h['grade'], 'narrator' => $h['narrator'], 'source' => $h['source'], 'explanation' => $h['explanation'],
                'topicId' => $h['topic_id'], 'sortOrder' => (int) $h['sort_order'], 'revision' => $rev,
            ]);
            $this->audit($editorId, 'hadith.publish', 'hadith', $id, "rev $rev");
            return $change;
        });
    }

    /** The two collections that version 1.1.0 of the app retired. */
    public const RETIRED_COLLECTIONS = ['الأربعون النووية', 'الأربعون القدسية'];

    /**
     * Archives the retired collections and adds [$rows] (backend/data/hadith_80.json) as published hadiths.
     *
     * @param array<int,array<string,mixed>> $rows
     * @return array<string,int>
     */
    public function replaceHadithLibrary(array $rows, bool $apply): array
    {
        if (count($rows) !== 80) {
            throw new ValidationError('hadith_80.json must hold 80 hadiths.');
        }
        $archived = 0;
        $added = 0;
        foreach (self::RETIRED_COLLECTIONS as $collection) {
            foreach ($this->hadithList($collection) as $h) {
                if ($h['status'] !== 'ARCHIVED') {
                    $archived++;
                    $apply && $this->archiveHadith((string) $h['hadith_id'], null);
                }
            }
        }
        foreach ($rows as $i => $r) {
            $id = Uuid::fromName('hadith-80:' . ($i + 1));
            if ($this->hadithRow($id) !== null) {
                continue;
            }
            $added++;
            if ($apply) {
                $this->saveHadith(null, [
                    'collection' => $r['book'], 'number_text' => (string) $r['number'], 'text' => $r['textAr'], 'grade' => 'صحيح',
                    'narrator' => $r['narrator'], 'source' => $r['section'], 'sort_order' => $i + 1,
                ], null, $id);
                $this->publishHadith($id, null);
            }
        }
        return ['archived' => $archived, 'added' => $added];
    }

    public function archiveHadith(string $id, ?int $editorId): int
    {
        return $this->transaction(function () use ($id, $editorId): int {
            $h = $this->hadithRow($id, true);
            if ($h === null) {
                throw new ValidationError('الحديث غير موجود.');
            }
            $this->pdo->prepare('UPDATE hadith SET status = ?, updated_at = ? WHERE hadith_id = ?')->execute(['ARCHIVED', $this->now(), $id]);
            if ((int) $h['revision'] === 0) {
                return 0;
            }
            $rev = $this->recordChange('hadith', $id, 'tombstone', (int) $h['revision'], null, null);
            $this->audit($editorId, 'hadith.archive', 'hadith', $id, null);
            return $rev;
        });
    }

    /** @return array<int,array<string,mixed>> */
    public function revisions(string $postId): array
    {
        $stmt = $this->pdo->prepare('SELECT id, editor_id, change_summary, previous_revision, current_revision, notify_users, created_at FROM content_revisions WHERE post_id = ? ORDER BY current_revision DESC');
        $stmt->execute([$postId]);
        return $stmt->fetchAll();
    }

    /** @return array<int,array<string,mixed>> */
    public function auditLog(int $limit = 100): array
    {
        $limit = max(1, min(500, $limit));
        return $this->pdo->query(
            'SELECT a.*, e.display_name FROM audit_logs a LEFT JOIN editor_accounts e ON e.id = a.editor_id ORDER BY a.id DESC LIMIT ' . $limit
        )->fetchAll();
    }
}
