<?php
declare(strict_types=1);

// One-time repair: every PUBLISHED post becomes notification-eligible and reaches installed apps through
// the change feed as its next revision (no repost, no re-notification). Idempotent.
// Usage: WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/enable-notifications.php
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\ContentService;
use Wadhakkir\Db;
use Wadhakkir\Env;

$env = Env::load();
$content = new ContentService(Db::connect($env), $env->get('APP_PUBLIC_URL'));
$result = $content->enableNotificationsForAllPublished(null);
fwrite(STDOUT, 'republished: ' . count($result['republished']) . ($result['republished'] ? ' (' . implode(', ', $result['republished']) . ')' : '') . "\n");
fwrite(STDOUT, 'flag set in pending edit only: ' . count($result['draftOnly']) . ($result['draftOnly'] ? ' (' . implode(', ', $result['draftOnly']) . ')' : '') . "\n");
