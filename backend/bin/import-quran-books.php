<?php
declare(strict_types=1);

// Fills the books of the Quran page from files, so that no source is asked for them any more.
//   usage: import-quran-books.php <folder> [--works=saadi,katheer,...] [--check]
// The folder holds <work>.jsonl.gz as tools/export_quran_books.py writes them. Each book is replaced in one transaction: a file that is cut
// off, or that has not exactly the places of our text, changes nothing. --check only compares the files with what is kept.
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\QuranTexts;

$folder = rtrim((string) ($argv[1] ?? ''), '/');
$wanted = null;
$isCheck = in_array('--check', $argv, true);
foreach ($argv as $a) {
    if (strpos($a, '--works=') === 0) {
        $wanted = explode(',', substr($a, 8));
    }
}
if (!is_dir($folder)) {
    fwrite(STDERR, "usage: import-quran-books.php <folder> [--works=...] [--check]\n");
    exit(2);
}
$app = App::build(Env::load());
$failed = 0;
foreach (array_keys(QuranTexts::WORKS) as $work) {
    $file = "$folder/$work.jsonl.gz";
    if (!is_file($file) || ($wanted !== null && !in_array($work, $wanted, true))) {
        continue;
    }
    try {
        $r = $isCheck ? $app->quran->compareWithFile($work, $file) : $app->quran->fillFromFile($work, $file);
        fwrite(STDOUT, sprintf("%-13s %s\n", $work, $r));
    } catch (RuntimeException $e) {
        $failed++;
        fwrite(STDERR, sprintf("%-13s not changed: %s\n", $work, $e->getMessage()));
    }
}
exit($failed === 0 ? 0 : 1);
