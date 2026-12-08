<?php
declare(strict_types=1);

// Publishes a curated post collection (backend/data/posts_collection.json, built by
// tools/build_posts_collection.py). Each post gets a stable id derived from its key, so a re-run never
// duplicates and never touches a post the editor has since edited, archived or deleted.
// Usage: WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/publish-collection.php [file]
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\ContentService;
use Wadhakkir\Db;
use Wadhakkir\Env;

$file = $argv[1] ?? __DIR__ . '/../data/posts_collection.json';
$env = Env::load();
$content = new ContentService(Db::connect($env), $env->get('APP_PUBLIC_URL'));
$result = $content->publishCollection(json_decode((string) file_get_contents($file), true) ?: [], null);
fwrite(STDOUT, 'published: ' . count($result['published']) . ', already present or removed: ' . count($result['skipped']) . "\n");
