<?php
declare(strict_types=1);

// Background step of a chunked dashboard upload: process-upload.php <uploadId>
// Started by UploadService::spawnWorker; runs without the web request time limits.
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;

$id = (string) ($argv[1] ?? '');
set_time_limit(0);
$app = App::build(Env::load());
$app->uploads->process($id);
