<?php
declare(strict_types=1);

// Publishes scheduled posts that are due. Run every minute from cron (documented in README, not installed).
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;

$app = App::build(Env::load());
fwrite(STDOUT, 'published ' . $app->content->runScheduled() . " scheduled post(s)\n");
