<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * Explicit lifecycle operations on top of ContentService: unpublish, archive/restore, PERMANENT delete
 * of posts and topics, and safe media removal.
 *
 * Rules:
 *  - Archive (soft delete) hides a post from clients (tombstone) and from notification eligibility but
 *    keeps its row, revisions and media so it can be restored. Restore republishes it with a HIGHER
 *    revision, so a client never confuses it with the copy it already hid.
 *  - Permanent delete removes the post row and its revision texts, emits a tombstone with
 *    payload {"reason":"deleted"} (clients drop the post, its queue entries and cached video), redacts
 *    the post's earlier change-log payloads so a client syncing from zero never downloads deleted text,
 *    and leaves a minimal deletion record (id, topic, title, revision, who, when) for the audit view.
 *  - A media file is removed only when NO post (live row or pending draft) references it; its poster
 *    and stored original go with it. Files are deleted after the database transaction commits.
 *  - Deleting a topic never silently deletes posts: the caller must choose to archive or delete them.
 */
final class ContentLifecycle
{
    /** @var PDO */
    private $pdo;
    /** @var ContentService */
    private $content;
    /** @var MediaStorage */
    private $storage;

    public const TOPIC_POSTS_ARCHIVE = 'archive';
    public const TOPIC_POSTS_DELETE = 'delete';

    public function __construct(PDO $pdo, ContentService $content, MediaStorage $storage)
    {
        $this->pdo = $pdo;
        $this->content = $content;
        $this->storage = $storage;
    }

    /** The shared connection (for read-only dashboard queries that have no service method). */
    public function pdo(): PDO
    {
        return $this->pdo;
    }

    private function now(): string
    {
        return gmdate('Y-m-d H:i:s');
    }

    // ---- posts ----------------------------------------------------------------------------------

    /**
     * Publish (or republish) a post, then remove media files it no longer uses (a replaced or removed
     * video and its poster) when nothing else references them.
     */
    public function publishPost(string $postId, ?int $editorId, string $summary = '', bool $notify = false): int
    {
        $before = $this->content->postRow($postId);
        $old = $before === null ? [] : $this->postMediaIds($before);
        $rev = $this->content->publishPost($postId, $editorId, $summary, $notify);
        if ($old) {
            $keys = $this->content->transaction(function () use ($old, $editorId): array {
                return $this->purgeUnreferenced($old, $editorId);
            });
            $this->deleteFiles($keys);
        }
        return $rev;
    }

    /** Back to draft: clients hide it (tombstone) until it is published again with a higher revision. */
    public function unpublishPost(string $postId, ?int $editorId): int
    {
        return $this->content->transaction(function () use ($postId, $editorId): int {
            $row = $this->lockedPost($postId);
            if ($row['status'] !== 'PUBLISHED') {
                throw new ValidationError('المنشور ليس منشورًا حاليًا.');
            }
            $this->pdo->prepare('UPDATE posts SET status = ?, updated_at = ? WHERE post_id = ?')->execute(['DRAFT', $this->now(), $postId]);
            $this->cancelSchedules($postId);
            $rev = $this->content->recordChange('post', $postId, 'tombstone', (int) $row['post_revision'], null, ContentService::tombstonePayload($row, 'unpublished'));
            $this->content->audit($editorId, 'post.unpublish', 'post', $postId, null);
            return $rev;
        });
    }

    /**
     * Restore an archived post. A post that had been published is republished (next revision); one that
     * never was returns to draft. If its topic no longer exists, [targetTopicId] must name an existing one.
     */
    public function restorePost(string $postId, ?int $editorId, ?string $targetTopicId = null): int
    {
        $row = $this->content->postRow($postId);
        if ($row === null) {
            throw new ValidationError('المنشور غير موجود.');
        }
        if ($row['status'] !== 'ARCHIVED') {
            throw new ValidationError('يمكن استعادة المنشورات المؤرشفة فقط.');
        }
        $this->content->transaction(function () use ($postId, $row, $targetTopicId, $editorId) {
            if ($this->content->topicRow((string) $row['topic_id']) === null) {
                $target = $targetTopicId === null || $targetTopicId === '' ? null : $this->content->topicRow($targetTopicId);
                if ($target === null) {
                    throw new ValidationError('موضوع هذا المنشور حُذف؛ اختر موضوعًا لاستعادته فيه.');
                }
                $this->pdo->prepare('UPDATE posts SET topic_id = ?, section = ? WHERE post_id = ?')
                    ->execute([$target['topic_id'], $target['section'], $postId]);
            }
            $this->pdo->prepare('UPDATE posts SET status = ?, updated_at = ? WHERE post_id = ?')->execute(['DRAFT', $this->now(), $postId]);
            $this->content->audit($editorId, 'post.restore', 'post', $postId, null);
        });
        return (int) $row['post_revision'] > 0 ? $this->publishPost($postId, $editorId, 'استعادة', false) : 0;
    }

    /**
     * Permanently delete a post (any status). Irreversible.
     *
     * @return array{changeRevision:int,mediaRemoved:int}
     */
    public function deletePost(string $postId, ?int $editorId, string $details = ''): array
    {
        $result = $this->content->transaction(function () use ($postId, $editorId, $details): array {
            $row = $this->lockedPost($postId);
            $media = $this->postMediaIds($row);
            $lastRevision = (int) $row['post_revision'];

            $changeRev = 0;
            if ($lastRevision > 0) {
                // Earlier payloads of this post (and its reposts) become body-less tombstones: revision
                // numbers and order are unchanged, so no client sees a gap or a reordering.
                $this->pdo->prepare(
                    "UPDATE content_changes SET operation = 'tombstone', payload = NULL, checksum = NULL
                     WHERE (entity_type = 'post' AND entity_id = ?)
                        OR (entity_type = 'repost' AND entity_id IN (SELECT event_id FROM repost_events WHERE post_id = ?))"
                )->execute([$postId, $postId]);
                $changeRev = $this->content->recordChange('post', $postId, 'tombstone', $lastRevision, null, ContentService::tombstonePayload($row, 'deleted'));
            }
            $this->cancelSchedules($postId);
            $this->pdo->prepare('DELETE FROM content_revisions WHERE post_id = ?')->execute([$postId]);
            $this->pdo->prepare('DELETE FROM post_attachments WHERE post_id = ?')->execute([$postId]);
            $this->pdo->prepare('DELETE FROM posts WHERE post_id = ?')->execute([$postId]);
            // repost_events rows hold only ids and times; they stay for the publication history.

            $keys = $this->purgeUnreferenced($media, $editorId);
            $this->record('post', $postId, (string) $row['topic_id'], (string) $row['title'], $lastRevision, $changeRev ?: null, count($keys), $details, $editorId);
            $this->content->audit($editorId, 'post.delete', 'post', $postId, 'rev ' . $lastRevision . ', media ' . count($keys));
            return ['changeRevision' => $changeRev, 'keys' => $keys];
        });
        $this->deleteFiles($result['keys']);
        return ['changeRevision' => $result['changeRevision'], 'mediaRemoved' => count($result['keys'])];
    }

    // ---- topics ---------------------------------------------------------------------------------

    /**
     * What deleting a topic would affect.
     *
     * @return array{posts:int,published:int,drafts:int,archived:int,media:int}
     */
    public function topicImpact(string $topicId): array
    {
        $stmt = $this->pdo->prepare('SELECT status, video_media_id, thumbnail_media_id, draft_payload FROM posts WHERE topic_id = ?');
        $stmt->execute([$topicId]);
        $out = ['posts' => 0, 'published' => 0, 'drafts' => 0, 'archived' => 0, 'media' => 0];
        $media = [];
        foreach ($stmt->fetchAll() as $p) {
            $out['posts']++;
            $key = ['PUBLISHED' => 'published', 'DRAFT' => 'drafts', 'ARCHIVED' => 'archived'][$p['status']] ?? null;
            if ($key !== null) {
                $out[$key]++;
            }
            foreach ($this->postMediaIds($p) as $id) {
                $media[$id] = true;
            }
        }
        $out['media'] = count($media);
        return $out;
    }

    /**
     * Permanently delete a topic. [$postsMode] is mandatory: archive its posts (kept, restorable into
     * another topic) or permanently delete them.
     *
     * @return array{posts:int,mediaRemoved:int}
     */
    public function deleteTopic(string $topicId, string $postsMode, ?int $editorId): array
    {
        if (!in_array($postsMode, [self::TOPIC_POSTS_ARCHIVE, self::TOPIC_POSTS_DELETE], true)) {
            throw new ValidationError('اختر ما يحدث لمنشورات الموضوع: أرشفتها أو حذفها نهائيًا.');
        }
        $topic = $this->content->topicRow($topicId);
        if ($topic === null) {
            throw new ValidationError('الموضوع غير موجود.');
        }
        $stmt = $this->pdo->prepare('SELECT post_id, status FROM posts WHERE topic_id = ?');
        $stmt->execute([$topicId]);
        $posts = $stmt->fetchAll();
        $removed = 0;
        foreach ($posts as $p) {
            if ($postsMode === self::TOPIC_POSTS_DELETE) {
                $removed += $this->deletePost((string) $p['post_id'], $editorId, 'with topic ' . $topicId)['mediaRemoved'];
            } elseif ($p['status'] !== 'ARCHIVED') {
                $this->content->archivePost((string) $p['post_id'], $editorId);
            }
        }
        $this->content->transaction(function () use ($topicId, $topic, $postsMode, $posts, $editorId) {
            if ($this->content->topicRow($topicId, true) === null) {
                throw new ValidationError('الموضوع غير موجود.');
            }
            $this->pdo->prepare('DELETE FROM topics WHERE topic_id = ?')->execute([$topicId]);
            $rev = $this->content->recordChange('topic', $topicId, 'tombstone', 0, null, ['reason' => 'deleted']);
            $this->record('topic', $topicId, null, (string) $topic['title'], 0, $rev, 0,
                ($postsMode === self::TOPIC_POSTS_DELETE ? 'posts deleted: ' : 'posts archived: ') . count($posts), $editorId);
            $this->content->audit($editorId, 'topic.delete', 'topic', $topicId, $postsMode . ' ' . count($posts) . ' posts');
        });
        return ['posts' => count($posts), 'mediaRemoved' => $removed];
    }

    // ---- media ----------------------------------------------------------------------------------

    /**
     * Posts that reference a media file, directly or through a pending draft.
     *
     * @return array<int,array{post_id:string,title:string,status:string}>
     */
    public function mediaUsage(string $mediaId): array
    {
        $stmt = $this->pdo->prepare(
            'SELECT post_id, title, status FROM posts
             WHERE video_media_id = ? OR thumbnail_media_id = ? OR (draft_payload IS NOT NULL AND draft_payload LIKE ?)
                OR post_id IN (SELECT post_id FROM post_attachments WHERE media_id = ?)'
        );
        $stmt->execute([$mediaId, $mediaId, '%"' . $mediaId . '"%', $mediaId]);
        $rows = $stmt->fetchAll();
        if (!$rows) {
            // A poster or stored original is in use when the video it belongs to is in use.
            $parent = $this->pdo->prepare(
                "SELECT media_id FROM media_assets WHERE (kind = 'VIDEO' AND thumbnail_media_id = ?)
                 OR media_id = (SELECT thumbnail_media_id FROM media_assets WHERE media_id = ? AND kind = 'SOURCE')"
            );
            $parent->execute([$mediaId, $mediaId]);
            foreach ($parent->fetchAll(PDO::FETCH_COLUMN) as $owner) {
                if ($owner !== $mediaId && $this->mediaUsage((string) $owner)) {
                    return $this->mediaUsage((string) $owner);
                }
            }
        }
        return $rows;
    }

    /** Delete one media file permanently. Refused while any post or draft still uses it. */
    public function deleteMedia(string $mediaId, ?int $editorId): int
    {
        if ($this->content->mediaRow($mediaId) === null) {
            throw new ValidationError('الملف غير موجود.');
        }
        if ($this->mediaUsage($mediaId)) {
            throw new ValidationError('لا يمكن حذف ملف ما زال مستخدمًا في منشور؛ أزله من المنشور أولًا.');
        }
        $keys = $this->content->transaction(function () use ($mediaId, $editorId): array {
            return $this->purgeUnreferenced([$mediaId], $editorId);
        });
        $this->deleteFiles($keys);
        return count($keys);
    }

    /**
     * Inside a transaction: remove every listed media file (with its poster and stored original) that
     * no post references any more. Emits a media tombstone so clients drop their cached copy.
     *
     * @param array<int,string> $ids @return array<int,string> storage keys to delete after commit
     */
    private function purgeUnreferenced(array $ids, ?int $editorId): array
    {
        $keys = [];
        $seen = [];
        foreach (array_unique($ids) as $id) {
            if (isset($seen[$id]) || $this->mediaUsage($id)) {
                continue;
            }
            foreach ($this->mediaGroup($id) as $m) {
                if (isset($seen[$m['media_id']])) {
                    continue;
                }
                $seen[$m['media_id']] = true;
                if ($m['media_id'] !== $id && $this->directUsage((string) $m['media_id'])) {
                    continue; // a poster shared with another post stays
                }
                $this->pdo->prepare(
                    "UPDATE content_changes SET operation = 'tombstone', payload = NULL WHERE entity_type = 'media' AND entity_id = ?"
                )->execute([$m['media_id']]);
                $published = (int) $this->pdo->query(
                    "SELECT COUNT(*) FROM content_changes WHERE entity_type = 'media' AND entity_id = " . $this->pdo->quote((string) $m['media_id'])
                )->fetchColumn() > 0;
                $rev = $published ? $this->content->recordChange('media', (string) $m['media_id'], 'tombstone', 1, null, ['reason' => 'deleted']) : null;
                $this->pdo->prepare('DELETE FROM media_assets WHERE media_id = ?')->execute([$m['media_id']]);
                $this->record('media', (string) $m['media_id'], null, (string) $m['original_name'], 0, $rev, 1, (string) $m['kind'], $editorId);
                $keys[] = (string) $m['storage_key'];
            }
        }
        if ($keys) {
            $this->content->audit($editorId, 'media.delete', 'media', null, count($keys) . ' file(s)');
        }
        return $keys;
    }

    /** The file itself, its poster and the stored original it was transcoded from. @return array<int,array<string,mixed>> */
    private function mediaGroup(string $id): array
    {
        $self = $this->content->mediaRow($id);
        if ($self === null) {
            return [];
        }
        $group = [$self];
        if ($self['kind'] === 'VIDEO') {
            if ($self['thumbnail_media_id']) {
                $poster = $this->content->mediaRow((string) $self['thumbnail_media_id']);
                if ($poster !== null) {
                    $group[] = $poster;
                }
            }
            $src = $this->pdo->prepare("SELECT * FROM media_assets WHERE kind = 'SOURCE' AND thumbnail_media_id = ?");
            $src->execute([$id]);
            foreach ($src->fetchAll() as $s) {
                $group[] = $s;
            }
        }
        return $group;
    }

    private function directUsage(string $mediaId): bool
    {
        $stmt = $this->pdo->prepare(
            'SELECT COUNT(*) FROM posts WHERE video_media_id = ? OR thumbnail_media_id = ? OR (draft_payload IS NOT NULL AND draft_payload LIKE ?)'
        );
        $stmt->execute([$mediaId, $mediaId, '%"' . $mediaId . '"%']);
        return (int) $stmt->fetchColumn() > 0;
    }

    /** @param array<int,string> $keys */
    private function deleteFiles(array $keys): void
    {
        foreach ($keys as $k) {
            try {
                $this->storage->delete($k);
            } catch (\Throwable $e) {
                error_log('media file delete failed: ' . get_class($e)); // row is gone; file is harmless
            }
        }
    }

    // ---- history views --------------------------------------------------------------------------

    /**
     * Server-side publication facts of one post. Device delivery counts are NOT known here: they exist
     * only in each phone's local history.
     *
     * @return array<string,mixed>
     */
    public function publicationHistory(string $postId): array
    {
        $row = $this->content->postRow($postId);
        if ($row === null) {
            throw new ValidationError('المنشور غير موجود.');
        }
        $reposts = $this->pdo->prepare('SELECT event_id, reason, created_at FROM repost_events WHERE post_id = ? ORDER BY created_at DESC');
        $reposts->execute([$postId]);
        $sched = $this->pdo->prepare("SELECT publish_at, notify FROM scheduled_publications WHERE post_id = ? AND status = 'pending' ORDER BY publish_at");
        $sched->execute([$postId]);
        $last = $this->pdo->prepare("SELECT MAX(revision) FROM content_changes WHERE entity_type = 'post' AND entity_id = ?");
        $last->execute([$postId]);
        return [
            'row' => $row,
            'revisions' => $this->content->revisions($postId),
            'reposts' => $reposts->fetchAll(),
            'pendingSchedules' => $sched->fetchAll(),
            'lastChangeRevision' => (int) $last->fetchColumn(),
        ];
    }

    /** @return array<int,array<string,mixed>> */
    public function deletionRecords(int $limit = 200): array
    {
        $limit = max(1, min(500, $limit));
        return $this->pdo->query(
            'SELECT d.*, e.display_name FROM deletion_records d LEFT JOIN editor_accounts e ON e.id = d.deleted_by ORDER BY d.id DESC LIMIT ' . $limit
        )->fetchAll();
    }

    /** Archived posts across all topics (including posts whose topic was deleted). @return array<int,array<string,mixed>> */
    public function archivedPosts(): array
    {
        return $this->pdo->query(
            "SELECT p.post_id, p.title, p.topic_id, p.post_revision, p.updated_at, t.title AS topic_title
             FROM posts p LEFT JOIN topics t ON t.topic_id = p.topic_id WHERE p.status = 'ARCHIVED' ORDER BY p.updated_at DESC LIMIT 500"
        )->fetchAll();
    }

    // ---- helpers --------------------------------------------------------------------------------

    /** @return array<string,mixed> */
    private function lockedPost(string $postId): array
    {
        $row = $this->content->postRow($postId, true);
        if ($row === null) {
            throw new ValidationError('المنشور غير موجود.');
        }
        return $row;
    }

    /** Media ids a post uses: live columns plus any pending draft. @param array<string,mixed> $row @return array<int,string> */
    private function postMediaIds(array $row): array
    {
        $ids = [];
        if (!empty($row['post_id'])) {
            $att = $this->pdo->prepare('SELECT media_id FROM post_attachments WHERE post_id = ?');
            $att->execute([(string) $row['post_id']]);
            $ids = array_map('strval', $att->fetchAll(PDO::FETCH_COLUMN));
        }
        foreach (['video_media_id', 'thumbnail_media_id'] as $c) {
            if (!empty($row[$c])) {
                $ids[] = (string) $row[$c];
            }
        }
        $draft = !empty($row['draft_payload']) ? json_decode((string) $row['draft_payload'], true) : null;
        if (is_array($draft)) {
            foreach (['video_media_id', 'thumbnail_media_id'] as $c) {
                if (!empty($draft[$c])) {
                    $ids[] = (string) $draft[$c];
                }
            }
        }
        return array_values(array_unique($ids));
    }

    /** Drops the pending publication times of a post. */
    public function cancelSchedules(string $postId): void
    {
        $this->pdo->prepare("UPDATE scheduled_publications SET status = 'cancelled' WHERE post_id = ? AND status = 'pending'")->execute([$postId]);
    }

    private function record(string $type, string $id, ?string $topicId, string $title, int $lastRevision, ?int $changeRevision, int $mediaRemoved, string $details, ?int $editorId): void
    {
        $this->pdo->prepare(
            'INSERT INTO deletion_records (entity_type, entity_id, topic_id, title, last_revision, change_revision, media_removed, details, deleted_by, deleted_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
        )->execute([
            $type, $id, $topicId, mb_substr($title, 0, 300, 'UTF-8'), $lastRevision, $changeRevision, $mediaRemoved,
            $details === '' ? null : mb_substr($details, 0, 500, 'UTF-8'), $editorId, $this->now(),
        ]);
    }
}
