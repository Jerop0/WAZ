<?php
declare(strict_types=1);

// Loads the content that already ships inside the APK (posts, intentions, character items, bundled
// videos, 82 hadith) into the server database, so the dashboard shows and manages ALL of it.
// Idempotent: ids are deterministic, so re-running skips anything already imported.
//   php bin/import-legacy.php [--assets=/path/to/app/src/main/assets]
// The JSON files are generated from the app sources by tools/extract_legacy_content.py.
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\Uuid;

$assets = null;
foreach (array_slice($argv, 1) as $a) {
    if (strpos($a, '--assets=') === 0) {
        $assets = rtrim(substr($a, 9), '/');
    }
}
$app = App::build(Env::load());
$c = $app->content;
$posts = json_decode((string) file_get_contents(__DIR__ . '/../data/legacy_posts.json'), true);
$hadith = json_decode((string) file_get_contents(__DIR__ . '/../data/legacy_hadith.json'), true);
if (!is_array($posts) || !is_array($hadith)) {
    fwrite(STDERR, "data files missing or invalid\n");
    exit(1);
}

$added = ['topics' => 0, 'posts' => 0, 'videos' => 0, 'hadith' => 0];

foreach ($posts['topics'] as $t) {
    if ($c->topicRow($t['id']) === null) {
        $c->saveTopic(['topic_id' => $t['id'], 'title' => $t['title'], 'section' => $t['section'], 'sort_order' => $t['sortOrder']], null, true);
        $added['topics']++;
    }
    $row = $c->topicRow($t['id']);
    if ($row !== null && $row['status'] !== 'PUBLISHED') {
        $c->publishTopic($t['id'], '1.0', null);
    }
}

foreach ($posts['posts'] as $p) {
    $id = Uuid::fromName('post-' . $p['legacyLocalId']);
    if ($c->postRow($id) !== null) {
        continue;
    }
    $videoMedia = '';
    if (!empty($p['videoAsset'])) {
        if ($assets === null || !is_file($assets . '/' . $p['videoAsset'])) {
            fwrite(STDERR, "skipping bundled video (pass --assets=...): {$p['videoAsset']}\n");
            continue;
        }
        $tmp = tempnam(sys_get_temp_dir(), 'wdk');
        copy($assets . '/' . $p['videoAsset'], (string) $tmp);
        $videoMedia = $app->media->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $tmp, 'name' => basename($p['videoAsset'])], null);
        @unlink((string) $tmp);
        $added['videos']++;
    }
    $c->createPost([
        'topic_id' => $p['topic'], 'section' => $p['section'], 'type' => $p['type'], 'title' => $p['title'], 'body' => $p['body'],
        'category' => $p['category'] ?? '', 'language' => 'ar', 'source' => $p['source'] ?? '', 'author' => $p['author'] ?? '',
        'reference_text' => $p['reference'] ?? '', 'grade' => $p['grade'] ?? '', 'video_media_id' => $videoMedia,
        // Kept internally only (never published); these posts need an uploaded video or archiving.
        'video_url' => $p['videoUrl'] ?? '', 'notification_eligible' => !empty($p['notify']) ? 1 : 0, 'sort_order' => $p['sortOrder'],
    ], null, $id, (int) $p['legacyLocalId']);
    $c->publishPost($id, null, 'استيراد المحتوى المضمّن في التطبيق');
    $added['posts']++;
}

foreach ($hadith as $i => $h) {
    $id = Uuid::fromName('hadith-' . $i);
    if ($c->hadithRow($id) !== null) {
        continue;
    }
    $c->saveHadith(null, [
        'collection' => $h['collectionAr'], 'number_text' => $h['numberAr'] ?? '', 'text' => $h['textAr'], 'grade' => $h['gradeAr'] ?? '',
        'narrator' => $h['narratorAr'] ?? '', 'source' => $h['sourceAr'] ?? '', 'sort_order' => $i,
    ], null, $id);
    $c->publishHadith($id, null);
    $added['hadith']++;
}
fwrite(STDOUT, 'imported ' . json_encode($added) . ' ; manifest revision ' . $c->manifest()['revision'] . "\n");
