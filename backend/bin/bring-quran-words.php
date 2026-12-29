<?php
declare(strict_types=1);

// Brings the words of all 6,236 ayat ahead of time, so that no phone waits for the source.
//   usage: bring-quran-words.php [--works=maani,eerab,tasreef] [--pause=1.0] [--hours=22-6] [--limit=N]
// One request at a time with a pause, and only in the given hours of Cairo. It can be stopped at any time and goes on where it was:
// what is kept already is passed over. After 20 silent answers in a row it ends.
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\QuranTexts;
use Wadhakkir\QuranText;

$o = getopt('', ['works:', 'pause:', 'hours:', 'limit:']);
$works = array_values(array_intersect(explode(',', $o['works'] ?? 'maani,eerab,tasreef'), QuranTexts::BY_AYAH));
$pause = max(0.5, (float) ($o['pause'] ?? 1.0));
$limit = (int) ($o['limit'] ?? PHP_INT_MAX);
[$from, $to] = array_map('intval', explode('-', $o['hours'] ?? '22-6'));
$open = function () use ($from, $to): bool {
    $h = (int) (new DateTime('now', new DateTimeZone('Africa/Cairo')))->format('G');
    return $from === $to || ($from < $to ? $h >= $from && $h < $to : $h >= $from || $h < $to);
};

$texts = App::build(Env::load())->quran;
$asked = 0;
$silent = 0;
foreach ($works as $work) {
    $ready = 0;
    for ($s = 1; $s <= 114; $s++) {
        for ($a = 1; $a <= QuranText::count($s); $a++) {
            if ($texts->hasWords($work, $s, $a)) {
                $ready++;
                continue;
            }
            if ($asked >= $limit) {
                fwrite(STDOUT, "$work: $ready ayat, stopped at $s:$a after $asked requests\n");
                exit(0);
            }
            while (!$open()) {
                sleep(60);
            }
            $asked++;
            if ($texts->ayahWords($work, $s, $a) === null) {
                fwrite(STDERR, "$work $s:$a: silent\n");
                if (++$silent >= 20) {
                    fwrite(STDERR, "the source is silent; run this again later\n");
                    exit(1);
                }
                sleep(30);
                continue;
            }
            $silent = 0;
            $ready++;
            usleep((int) ($pause * 1000000));
        }
        fwrite(STDOUT, gmdate('H:i:s') . " $work: surah $s, $ready ayat kept\n");
    }
}
$counts = $texts->counts();
foreach ($works as $work) {
    fwrite(STDOUT, "$work: " . ($counts[$work] ?? 0) . " words kept\n");
}
