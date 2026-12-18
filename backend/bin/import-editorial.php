<?php
declare(strict_types=1);

// Imports the app's bundled editorial text (data/editorial_bundled.json) into the catalog, once.
// Idempotent: existing items, including edited or archived ones, are never touched.
//   WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/import-editorial.php
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;

$app = App::build(Env::load());
$items = json_decode((string) file_get_contents(__DIR__ . '/../data/editorial_bundled.json'), true);
if (!is_array($items)) {
    fwrite(STDERR, "invalid data/editorial_bundled.json\n");
    exit(1);
}
$r = $app->editorial->importBundled($items);
fwrite(STDOUT, 'imported ' . count($r['imported']) . ', already present ' . count($r['skipped']) . "\n");
