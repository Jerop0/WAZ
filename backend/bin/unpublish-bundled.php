<?php
declare(strict_types=1);

// Returns auto-published bundled editorial items that nobody edited to DRAFT (data and history kept,
// nothing deleted). Dry run unless --apply is given.
//   WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/unpublish-bundled.php [--apply]
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;

$apply = in_array('--apply', $argv, true);
$app = App::build(Env::load());
$ids = $app->editorial->unpublishUntouchedBundled(!$apply);
fwrite(STDOUT, ($apply ? 'APPLIED' : 'DRY RUN') . ': ' . count($ids) . " bundled items back to draft\n");
