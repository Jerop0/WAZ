<?php
declare(strict_types=1);

// Writes a portable JSON export of all content (no accounts, no secrets). Usage: php bin/export.php > export.json
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\Portability;

$app = App::build(Env::load());
fwrite(STDOUT, json_encode((new Portability($app->pdo))->export(), JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT) . "\n");
