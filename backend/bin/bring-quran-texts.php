<?php
declare(strict_types=1);

// Brings the texts of the Quran page ahead of time, so that no phone waits for a source.
//   usage: bring-quran-texts.php [--works=maani,eerab,...] [--limit=N requests] [--report]
// One request at a time and at most 30 a minute, shared with what readers ask for, who go first (src/QuranTexts.php). After a refusal
// it rests and asks the same again. It can be stopped at any time and goes on where it was. --report only counts.
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\QuranTexts;
use Wadhakkir\QuranText;

const ORDER = ['maani', 'eerab', 'tasreef', 'qeraat', 'mokhtasar', 'moyassar', 'saadi', 'katheer', 'baghawy', 'tabary', 'seraj',
    'eerab-aya', 'eerab-full', 'tajweed', 'nozool', 'fawaed', 'names', 'fadael', 'nozool-sowar', 'makki', 'adad', 'adad-fn', 'amaaken'];

$o = getopt('', ['works:', 'limit:', 'report']);
$works = isset($o['works']) ? array_values(array_intersect(explode(',', $o['works']), ORDER)) : ORDER;
$limit = (int) ($o['limit'] ?? PHP_INT_MAX);
$app = App::build(Env::load());
$texts = $app->quran->asCollector();

$report = function () use ($app, $works): void {
    $st = $app->pdo->prepare('SELECT COUNT(*), COALESCE(SUM(found), 0) FROM quran_texts WHERE work = ?');
    foreach ($works as $work) {
        $st->execute([$work]);
        [$asked, $found] = $st->fetch(PDO::FETCH_NUM);
        $st->closeCursor();
        fwrite(STDOUT, sprintf("%-13s %6d of %6d places asked, %6d have a text\n", $work, $asked, QuranTexts::placeCount($work, null), $found));
    }
};
if (isset($o['report'])) {
    $report();
    exit(0);
}
// Two collectors would only wait for each other.
$only = $app->pdo->query("SELECT GET_LOCK('wdk-quran-collector', 0)");
if ((int) $only->fetchColumn() !== 1) {
    fwrite(STDERR, "another collector is at work\n");
    exit(1);
}
$only->closeCursor();

$asked = 0;
$bring = function (string $work, string $what, callable $ask) use ($texts, $limit, $report, &$asked): void {
    $source = QuranTexts::WORKS[$work][0];
    for ($silent = 0; $silent < 30; $silent++) {
        if ($asked >= $limit) {
            fwrite(STDOUT, "stopped before $work $what after $asked requests\n");
            $report();
            exit(0);
        }
        for ($i = 0; $i < 30 && $texts->readerWaits($source); $i++) {
            usleep(500000);
        }
        $asked++;
        if ($ask()) {
            return;
        }
        $rest = max(10, $texts->restSeconds($source));
        fwrite(STDERR, gmdate('H:i:s') . " $work $what: no answer, again in $rest s\n");
        sleep($rest);
    }
    fwrite(STDERR, "the source is silent; run this again later\n");
    exit(1);
};

foreach ($works as $work) {
    [$source, $kind] = QuranTexts::WORKS[$work];
    if ($kind === 'page') {
        foreach ($texts->missingRanges($work, null) as [$from, $to]) {
            $bring($work, "page $from", function () use ($texts, $work, $from, $to) { return $texts->bringRange($work, null, $from, $to); });
        }
        continue;
    }
    if ($kind === 'sura') {
        foreach ($texts->missing($work, null) as $s) {
            $bring($work, (string) $s, function () use ($texts, $work, $s) { return $texts->bringOne($work, (string) $s); });
        }
        continue;
    }
    for ($s = 1; $s <= 114; $s++) {
        if ($kind === 'word') {
            for ($a = 1; $a <= QuranText::count($s); $a++) {
                if (!$texts->hasWords($work, $s, $a)) {
                    $bring($work, "$s:$a", function () use ($texts, $work, $s, $a) { return $texts->ayahWords($work, $s, $a) !== null; });
                }
            }
        } elseif ($source === 'enc') {
            $missing = $texts->missing($work, $s);
            if ($missing !== []) {
                $bring($work, (string) $s, function () use ($texts, $work, $s, $missing) { return $texts->bringOne($work, "$s:{$missing[0]}"); });
            }
        } else {
            foreach ($texts->missingRanges($work, $s) as [$from, $to]) {
                $bring($work, "$s:$from", function () use ($texts, $work, $s, $from, $to) { return $texts->bringRange($work, $s, $from, $to); });
            }
        }
        fwrite(STDOUT, gmdate('H:i:s') . " $work: surah $s, $asked requests\n");
    }
}
$report();
