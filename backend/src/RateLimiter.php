<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/** Fixed-window counter in the database (shared across PHP-FPM workers, survives restarts). */
final class RateLimiter
{
    /** @var PDO */
    private $pdo;

    public function __construct(PDO $pdo)
    {
        $this->pdo = $pdo;
    }

    /** @return bool true while the caller is still within [limit] hits for the current window */
    public function allow(string $key, int $limit, int $windowSeconds): bool
    {
        $bucket = hash('sha256', $key);
        $start = intdiv(time(), $windowSeconds) * $windowSeconds;
        $this->pdo->prepare(
            'INSERT INTO rate_limits (bucket, window_start, hits) VALUES (?, ?, 1) ON DUPLICATE KEY UPDATE hits = hits + 1'
        )->execute([$bucket, $start]);
        $stmt = $this->pdo->prepare('SELECT hits FROM rate_limits WHERE bucket = ? AND window_start = ?');
        $stmt->execute([$bucket, $start]);
        $hits = (int) $stmt->fetchColumn();
        // Opportunistic cleanup of old windows keeps the table tiny.
        if (random_int(1, 50) === 1) {
            $this->pdo->prepare('DELETE FROM rate_limits WHERE window_start < ?')->execute([time() - 86400]);
        }
        return $hits <= $limit;
    }
}
