<?php
declare(strict_types=1);

// Brings the texts of the two old pages (names, intentions) into the line book, once. Nothing is deleted or published.
//   WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/adopt-old-pages.php
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;

$done = App::build(Env::load())->lines->adoptOldPages(null);
fwrite(STDOUT, count($done) . " texts brought in\n");
