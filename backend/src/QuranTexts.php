<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * Tafsir, words and translations of the Quran page.
 *   GET /api/v1/quran-text/{work}/{surah}[/{ayah}[/{word}]]    one text
 *   GET /api/v1/quran-text/{work}/page/{n}                     one page of the Mushaf
 *   GET /api/v1/quran-words/{work}/{surah}/{ayah}              every word of one ayah in one of the books of words
 *   GET /api/v1/quran-pack/{work}/{surah|all}                  everything kept of one book for a surah (gzip, a head and one line for each text)
 *   GET /api/v1/quran-works                                    the books and translations that are on
 *   GET /api/v1/quran-image/{surah}/{ayah}/{word}              the picture of a word
 *   GET /api/v1/quran-voices[/{id}]                            the recitations that are on, and the times of the words of one
 *
 * The phone asks only this server, so no outside site learns what a person reads. A text is asked from its source once,
 * one request at a time for each source, and kept exactly as it came, with its book, version and date. A source that does
 * not answer gives an error and never another text. A book that was filled from its whole file (bin/import-quran-books.php) is
 * complete: its source is never asked again.
 */
final class QuranTexts
{
    public const SURAH = 'https://dev.surahapp.com/api/v1';
    public const ENC = 'https://quranenc.com/api/v1';

    /** name => [source, kind of place, path, the name of the book as it is shown] */
    public const WORKS = [
        'mokhtasar' => ['surah', 'aya', 'aya/tafsir-mokhtasar', 'المختصر في تفسير القرآن الكريم، مركز تفسير للدراسات القرآنية'],
        'moyassar' => ['enc', 'aya', 'arabic_moyassar', 'التفسير الميسر، مجمع الملك فهد لطباعة المصحف الشريف'],
        'saadi' => ['surah', 'aya', 'aya/tafsir-saadi', 'تفسير السعدي، دار ابن الجوزي'],
        'katheer' => ['surah', 'aya', 'aya/tafsir-katheer', 'تفسير ابن كثير، دار ابن الجوزي'],
        'tabary' => ['surah', 'aya', 'aya/tafsir-tabary', 'تفسير الطبري'],
        'baghawy' => ['surah', 'aya', 'aya/tafsir-baghawy', 'تفسير البغوي'],
        'nozool' => ['surah', 'aya', 'aya/ayat-nozool', 'صحيح أسباب النزول، إبراهيم محمد العلي'],
        'tajweed' => ['surah', 'aya', 'aya/tajweed-aya', 'أحكام التجويد في كلمات العزيز الحميد، أحمد الطويل'],
        'eerab-aya' => ['surah', 'aya', 'aya/eerab-word-aya', 'إعراب القرآن الكريم، مركز تفسير للدراسات القرآنية'],
        'eerab-full' => ['surah', 'aya', 'aya/eerab-aya', 'النهج القويم في إعراب القرآن الكريم، روعة محمد ناجي، دار الكتب العلمية'],
        'seraj' => ['enc', 'aya', 'arabic_seraj', 'السراج في بيان غريب القرآن'],
        'maani' => ['surah', 'word', 'word/meaning-word-oldv', 'معاني الكلمات، الفريق العلمي بمركز تفسير، الإصدار الأول'],
        'eerab' => ['surah', 'word', 'word/eerab-word', 'إعراب القرآن الكريم، مركز تفسير للدراسات القرآنية'],
        'tasreef' => ['surah', 'word', 'word/word-tasreef', 'تصريف كلمات القرآن'],
        'qeraat' => ['surah', 'word', 'word/word-qeraat', 'بيان القراءات'],
        'pic' => ['surah', 'word', 'word/word-pic', 'الصور في القرآن الكريم'],
        'amaaken' => ['surah', 'word', 'word/amaaken-words', 'الأماكن في القرآن الكريم'],
        'fawaed' => ['surah', 'page', 'page/fawaed-page', 'مختصر الفوائد'],
        'names' => ['surah', 'sura', 'sura/asmaa-sowar', 'أسماء سور القرآن وفضائلها'],
        'fadael' => ['surah', 'sura', 'sura/fadael-sowar', 'الأحاديث الواردة في فضائل سور القرآن الكريم، دراسة ونقد، إبراهيم علي السيد علي عيسى، دار السلام'],
        'nozool-sowar' => ['surah', 'sura', 'sura/nozool-sowar', 'المكي والمدني في القرآن الكريم، عبد الرزاق حسين أحمد'],
        'makki' => ['surah', 'sura', 'sura/makiyu_madaniu_Falih', 'المكي والمدني من السور والآيات، محمد بن عبد العزيز الفالح'],
        'adad' => ['surah', 'sura', 'sura/adad_ayat-sowar', 'البيان في عد آي القرآن، أبو عمرو الداني'],
        'adad-fn' => ['surah', 'sura', 'sura/adad_ayat-sowar_fn', 'حسن المدد في معرفة فن العدد، برهان الدين الجعبري'],
    ];

    /** The books of words whose source answers a whole ayah in one request: {ayah}/1/{number of words}. */
    public const BY_AYAH = ['maani', 'eerab', 'tasreef', 'qeraat', 'amaaken'];

    /** The source allows 60 requests a minute and answers 500 above that: we ask at most 30, and rest after a refusal. */
    private const GAP = 2.0;
    private const REST = 70;
    /** A reader waits this long for the turn, and is then told to come back: the workers of the server are few. */
    private const TURN_SECONDS = 8;
    public const RANGE = 20;

    public const AUDIO = 'https://everyayah.com/data';
    private const VOICES = __DIR__ . '/../data/quran_voices';
    private const NOTHING_AGAIN_DAYS = 30;
    private const LIST_HOURS = 168;

    /** @var PDO */
    private $pdo;
    /** @var callable(string):array{0:int,1:string} status and body; status 0 when the source was not reached */
    private $fetch;
    /** @var array<string,array<string,mixed>>|null */
    private $settings = null;
    /** @var float seconds between two requests to one source */
    private $gap;
    /** @var bool the collector lets readers go first */
    private $isCollector = false;

    public function __construct(PDO $pdo, ?callable $fetch = null, ?float $gap = null)
    {
        $this->gap = $gap ?? ($fetch === null ? self::GAP : 0.0);
        $this->pdo = $pdo;
        $this->fetch = $fetch ?? [self::class, 'overHttps'];
    }

    /** @return array{0:int,1:string} */
    public static function overHttps(string $url): array
    {
        $body = @file_get_contents($url, false, stream_context_create(['http' => [
            'timeout' => 20, 'ignore_errors' => true, 'follow_location' => 0, 'header' => "Accept: application/json\r\nUser-Agent: wadhakkir-server\r\n",
        ]]), 0, 16 * 1024 * 1024);
        $status = isset($http_response_header[0]) && preg_match('#^HTTP/\S+ (\d{3})#', $http_response_header[0], $m) ? (int) $m[1] : 0;
        return [$body === false ? 0 : $status, (string) $body];
    }

    /** @return array<string,mixed> */
    public function setting(string $name): array
    {
        if ($this->settings === null) {
            $this->settings = [];
            foreach ($this->pdo->query('SELECT * FROM quran_sources')->fetchAll() as $r) {
                $this->settings[$r['name']] = $r;
            }
        }
        return $this->settings[$name] ?? ['name' => $name, 'is_on' => 1, 'address' => '', 'version' => '', 'ok_at' => null, 'failed_at' => null];
    }

    /** @param array<string,mixed> $values */
    public function change(string $name, array $values): void
    {
        $cols = array_intersect_key($values, array_flip(['is_on', 'address', 'version', 'ok_at', 'failed_at']));
        $this->pdo->prepare('INSERT INTO quran_sources (name, ' . implode(', ', array_keys($cols)) . ') VALUES (?' . str_repeat(', ?', count($cols)) . ')
            ON DUPLICATE KEY UPDATE ' . implode(', ', array_map(function ($c) { return "$c = VALUES($c)"; }, array_keys($cols))))
            ->execute(array_merge([$name], array_values($cols)));
        $this->settings = null;
    }

    public function address(string $source): string
    {
        $own = (string) $this->setting('source:' . $source)['address'];
        return rtrim($own !== '' ? $own : ($source === 'enc' ? self::ENC : self::SURAH), '/');
    }

    public function isOn(string $work): bool
    {
        return (int) $this->setting($work)['is_on'] === 1;
    }

    /** @return array{0:string,1:string,2:string,3:string}|null a book, or a translation written «tr-{key}» */
    private function work(string $work): ?array
    {
        if (isset(self::WORKS[$work])) {
            return self::WORKS[$work];
        }
        if (preg_match('/^tr-([a-z0-9_]{3,40})$/', $work, $m)) {
            foreach ($this->translations() as $t) {
                if ($t['key'] === $m[1]) {
                    return ['enc', 'aya', $m[1], (string) $t['title']];
                }
            }
        }
        return null;
    }

    /** @return array<int,array<string,mixed>> the recitations whose words have times, as data/quran_voices/voices.json lists them */
    public static function voices(): array
    {
        static $voices = null;
        return $voices ?? $voices = json_decode((string) file_get_contents(self::VOICES . '/voices.json'), true)['voices'];
    }

    private function voiceAnswer(string $id, Request $req): Response
    {
        if ($id === '') {
            $list = [];
            foreach (self::voices() as $v) {
                if ($this->isOn('voice:' . $v['id'])) {
                    $own = (string) $this->setting('source:audio')['address'];
                    $list[] = ['id' => $v['id'], 'name' => $v['name'], 'style' => $v['style'], 'audio' => $own === '' ? $v['audio'] : str_replace(self::AUDIO, rtrim($own, '/'), $v['audio'])];
                }
            }
            $list = ['voices' => $list, 'more' => $this->isOn('source:mp3quran')];
            return Response::json(200, $list)->withEtag('"' . md5((string) json_encode($list)) . '"', $req);
        }
        foreach (self::voices() as $v) {
            $file = self::VOICES . '/' . $v['word_times'];
            if ($v['id'] === $id && $this->isOn('voice:' . $id) && is_file($file)) {
                $r = (new Response(200, ['Content-Type' => 'application/gzip'], (string) file_get_contents($file)))->withEtag('"' . md5_file($file) . '"', $req);
                $r->headers['Cache-Control'] = 'public, max-age=2592000';
                return $r;
            }
        }
        return Response::json(404, ['error' => 'not_found']);
    }

    /** The picture itself: the phone never asks the site it lies on. */
    private function image(string $place): Response
    {
        $row = $this->text('pic', self::WORKS['pic'], $place);
        if ($row === null) {
            return Response::json(503, ['error' => 'source_silent'], ['Retry-After' => '30']);
        }
        $kept = (int) $row['found'] === 1 ? $this->stored('picture', $place) : null;
        if ((int) $row['found'] === 0 || !$this->isOn('pic')) {
            return Response::json(404, ['error' => 'nothing_here']);
        }
        if ($kept === null) {
            $url = strtok((string) $row['body'], "\n");
            // Only from the source itself, whatever its answer says.
            if (!preg_match('#^https://([a-z0-9-]+\.)*(surahpedia|surahapp)\.com/#', (string) $url)) {
                return Response::json(404, ['error' => 'nothing_here']);
            }
            [$status, $data] = ($this->fetch)((string) $url);
            if ($status !== 200 || self::pictureType($data) === null) {
                return Response::json(503, ['error' => 'source_silent'], ['Retry-After' => '30']);
            }
            $kept = $this->keep('picture', $place, true, base64_encode($data), '', '');
        }
        $data = (string) base64_decode((string) $kept['body']);
        return new Response(200, ['Content-Type' => (string) self::pictureType($data), 'Cache-Control' => 'public, max-age=2592000'], $data);
    }

    private static function pictureType(string $data): ?string
    {
        if (strncmp($data, "\xFF\xD8\xFF", 3) === 0) {
            return 'image/jpeg';
        }
        if (strncmp($data, "\x89PNG", 4) === 0) {
            return 'image/png';
        }
        return substr($data, 0, 4) === 'RIFF' && substr($data, 8, 4) === 'WEBP' ? 'image/webp' : null;
    }

    public function handle(string $path, Request $req): ?Response
    {
        if (preg_match('#^/api/v1/quran-voices(?:/([A-Za-z0-9_-]{3,60}))?$#', $path, $m)) {
            return $this->voiceAnswer($m[1] ?? '', $req);
        }
        if (preg_match('#^/api/v1/quran-image/(\d{1,3})/(\d{1,3})/(\d{1,3})$#', $path, $m)) {
            $place = self::place('word', 0, (int) $m[1], (int) $m[2], (int) $m[3]);
            return $place === null ? Response::json(404, ['error' => 'not_found']) : $this->image($place);
        }
        if (preg_match('#^/api/v1/quran-words/([a-z]{3,20})/(\d{1,3})/(\d{1,3})$#', $path, $m)) {
            return $this->wordsAnswer($m[1], (int) $m[2], (int) $m[3], $req);
        }
        if (preg_match('#^/api/v1/quran-pack/([a-z-]{3,20})/(all|\d{1,3})$#', $path, $m)) {
            return $this->packAnswer($m[1], $m[2], $req);
        }
        if ($path === '/api/v1/quran-works') {
            $works = [];
            foreach (self::WORKS as $name => $w) {
                if ($this->isOn($name)) {
                    $works[] = ['work' => $name, 'place' => $w[1], 'title' => $w[3]];
                }
            }
            $list = ['works' => $works, 'translations' => array_values(array_filter($this->translations(), function ($t) { return $this->isOn('tr-' . $t['key']); }))];
            return Response::json(200, $list)->withEtag('"' . md5((string) json_encode($list)) . '"', $req);
        }
        if (!preg_match('#^/api/v1/quran-text/([a-z0-9_-]{3,48})/(?:page/(\d{1,3})|(\d{1,3})(?:/(\d{1,3})(?:/(\d{1,3}))?)?)$#', $path, $m)) {
            return null;
        }
        $m += [2 => '', 3 => '', 4 => '', 5 => ''];
        $work = $this->work($m[1]);
        if ($work === null || !$this->isOn($m[1])) {
            return Response::json(404, ['error' => 'not_found']);
        }
        $place = self::place($work[1], (int) $m[2], (int) $m[3], (int) $m[4], (int) $m[5]);
        if ($place === null) {
            return Response::json(404, ['error' => 'not_found']);
        }
        $row = $this->text($m[1], $work, $place);
        if ($row === null) {
            return Response::json(503, ['error' => 'source_silent'], ['Retry-After' => '30']);
        }
        if ((int) $row['found'] === 0) {
            return Response::json(404, ['error' => 'nothing_here'])->withEtag('"none"', null);
        }
        $r = Response::json(200, [
            'work' => $m[1], 'place' => $place, 'text' => $m[1] === 'pic' ? '/api/v1/quran-image/' . str_replace(':', '/', $place) : $row['body'], 'word' => $row['word'], 'book' => $work[3],
            'publisher' => self::publisher($work[0]),
            'version' => $row['version'], 'date' => substr((string) $row['fetched_at'], 0, 10),
        ])->withEtag('"' . md5($row['body'] . $row['version']) . '"', $req);
        $r->headers['Cache-Control'] = 'public, max-age=86400';
        return $r;
    }

    /** Every word of an ayah that the book speaks about. A word that is missing in the list has nothing there. */
    private function wordsAnswer(string $work, int $surah, int $ayah, Request $req): Response
    {
        if (!in_array($work, self::BY_AYAH, true) || !$this->isOn($work) || self::place('aya', 0, $surah, $ayah, 0) === null) {
            return Response::json(404, ['error' => 'not_found']);
        }
        $rows = $this->ayahWords($work, $surah, $ayah);
        if ($rows === null) {
            return Response::json(503, ['error' => 'source_silent'], ['Retry-After' => '30']);
        }
        $words = [];
        foreach ($rows as $n => $row) {
            if ((int) $row['found'] === 1) {
                $words[] = ['n' => $n, 'word' => $row['word'], 'text' => $row['body']];
            }
        }
        $answer = ['work' => $work, 'place' => "$surah:$ayah", 'book' => self::WORKS[$work][3], 'publisher' => 'مركز تفسير للدراسات القرآنية (تطبيق سورة)', 'words' => $words];
        $r = Response::json(200, $answer)->withEtag('"' . md5((string) json_encode($answer)) . '"', $req);
        $r->headers['Cache-Control'] = 'public, max-age=86400';
        return $r;
    }

    /**
     * The words 1..n of an ayah, from here or in one request from the source.
     * @return array<int,array<string,mixed>>|null null when the source did not answer
     */
    public function ayahWords(string $work, int $surah, int $ayah): ?array
    {
        $count = QuranText::wordCount($surah, $ayah);
        $kept = $this->storedWords($work, $surah, $ayah, $count);
        if (count($kept) === $count) {
            return $kept;
        }
        if (!$this->takeTurn('surah')) {
            return null;
        }
        try {
            $kept = $this->storedWords($work, $surah, $ayah, $count);
            if (count($kept) === $count) {
                return $kept;
            }
            [$status, $d] = $this->ask('surah', self::WORKS[$work][2] . "/$surah/$ayah/1/$count");
            if ($status === 0) {
                return null;
            }
            // An ayah of one word comes as a single object and not as a list.
            $list = $status !== 200 ? [] : (isset($d['word_number']) ? [$d] : $d);
            $came = [];
            foreach ($list as $w) {
                if (is_array($w) && isset($w['word_number'])) {
                    $came[(int) $w['word_number']] = $w;
                }
            }
            for ($n = 1; $n <= $count; $n++) {
                $content = is_string($came[$n]['content'] ?? null) ? $came[$n]['content'] : '';
                $kept[$n] = $this->keep($work, "$surah:$ayah:$n", trim($content) !== '', $content, (string) ($came[$n]['word'] ?? ''), '');
            }
            ksort($kept);
            return $kept;
        } finally {
            $this->endTurn('surah');
        }
    }

    private const FROM_FILE = 'file';

    /** Every place of this book came from its whole file, also those that have nothing. */
    public function isFilled(string $work): bool
    {
        return $this->setting($work)['version'] === self::FROM_FILE;
    }

    /** @return \Generator<string,array{0:string,1:string}> place => [text, word]; throws when the file does not have exactly the places of our text */
    private function placesOf(string $work, string $file): \Generator
    {
        $kind = self::WORKS[$work][1];
        $in = gzopen($file, 'rb');
        if ($in === false) {
            throw new \RuntimeException('the file cannot be read');
        }
        $seen = [];
        try {
            while (($line = gzgets($in)) !== false) {
                $d = substr($line, -1) === "\n" ? json_decode($line, true) : null;
                $place = is_array($d) ? (string) ($d['p'] ?? '') : '';
                $n = array_map('intval', explode(':', ltrim($place, 'p')));
                $known = $kind === 'page' ? self::place('page', $n[0], 0, 0, 0) : self::place($kind, 0, $n[0], $n[1] ?? 0, $n[2] ?? 0);
                $isWord = $kind !== 'word' || $n[2] <= QuranText::wordCount($n[0], $n[1]);
                if ($place === '' || $known !== $place || !$isWord || isset($seen[$place])) {
                    throw new \RuntimeException('line ' . (count($seen) + 1) . ' is not a place of our text');
                }
                $seen[$place] = true;
                yield $place => [(string) ($d['t'] ?? ''), (string) ($d['w'] ?? '')];
            }
        } finally {
            gzclose($in);
        }
        if (count($seen) !== self::placeCount($work, null)) {
            throw new \RuntimeException(count($seen) . ' places and not ' . self::placeCount($work, null));
        }
    }

    /** Replaces a book by its whole file, or changes nothing. */
    public function fillFromFile(string $work, string $file): string
    {
        $now = gmdate('Y-m-d H:i:s');
        $this->pdo->beginTransaction();
        try {
            $this->pdo->prepare('DELETE FROM quran_texts WHERE work = ? OR (work = \'pack\' AND place LIKE ?)')->execute([$work, $work . ':%']);
            $rows = [];
            $bytes = $n = $found = 0;
            $write = function () use (&$rows, &$bytes): void {
                if ($rows !== []) {
                    $this->pdo->prepare('INSERT INTO quran_texts (work, place, found, body, word, version, fetched_at) VALUES ' . implode(',', array_fill(0, count($rows), '(?,?,?,?,?,?,?)')))
                        ->execute(array_merge(...$rows));
                }
                $rows = [];
                $bytes = 0;
            };
            foreach ($this->placesOf($work, $file) as $place => [$text, $word]) {
                $has = trim($text) !== '';
                // Small enough for one packet of the database.
                if (count($rows) >= 500 || $bytes + strlen($text) > 2000000) {
                    $write();
                }
                $rows[] = [$work, $place, $has ? 1 : 0, $has ? $text : '', mb_substr($word, 0, 120), '', $now];
                $bytes += strlen($text);
                $n++;
                $found += $has ? 1 : 0;
            }
            $write();
            $this->change($work, ['version' => self::FROM_FILE]);
            $this->pdo->commit();
        } catch (\Throwable $e) {
            $this->pdo->rollBack();
            $this->settings = null;
            throw $e instanceof \RuntimeException && !$e instanceof \PDOException ? $e : new \RuntimeException('the database refused it', 0, $e);
        }
        return "$n places, $found with a text";
    }

    /** How many of the kept texts say the same as the file. */
    public function compareWithFile(string $work, string $file): string
    {
        $st = $this->pdo->prepare('SELECT place, MD5(body) FROM quran_texts WHERE work = ? AND found = 1');
        $st->execute([$work]);
        $kept = $st->fetchAll(PDO::FETCH_KEY_PAIR);
        $same = 0;
        $other = [];
        foreach ($this->placesOf($work, $file) as $place => [$text, $word]) {
            if (isset($kept[$place])) {
                if ($kept[$place] === md5($text)) {
                    $same++;
                } else {
                    $other[] = $place;
                }
            }
        }
        return count($kept) . " kept, $same the same" . ($other === [] ? '' : ', different: ' . implode(' ', array_slice($other, 0, 8)) . (count($other) > 8 ? ' and ' . (count($other) - 8) . ' more' : ''));
    }

    /** True when no request is needed for the words of this ayah. */
    public function hasWords(string $work, int $surah, int $ayah): bool
    {
        $count = QuranText::wordCount($surah, $ayah);
        return count($this->storedWords($work, $surah, $ayah, $count)) === $count;
    }

    /** @return array<int,array<string,mixed>> */
    private function storedWords(string $work, int $surah, int $ayah, int $count): array
    {
        // The places are named one by one, so that the primary key is used.
        $places = array_map(function ($n) use ($surah, $ayah) { return "$surah:$ayah:$n"; }, range(1, $count));
        $st = $this->pdo->prepare('SELECT * FROM quran_texts WHERE work = ? AND place IN (' . implode(',', array_fill(0, $count, '?')) . ')');
        $st->execute(array_merge([$work], $places));
        $out = [];
        foreach ($st->fetchAll() as $row) {
            if (!$this->isOld($work, $row)) {
                $out[(int) substr((string) strrchr($row['place'], ':'), 1)] = $row;
            }
        }
        ksort($out);
        return $out;
    }

    /** «Nothing here» is asked again after a while: a book may grow. @param array<string,mixed> $row */
    private function isOld(string $work, array $row): bool
    {
        return (int) $row['found'] === 0 && !$this->isFilled($work) && strtotime($row['fetched_at'] . ' UTC') < time() - self::NOTHING_AGAIN_DAYS * 86400;
    }

    /** The place as it is stored, or null when the Quran has no such place. */
    private static function place(string $kind, int $page, int $surah, int $ayah, int $word): ?string
    {
        if ($kind === 'page') {
            return $page >= 1 && $page <= 604 ? "p$page" : null;
        }
        if ($page || $surah < 1 || $surah > 114) {
            return null;
        }
        if ($kind === 'sura') {
            return $ayah ? null : (string) $surah;
        }
        if ($ayah < 1 || $ayah > QuranText::count($surah)) {
            return null;
        }
        if ($kind === 'aya') {
            return $word ? null : "$surah:$ayah";
        }
        return $word >= 1 && $word <= 130 ? "$surah:$ayah:$word" : null;
    }

    /** @return array<string,mixed>|null the stored row */
    private function stored(string $work, string $place): ?array
    {
        $st = $this->pdo->prepare('SELECT * FROM quran_texts WHERE work = ? AND place = ?');
        $st->execute([$work, $place]);
        $row = $st->fetch();
        return $row === false || $this->isOld($work, $row) ? null : $row;
    }

    /**
     * @param array{0:string,1:string,2:string,3:string} $w
     * @return array<string,mixed>|null null when the source did not answer
     */
    private function text(string $work, array $w, string $place): ?array
    {
        $row = $this->stored($work, $place);
        if ($row !== null) {
            return $row;
        }
        // One request at a time to each source, whatever number of phones ask.
        if (!$this->takeTurn($w[0])) {
            return null;
        }
        try {
            return $this->stored($work, $place) ?? ($w[0] === 'enc' ? $this->fromEnc($work, $w, $place) : $this->fromSurah($work, $w, $place));
        } finally {
            $this->endTurn($w[0]);
        }
    }

    /** One request at a time to each source. A reader who waits is written down, so that the collector steps back. */
    private function takeTurn(string $source): bool
    {
        if (!$this->isCollector) {
            if ($this->restSeconds($source) > 0) {
                return false;
            }
            $this->setPace($source, 'phone_at', microtime(true));
        }
        $lock = $this->pdo->prepare('SELECT GET_LOCK(?, ?)');
        $lock->execute(['wdk-quran-' . $source, self::TURN_SECONDS]);
        $mine = (int) $lock->fetchColumn() === 1;
        $lock->closeCursor();
        return $mine;
    }

    private function endTurn(string $source): void
    {
        $this->pdo->prepare('DO RELEASE_LOCK(?)')->execute(['wdk-quran-' . $source]);
    }

    /** @return array{next_at:float,rest_until:float,phone_at:float} */
    private function pace(string $source): array
    {
        $st = $this->pdo->prepare('SELECT next_at, rest_until, phone_at FROM quran_pace WHERE source = ?');
        $st->execute([$source]);
        return array_map('floatval', $st->fetch(PDO::FETCH_ASSOC) ?: ['next_at' => 0, 'rest_until' => 0, 'phone_at' => 0]);
    }

    private function setPace(string $source, string $what, float $at): void
    {
        $this->pdo->prepare("INSERT INTO quran_pace (source, $what) VALUES (?, ?) ON DUPLICATE KEY UPDATE $what = VALUES($what)")->execute([$source, sprintf('%.3F', $at)]);
    }

    /** How long the source still rests after it refused. */
    public function restSeconds(string $source): int
    {
        return (int) ceil(max(0.0, $this->pace($source)['rest_until'] - microtime(true)));
    }

    /** True when a reader asked the source a moment ago. */
    public function readerWaits(string $source): bool
    {
        return $this->pace($source)['phone_at'] > microtime(true) - 3;
    }

    public function asCollector(): self
    {
        $this->isCollector = true;
        return $this;
    }

    /** How many places a book has in a surah (or, with null, in the whole Quran). */
    public static function placeCount(string $work, ?int $surah): int
    {
        $kind = self::WORKS[$work][1];
        if ($kind === 'page' || $kind === 'sura') {
            return $kind === 'page' ? 604 : 114;
        }
        $n = 0;
        foreach ($surah === null ? range(1, 114) : [$surah] as $s) {
            $ayat = QuranText::count($s);
            $n += $kind === 'aya' ? $ayat : array_sum(array_map(function ($a) use ($s) { return QuranText::wordCount($s, $a); }, range(1, $ayat)));
        }
        return $n;
    }

    /** @return array<int,int> the ayat of a surah (or the pages, or the surahs when $surah is null) that are not kept yet */
    public function missing(string $work, ?int $surah): array
    {
        $kind = self::WORKS[$work][1];
        $before = $kind === 'aya' ? $surah . ':' : ($kind === 'page' ? 'p' : '');
        $st = $this->pdo->prepare('SELECT place, found, fetched_at FROM quran_texts WHERE work = ? AND place LIKE ?');
        $st->execute([$work, $before . '%']);
        $have = [];
        foreach ($st->fetchAll() as $row) {
            if (!$this->isOld($work, $row)) {
                $have[] = (int) substr($row['place'], strlen($before));
            }
        }
        return array_values(array_diff(range(1, self::placeCount($work, $surah)), $have));
    }

    /** The missing places as ranges without gaps, each short enough for one request. @return array<int,array{0:int,1:int}> */
    public function missingRanges(string $work, ?int $surah): array
    {
        $out = [];
        foreach ($this->missing($work, $surah) as $n) {
            $last = count($out) - 1;
            if ($last >= 0 && $out[$last][1] === $n - 1 && $n - $out[$last][0] < self::RANGE) {
                $out[$last][1] = $n;
            } else {
                $out[] = [$n, $n];
            }
        }
        return $out;
    }

    /**
     * Brings ayat $from..$to of a surah, or pages $from..$to, in one request.
     * @return bool false when the source did not answer: nothing is kept then
     */
    public function bringRange(string $work, ?int $surah, int $from, int $to): bool
    {
        $w = self::WORKS[$work];
        $isPage = $w[1] === 'page';
        if (!$this->takeTurn($w[0])) {
            return false;
        }
        try {
            [$status, $d] = $this->ask($w[0], $w[2] . ($isPage ? '' : "/$surah") . "/$from" . ($to > $from ? "/$to" : ''));
            if ($status === 0) {
                return false;
            }
            $number = $isPage ? 'page_number' : 'aya_number';
            $came = [];
            foreach ($status !== 200 ? [] : (isset($d[$number]) ? [$d] : $d) as $one) {
                if (is_array($one) && isset($one[$number])) {
                    $came[(int) $one[$number]] = $one['content'] ?? '';
                }
            }
            if ($status === 200 && $came === []) {
                return false;
            }
            for ($n = $from; $n <= $to; $n++) {
                $body = self::bodyOf($came[$n] ?? '');
                $this->keep($work, $isPage ? "p$n" : "$surah:$n", trim($body) !== '', $body, '', '');
            }
            return true;
        } finally {
            $this->endTurn($w[0]);
        }
    }

    /** Brings one text. @return bool false when the source did not answer */
    public function bringOne(string $work, string $place): bool
    {
        return $this->text($work, self::WORKS[$work], $place) !== null;
    }

    /** A page or a picture may come as a list. @param mixed $content */
    private static function bodyOf($content): string
    {
        return is_array($content) ? implode("\n", array_filter($content, 'is_string')) : (string) $content;
    }

    /** Only what is kept: this answer never waits for a source. */
    private function packAnswer(string $work, string $part, Request $req): Response
    {
        $kind = self::WORKS[$work][1] ?? '';
        $whole = $kind === 'page' || $kind === 'sura';
        $surah = (int) $part;
        if ($kind === '' || $work === 'pic' || !$this->isOn($work) || $whole !== ($part === 'all') || (!$whole && ($surah < 1 || $surah > 114))) {
            return Response::json(404, ['error' => 'not_found']);
        }
        $like = $whole ? '%' : "$surah:%";
        $st = $this->pdo->prepare('SELECT COUNT(*) n, COALESCE(SUM(found), 0) f, MAX(fetched_at) t FROM quran_texts WHERE work = ? AND place LIKE ?');
        $st->execute([$work, $like]);
        $sign = $st->fetch(PDO::FETCH_ASSOC);
        $version = substr(md5(implode('|', $sign) . '|2'), 0, 32);
        $place = $work . ':' . $part;
        $st = $this->pdo->prepare("SELECT body FROM quran_texts WHERE work = 'pack' AND place = ? AND version = ?");
        $st->execute([$place, $version]);
        $packed = $st->fetchColumn();
        if ($packed === false) {
            $st = $this->pdo->prepare('SELECT place, found, word, body, version FROM quran_texts WHERE work = ? AND place LIKE ?');
            $st->execute([$work, $like]);
            $isComplete = (int) $sign['n'] >= self::placeCount($work, $whole ? null : $surah);
            $plain = JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES;
            $texts = [];
            $none = [];
            foreach ($st->fetchAll() as $row) {
                if ((int) $row['found'] === 1) {
                    // The place stands first in its line: a phone finds it without reading the others.
                    $texts[] = json_encode(array_filter(['p' => $row['place'], 'w' => $row['word'], 't' => $row['body'], 'v' => $row['version']], 'strlen'), $plain);
                } elseif (!$isComplete) {
                    $none[] = $row['place'];
                }
            }
            $w = self::WORKS[$work];
            // In a complete pack a place that is missing has nothing; otherwise «none» names those that are known to have nothing.
            $packed = base64_encode((string) gzencode(json_encode([
                'work' => $work, 'part' => $part, 'book' => $w[3], 'publisher' => self::publisher($w[0]), 'complete' => $isComplete, 'none' => $none,
            ], $plain) . "\n" . implode("\n", $texts), 6));
            $this->keep('pack', $place, true, $packed, '', $version);
        }
        $r = (new Response(200, ['Content-Type' => 'application/gzip'], (string) base64_decode((string) $packed)))->withEtag('"' . $version . '"', $req);
        $r->headers['Cache-Control'] = 'public, max-age=3600';
        return $r;
    }

    private static function publisher(string $source): string
    {
        return $source === 'enc' ? 'QuranEnc.com' : 'مركز تفسير للدراسات القرآنية (تطبيق سورة)';
    }

    /** @return array{0:int,1:mixed} */
    private function ask(string $source, string $path): array
    {
        $pace = $this->pace($source);
        if ($pace['rest_until'] > microtime(true)) {
            return [0, null];
        }
        usleep((int) (max(0.0, min($this->gap, $pace['next_at'] - microtime(true))) * 1000000));
        [$status, $body] = ($this->fetch)($this->address($source) . '/' . $path);
        $this->setPace($source, 'next_at', microtime(true) + $this->gap);
        if ($status === 429 || $status >= 500) {
            $this->setPace($source, 'rest_until', microtime(true) + self::REST);
        }
        $data = json_decode($body, true);
        // An error that comes with 200 is not an empty book.
        $answered = $status === 404 || $status === 200 && is_array($data) && !isset($data['error']);
        $this->change('source:' . $source, [$answered ? 'ok_at' : 'failed_at' => gmdate('Y-m-d H:i:s')]);
        return [$answered ? $status : 0, $data];
    }

    /** @param array{0:string,1:string,2:string,3:string} $w @return array<string,mixed>|null */
    private function fromSurah(string $work, array $w, string $place): ?array
    {
        [$status, $d] = $this->ask('surah', $w[2] . '/' . str_replace([':', 'p'], ['/', ''], $place));
        if ($status === 0) {
            return null;
        }
        $content = $status === 200 ? ($d['content'] ?? '') : '';
        if ($work === 'pic' && $status === 200) {
            // The pictures come as addresses, not as a text.
            $content = array_map(function ($p) { return (string) ($p['medium_url'] ?? $p['url'] ?? ''); }, is_array($d['media'] ?? null) ? $d['media'] : []);
        }
        $body = self::bodyOf($content);
        return $this->keep($work, $place, trim($body) !== '', $body, (string) ($d['word'] ?? ''), '');
    }

    /** QuranEnc gives a whole sura, so all its ayat are kept at once. @param array{0:string,1:string,2:string,3:string} $w @return array<string,mixed>|null */
    private function fromEnc(string $work, array $w, string $place): ?array
    {
        [$surah, $ayah] = array_map('intval', explode(':', $place));
        [$status, $d] = $this->ask('enc', "translation/sura/{$w[2]}/$surah");
        if ($status !== 200 || !isset($d['result']) || !is_array($d['result'])) {
            return null;
        }
        $version = '';
        foreach ($this->translations() as $t) {
            if ($t['key'] === $w[2]) {
                $version = (string) $t['version'];
            }
        }
        $wanted = null;
        foreach ($d['result'] as $r) {
            $text = (string) ($r['translation'] ?? '');
            $notes = trim((string) ($r['footnotes'] ?? ''));
            $row = $this->keep($work, $surah . ':' . (int) $r['aya'], trim($text) !== '', $text . ($notes === '' ? '' : "\n\n" . $notes), '', $version);
            if ((int) $r['aya'] === $ayah) {
                $wanted = $row;
            }
        }
        return $wanted;
    }

    /** @return array<string,mixed> */
    private function keep(string $work, string $place, bool $found, string $body, string $word, string $version): array
    {
        $row = ['work' => $work, 'place' => $place, 'found' => $found ? 1 : 0, 'body' => $found ? $body : '', 'word' => mb_substr($word, 0, 120), 'version' => $version, 'fetched_at' => gmdate('Y-m-d H:i:s')];
        $this->pdo->prepare('REPLACE INTO quran_texts (work, place, found, body, word, version, fetched_at) VALUES (?,?,?,?,?,?,?)')->execute(array_values($row));
        return $row;
    }

    /** @return array<int,array<string,string>> the list of QuranEnc, asked again every week */
    public function translations(): array
    {
        $st = $this->pdo->query("SELECT body, fetched_at FROM quran_texts WHERE work = 'list' AND place = 'enc'");
        $row = $st->fetch();
        if ($row !== false && strtotime($row['fetched_at'] . ' UTC') > time() - self::LIST_HOURS * 3600) {
            return json_decode($row['body'], true) ?: [];
        }
        [$status, $d] = $this->ask('enc', 'translations/list/?localization=ar');
        $old = $row !== false ? (json_decode($row['body'], true) ?: []) : [];
        if ($status !== 200 || empty($d['translations'])) {
            return $old;
        }
        $list = array_map(function ($t) {
            return ['key' => (string) $t['key'], 'title' => (string) $t['title'], 'language' => (string) $t['language_iso_code'],
                'direction' => (string) ($t['direction'] ?? 'ltr'), 'version' => (string) $t['version'], 'about' => (string) ($t['description'] ?? '')];
        }, $d['translations']);
        $this->keep('list', 'enc', true, (string) json_encode($list, JSON_UNESCAPED_UNICODE), '', '');
        // A new version of a translation replaces the old one: its terms ask for the newest.
        $before = array_column($old, 'version', 'key');
        foreach ($list as $t) {
            if (isset($before[$t['key']]) && $before[$t['key']] !== $t['version']) {
                $this->clear('tr-' . $t['key']);
            }
        }
        return $list;
    }

    /** «أفرغ ما حُفظ»: the next reader brings the text again. */
    public function clear(string $work): int
    {
        $st = $this->pdo->prepare('DELETE FROM quran_texts WHERE work = ?');
        $st->execute([$work]);
        $n = $st->rowCount();
        if ($work === 'pic') {
            $st->execute(['picture']);
        }
        return $n;
    }

    /** @return array<string,int> how many texts of each book are kept */
    public function counts(): array
    {
        return array_map('intval', $this->pdo->query("SELECT work, COUNT(*) FROM quran_texts WHERE found = 1 AND work NOT IN ('list', 'picture', 'pack') GROUP BY work")->fetchAll(PDO::FETCH_KEY_PAIR));
    }
}
