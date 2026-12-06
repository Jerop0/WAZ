<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/** PDO factory. Prepared statements only; native prepares; exceptions on error; UTC session. */
final class Db
{
    public static function connect(Env $env): PDO
    {
        $dsn = sprintf(
            'mysql:host=%s;port=%d;dbname=%s;charset=utf8mb4',
            $env->get('DB_HOST', '127.0.0.1'),
            $env->int('DB_PORT', 3306),
            $env->get('DB_NAME')
        );
        $pdo = new PDO($dsn, $env->get('DB_USER'), $env->get('DB_PASS'), [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
            PDO::ATTR_STRINGIFY_FETCHES => false,
        ]);
        $pdo->exec("SET time_zone = '+00:00'");
        $pdo->exec("SET SESSION sql_mode = 'STRICT_ALL_TABLES,NO_ENGINE_SUBSTITUTION'");
        return $pdo;
    }
}
