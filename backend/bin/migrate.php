<?php
declare(strict_types=1);

// Applies migrations/*.sql in order, once each. Usage: WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/migrate.php
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\Db;
use Wadhakkir\Env;

$pdo = Db::connect(Env::load());
$pdo->exec('CREATE TABLE IF NOT EXISTS schema_migrations (version VARCHAR(64) NOT NULL PRIMARY KEY, applied_at DATETIME NOT NULL) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4');
$applied = $pdo->query('SELECT version FROM schema_migrations')->fetchAll(PDO::FETCH_COLUMN);
$files = glob(__DIR__ . '/../migrations/*.sql') ?: [];
sort($files);
$count = 0;
foreach ($files as $file) {
    $version = basename($file, '.sql');
    if (in_array($version, $applied, true)) {
        continue;
    }
    $sql = (string) file_get_contents($file);
    // Drop whole-line comments, then split into statements on a semicolon that ends a line.
    $sql = preg_replace('/^\s*--.*$/m', '', $sql);
    foreach (preg_split('/;\s*(?:\r?\n|$)/', (string) $sql) as $stmt) {
        $stmt = trim($stmt);
        if ($stmt !== '') {
            $pdo->exec($stmt); // DDL auto-commits in MySQL/MariaDB; each file is idempotent (IF NOT EXISTS)
        }
    }
    $pdo->prepare('INSERT INTO schema_migrations (version, applied_at) VALUES (?, ?)')->execute([$version, gmdate('Y-m-d H:i:s')]);
    fwrite(STDOUT, "applied $version\n");
    $count++;
}
fwrite(STDOUT, $count === 0 ? "database is up to date\n" : "done\n");
