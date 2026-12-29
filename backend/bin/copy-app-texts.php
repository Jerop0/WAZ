<?php
declare(strict_types=1);

// Copies the texts that are only inside the app to backend/data/app/, letter by letter, so the dashboard can show them for
// approval. Run it after changing one of these files in the app; a test fails while the two differ.
// Usage: php bin/copy-app-texts.php
$assets = __DIR__ . '/../../app/src/main/assets';
$to = __DIR__ . '/../data/app';
foreach (['adhkar/hisn_full.json', 'adhkar/adhkar.json', 'adhkar/benefits.json', 'adhkar/meanings.json', 'fasting/guide.json', 'fasting/sources.json',
    'hadith/types.json', 'prayer_learning/lessons.json'] as $file) {
    $target = $to . '/' . str_replace('/', '_', $file);
    if (!copy("$assets/$file", $target)) {
        fwrite(STDERR, "could not copy $file\n");
        exit(1);
    }
    fwrite(STDOUT, basename($target) . "\n");
}
