<?php
declare(strict_types=1);

// Minimal bootstrap: strict types, a tiny class loader (no Composer dependency) and error policy.
// Compatible with PHP 7.4.

spl_autoload_register(static function (string $class): void {
    if (strpos($class, 'Wadhakkir\\') !== 0) {
        return;
    }
    $path = __DIR__ . '/' . str_replace('\\', '/', substr($class, strlen('Wadhakkir\\'))) . '.php';
    if (is_file($path)) {
        require $path;
    }
});

ini_set('display_errors', '0');
ini_set('log_errors', '1');
error_reporting(E_ALL);
date_default_timezone_set('UTC');
