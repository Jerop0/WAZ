<?php
declare(strict_types=1);

// Brings the two books of QuranEnc ahead of time, so that no phone waits for them.
//   usage: bring-quran-texts.php [--works=moyassar,seraj] [--limit=N requests] [--report]
// The books of «سورة» are never collected by requests: they come from whole files (bin/import-quran-books.php). QuranEnc gives a whole sura at
// once, so a book is 114 requests. One at a time, shared with what readers ask for, who go first (src/QuranTexts.php). --report only counts.
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\QuranTexts;

const ORDER = ['moyassar', 'seraj'];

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
    for ($s = 1; $s <= 114; $s++) {
        $missing = $texts->missing($work, $s);
        if ($missing !== []) {
            $bring($work, (string) $s, function () use ($texts, $work, $s, $missing) { return $texts->bringOne($work, "$s:{$missing[0]}"); });
        }
        fwrite(STDOUT, gmdate('H:i:s') . " $work: surah $s, $asked requests\n");
    }
}
$report();
