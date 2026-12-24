<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/** Admin-only writes. The public view never reads unpublished hadith edits. */
final class WorshipLibrary
{
    public const PAGES = [
        'names' => 'أسماء الله الحسنى', 'intentions' => 'النوايا', 'slots' => 'منشور الصباح والمساء',
        'bulk' => 'أرشفة عدة عناصر معًا', 'tasks' => 'قائمة ما قبل إصدار التطبيق',
    ];
    public const CONTEXTS = [
        'daily' => 'طوال اليوم', 'morning' => 'بداية اليوم', 'work' => 'العمل',
        'food' => 'الطعام', 'prayer' => 'قبل الصلاة', 'after' => 'بعد الصلاة',
        'wudu' => 'الوضوء', 'mosque' => 'المسجد', 'fasting' => 'الصيام', 'quran' => 'القرآن',
    ];
    public const SLOTS = ['07:00' => '٧ صباحًا', '21:00' => '٩ مساءً'];

    private $db;
    private $content;

    public function __construct(PDO $db, ContentService $content)
    {
        $this->db = $db;
        $this->content = $content;
    }

    public function entries(string $kind): array
    {
        $stmt = $this->db->prepare('SELECT * FROM worship_library WHERE kind = ? ORDER BY label, item_id');
        $stmt->execute([$kind]);
        return $stmt->fetchAll();
    }

    public function publishedPosts(): array
    {
        return $this->db->query("SELECT p.post_id, p.title, p.notification_eligible FROM posts p
            JOIN topics t ON t.topic_id = p.topic_id WHERE p.status = 'PUBLISHED' AND t.status = 'PUBLISHED'
            ORDER BY p.title, p.post_id")->fetchAll();
    }

    /** @return array<string,string> live posts chosen for one daily time, post id => title (what the app receives) */
    public function slotTitles(string $time): array
    {
        $out = [];
        $live = [];
        foreach ($this->publishedPosts() as $p) {
            if ((int) $p['notification_eligible']) {
                $live[$p['post_id']] = (string) $p['title'];
            }
        }
        foreach ($this->entries('slots') as $row) {
            if ($row['context_key'] === $time && (int) $row['enabled']) {
                $out += array_intersect_key($live, array_flip(json_decode($row['post_ids'], true) ?: []));
            }
        }
        return $out;
    }

    /**
     * Saves the posts ticked for one daily time. Nothing ticked switches the choice off, and the app picks
     * by itself. The page shows one card per time, so older extra rows of that time are folded into it.
     *
     * @param array<int,string> $ids @param string $seen the [slotStamp] the form was opened with
     */
    public function saveSlot(string $time, array $ids, string $seen, ?int $uid): void
    {
        Validation::oneOf($time, array_map('strval', array_keys(self::SLOTS)), 'الوقت');
        $this->content->transaction(function () use ($time, $ids, $seen, $uid) {
            if ($this->slotStamp($time) !== $seen) {
                throw new ValidationError('تغيّر الاختيار بعد أن فتحت الصفحة. افتحها من جديد ثم اختر.');
            }
            $rows = array_values(array_filter($this->entries('slots'), function ($r) use ($time) { return $r['context_key'] === $time; }));
            if (!$rows && !$ids) {
                return;
            }
            foreach ($rows ?: [['item_id' => '', 'version' => 0]] as $i => $r) {
                $mine = $i === 0 ? $ids : [];
                $this->save('slots', ['context' => $time, 'posts' => $mine, 'enabled' => $mine ? '1' : '', 'id' => $r['item_id'], 'version' => $r['version']], $uid);
            }
        });
    }

    public function slotStamp(string $time): string
    {
        $s = '';
        foreach ($this->entries('slots') as $r) {
            $s .= $r['context_key'] === $time ? $r['item_id'] . ':' . $r['version'] . ';' : '';
        }
        return hash('sha256', $s);
    }

    public function save(string $kind, array $form, ?int $uid): string
    {
        Validation::oneOf($kind, ['names', 'intentions', 'slots'], 'القسم');
        $slot = $kind === 'slots';
        $key = $kind === 'names' ? 'daily' : Validation::oneOf($form['context'] ?? '',
            array_keys($slot ? self::SLOTS : self::CONTEXTS), 'المناسبة');
        $label = $slot ? self::SLOTS[$key] : Validation::text($form['label'] ?? '', 'العنوان', 2, 160);
        $detail = $slot ? '' : Validation::text($form['detail'] ?? '', 'النص', 3, 400);
        $reference = $kind === 'names' ? Validation::text($form['reference'] ?? '', 'المصدر', 2, 500) : '';
        $enabled = !empty($form['enabled']) ? 1 : 0;
        $ids = $form['posts'] ?? [];
        if (!is_array($ids) || count($ids) > 200 || ($slot && $enabled && !$ids)) {
            throw new ValidationError('اختر من منشور واحد إلى ٢٠٠ للتذكير.');
        }
        $allowed = array_column($this->publishedPosts(), 'notification_eligible', 'post_id');
        foreach ($ids as $id) {
            if (!is_string($id) || !isset($allowed[$id]) || ($slot && !(int) $allowed[$id])) {
                throw new ValidationError('منشور غير متاح أو غير مؤهل للتنبيهات.');
            }
        }
        $json = json_encode(array_values(array_unique($ids)), JSON_THROW_ON_ERROR);
        $id = (string) ($form['id'] ?? '');
        $version = (int) ($form['version'] ?? 0);
        return $this->content->transaction(function () use ($kind, $key, $label, $detail, $reference, $enabled, $json, $id, $version, $uid) {
            $fields = [$label, $detail, $reference, $key, $json, $enabled];
            if ($id === '') {
                $id = Uuid::v4();
                $this->db->prepare('INSERT INTO worship_library
                    (label,detail,reference_text,context_key,post_ids,enabled,item_id,kind) VALUES (?,?,?,?,?,?,?,?)')
                    ->execute(array_merge($fields, [$id, $kind]));
            } else {
                $stmt = $this->db->prepare('UPDATE worship_library SET label=?, detail=?, reference_text=?,
                    context_key=?, post_ids=?, enabled=?, version=version+1 WHERE item_id=? AND kind=? AND version=?');
                $stmt->execute(array_merge($fields, [$id, $kind, $version]));
                if (!$stmt->rowCount()) {
                    throw new ValidationError('تغيّر السجل. حدّث الصفحة وراجع آخر نسخة.');
                }
            }
            $this->content->audit($uid, 'worship.save', $kind, $id, $enabled ? 'enabled' : 'disabled');
            return $id;
        });
    }

    public function snapshot(): array
    {
        return $this->content->transaction(function () {
            $output = ['schema' => 1, 'names' => [], 'intentions' => [], 'slots' => [], 'hadith' => []];
            $live = array_column($this->publishedPosts(), 'notification_eligible', 'post_id');
            foreach ($this->db->query('SELECT * FROM worship_library WHERE enabled = 1 ORDER BY item_id') as $row) {
                $slot = $row['kind'] === 'slots';
                $ids = array_filter(json_decode($row['post_ids'], true), function ($id) use ($live, $slot) {
                    return isset($live[$id]) && (!$slot || $live[$id]);
                });
                if ($slot && !$ids) {
                    continue;
                }
                $output[$row['kind']][] = [
                    'id' => $row['item_id'], 'label' => $row['label'], 'detail' => $row['detail'],
                    'reference' => $row['reference_text'], 'context' => $row['context_key'], 'posts' => array_values($ids),
                ];
            }
            // saveHadith may alter the authoring row before the editor clicks publish.
            $latest = $this->db->query("SELECT c.payload FROM content_changes c JOIN
                (SELECT entity_id, MAX(revision) AS latest FROM content_changes WHERE entity_type='hadith'
                 GROUP BY entity_id) h ON c.revision=h.latest
                WHERE c.operation='upsert' ORDER BY c.entity_id");
            foreach ($latest as $row) {
                $output['hadith'][] = json_decode($row['payload'], true, 512, JSON_THROW_ON_ERROR);
            }
            return $output;
        });
    }

    private function card(string $kind, array $row): array
    {
        $post = $kind === 'posts';
        return ['id' => $row[$post ? 'post_id' : 'hadith_id'],
            'label' => $post ? $row['title'] : $row['collection'] . ' ' . $row['number_text'],
            'text' => $row[$post ? 'body' : 'text'], 'status' => $row['status'],
            'stamp' => hash('sha256', serialize($row))];
    }

    public function cards(string $kind): array
    {
        $table = Validation::oneOf($kind, ['posts', 'hadith'], 'القسم');
        $out = [];
        foreach ($this->db->query("SELECT * FROM $table WHERE status IN ('PUBLISHED','DRAFT') ORDER BY updated_at DESC") as $row) {
            $out[] = $this->card($kind, $row);
        }
        return $out;
    }

    public function archive(string $kind, array $selection, int $confirmed, ?int $uid): void
    {
        Validation::oneOf($kind, ['posts', 'hadith'], 'القسم');
        if (!$selection || $confirmed !== count($selection)) {
            throw new ValidationError('اكتب عدد العناصر المحدّدة للتأكيد.');
        }
        ksort($selection);
        $this->content->transaction(function () use ($kind, $selection, $uid) {
            foreach ($selection as $id => $stamp) {
                $post = $kind === 'posts';
                $row = $post ? $this->content->postRow((string) $id, true) : $this->content->hadithRow((string) $id, true);
                if (!$row || !in_array($row['status'], ['PUBLISHED', 'DRAFT'], true)
                    || !is_string($stamp) || $this->card($kind, $row)['stamp'] !== $stamp) {
                    throw new ValidationError('تغيّرت القائمة. لم نؤرشف أي عنصر، حدّث الصفحة.');
                }
                if ($post) {
                    $this->content->archivePost($id, $uid);
                } else {
                    $this->content->archiveHadith($id, $uid);
                }
            }
            $this->content->audit($uid, 'bulk.archive', $kind, null, (string) count($selection));
        });
    }
}
