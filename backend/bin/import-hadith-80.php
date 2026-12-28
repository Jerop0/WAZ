<?php
declare(strict_types=1);

// Version 1.1.0: archives الأربعون النووية and الأربعون القدسية (nothing is deleted) and publishes the owner's 80 hadiths of
// data/hadith_80.json, letter by letter. Safe to run again: a hadith that is already here is left as it is, also when it
// was edited or archived in the dashboard.   Usage: WADHAKKIR_ENV=... php bin/import-hadith-80.php [--apply]
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;

$apply = in_array('--apply', $argv, true);
$content = App::build(Env::load())->content;
$result = $content->replaceHadithLibrary(json_decode((string) file_get_contents(__DIR__ . '/../data/hadith_80.json'), true) ?: [], $apply);
fwrite(STDOUT, ($apply ? '' : 'dry run: ') . json_encode($result) . "\n");
