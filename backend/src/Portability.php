<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * Portable export/import of all content state so the platform can move to another store
 * (for example Cloudflare D1 + R2) without changing the Android notification engine.
 * Only content is exported: editor accounts, sessions and password hashes are never included.
 */
final class Portability
{
    public const FORMAT = 'wadhakkir-content-export';
    public const VERSION = 1;

    private const TABLES = [
        'topics' => 'topic_id',
        'posts' => 'post_id',
        'content_revisions' => 'id',
        'repost_events' => 'event_id',
        'media_assets' => 'media_id',
        'post_attachments' => 'post_id, sort_order',
        'content_changes' => 'revision',
    ];

    /** @var PDO */
    private $pdo;

    public function __construct(PDO $pdo)
    {
        $this->pdo = $pdo;
    }

    /** @return array<string,mixed> */
    public function export(): array
    {
        $data = [
            'format' => self::FORMAT,
            'version' => self::VERSION,
            'exportedAt' => gmdate('Y-m-d\TH:i:s\Z'),
            'manifest' => $this->pdo->query('SELECT revision, updated_at FROM content_manifest WHERE id = 1')->fetch(),
            // Media BYTES are copied separately (rsync / R2 upload); the metadata and SHA-256 values travel here.
            'note' => 'media files are not embedded; copy MEDIA_DIR or upload to object storage and update URLs',
        ];
        foreach (self::TABLES as $table => $order) {
            $data[$table] = $this->pdo->query("SELECT * FROM $table ORDER BY $order")->fetchAll();
        }
        return $data;
    }

    /**
     * Import into an EMPTY content store (refuses otherwise, so nothing existing is overwritten).
     * All-or-nothing: one transaction.
     *
     * @param array<string,mixed> $data
     */
    public function import(array $data): int
    {
        if (($data['format'] ?? '') !== self::FORMAT || (int) ($data['version'] ?? 0) !== self::VERSION) {
            throw new \RuntimeException('unsupported export format');
        }
        foreach (['topics', 'posts', 'content_changes'] as $t) {
            if ((int) $this->pdo->query("SELECT COUNT(*) FROM $t")->fetchColumn() > 0) {
                throw new \RuntimeException("target is not empty ($t); import only into a fresh store");
            }
        }
        $this->pdo->beginTransaction();
        try {
            $rows = 0;
            foreach (array_keys(self::TABLES) as $table) {
                foreach ($data[$table] ?? [] as $row) {
                    $cols = array_keys($row);
                    foreach ($cols as $c) {
                        if (!preg_match('/^[a-z][a-z0-9_]*$/', (string) $c)) {
                            throw new \RuntimeException('invalid column name in export');
                        }
                    }
                    $sql = "INSERT INTO $table (" . implode(',', $cols) . ') VALUES (' . implode(',', array_fill(0, count($cols), '?')) . ')';
                    $this->pdo->prepare($sql)->execute(array_values($row));
                    $rows++;
                }
            }
            $m = $data['manifest'] ?? null;
            if (is_array($m)) {
                $this->pdo->prepare('UPDATE content_manifest SET revision = ?, updated_at = ? WHERE id = 1')
                    ->execute([(int) $m['revision'], (string) $m['updated_at']]);
            }
            $this->pdo->commit();
            return $rows;
        } catch (\Throwable $e) {
            $this->pdo->rollBack();
            throw $e;
        }
    }
}
