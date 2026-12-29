<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/** Small things the dashboard remembers for an account, or for everyone under account 0. Never a secret. */
final class DashboardState
{
    /** @var PDO */
    private $pdo;

    public function __construct(PDO $pdo)
    {
        $this->pdo = $pdo;
    }

    public function get(int $account, string $name, string $default = ''): string
    {
        $st = $this->pdo->prepare('SELECT value FROM dashboard_state WHERE account_id = ? AND name = ?');
        $st->execute([$account, $name]);
        $v = $st->fetchColumn();
        return $v === false ? $default : (string) $v;
    }

    public function set(int $account, string $name, string $value): void
    {
        $this->pdo->prepare('INSERT INTO dashboard_state (account_id, name, value, updated_at) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE value = VALUES(value), updated_at = VALUES(updated_at)')
            ->execute([$account, $name, $value, gmdate('Y-m-d H:i:s')]);
    }
}
