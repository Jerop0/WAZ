<?php
declare(strict_types=1);

// Imports content/ar/import_package.json into the editorial catalog AS DRAFTS (kinds worship, pool, combo).
// Nothing is published; a reviewer's decision is never overwritten. Dry run unless --apply is given.
//   WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/import-worship.php /path/to/import_package.json [--apply]
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;

$path = $argv[1] ?? '';
$apply = in_array('--apply', $argv, true);
$package = is_file($path) ? json_decode((string) file_get_contents($path), true) : null;
if (!is_array($package)) {
    fwrite(STDERR, "usage: import-worship.php <import_package.json> [--apply]\n");
    exit(2);
}
$app = App::build(Env::load());
$r = $app->editorial->importWorship($package, !$apply, null);
fwrite(STDOUT, ($apply ? 'APPLIED' : 'DRY RUN') . ': create ' . count($r['create']) . ', update ' . count($r['update'])
    . ', unchanged ' . count($r['unchanged']) . ', errors ' . count($r['errors']) . "\n");
foreach ($r['errors'] as $e) {
    fwrite(STDOUT, "  error: $e\n");
}
exit($r['errors'] ? 1 : 0);
