<?php
declare(strict_types=1);

// Adds a version of the app after tools/publish_app_update.sh has checked its package, certificate and number.
// Usage: WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/publish-app.php <file.apk> <versionCode> <versionName> <minSdk> <TEST|NEW> <notes.txt>
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\ValidationError;

if ($argc !== 7) {
    fwrite(STDERR, "usage: publish-app.php <file.apk> <versionCode> <versionName> <minSdk> <TEST|NEW> <notes.txt>\n");
    exit(2);
}
try {
    $row = App::build(Env::load())->releases->add($argv[1], (int) $argv[2], $argv[3], (int) $argv[4], (string) file_get_contents($argv[6]), $argv[5]);
    fwrite(STDOUT, "added {$row['version_name']} ({$row['version_code']}), {$row['state']}, sha256 {$row['sha256']}\n");
} catch (ValidationError $e) {
    fwrite(STDERR, $e->getMessage() . "\n");
    exit(1);
}
