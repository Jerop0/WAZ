<?php
declare(strict_types=1);

namespace Wadhakkir;

/** The app's own Quran text (Tanzil, Uthmani). An ayah is chosen by surah and number and never typed. */
final class QuranText
{
    /** @var array<string,array<int,string>>|null */
    private static $text;
    /** @var array<int,string>|null */
    private static $names;

    /** @return array<int,string> surah number => name */
    public static function surahs(): array
    {
        if (self::$names === null) {
            self::$names = [];
            $rows = json_decode((string) file_get_contents(__DIR__ . '/../data/quran_surahs.json'), true);
            foreach ($rows as $row) {
                self::$names[(int) $row['n']] = (string) $row['name'];
            }
        }
        return self::$names;
    }

    public static function count(int $surah): int
    {
        return count(self::text()[(string) $surah] ?? []);
    }

    /** The number of words as the app counts them (MushafLayout.wordsOf): split at spaces, and the sign ۞ alone is not a word. */
    public static function wordCount(int $surah, int $number): int
    {
        static $hafs = null;
        $hafs = $hafs ?? json_decode((string) file_get_contents(__DIR__ . '/../data/quran_hafs20.json'), true);
        return count(array_diff(explode(' ', (string) $hafs[(string) $surah][$number - 1]), ['۞']));
    }

    /** @return array<string,array<int,string>> */
    private static function text(): array
    {
        if (self::$text === null) {
            self::$text = json_decode((string) file_get_contents(__DIR__ . '/../data/quran_uthmani.json'), true);
        }
        return self::$text;
    }

    /** One ayah as stored, without the basmala that the file puts before ayah 1 of the other surahs. */
    public static function ayah(int $surah, int $number): string
    {
        $all = self::text()[(string) $surah] ?? null;
        if ($all === null || !isset($all[$number - 1])) {
            throw new ValidationError('لا توجد آية بهذا الرقم في هذه السورة.');
        }
        $ayah = trim(str_replace('۞', '', (string) $all[$number - 1]));
        if ($number === 1 && $surah !== 1 && $surah !== 9) {
            $words = explode(' ', $ayah);
            if (count($words) > 4 && mb_substr($words[0], -4, null, 'UTF-8') === 'سْمِ') {
                $ayah = implode(' ', array_slice($words, 4));
            }
        }
        return $ayah;
    }

    /** The parts between the stopping marks of the ayah: a line shows whole parts only. @return array<int,string> */
    public static function parts(int $surah, int $number): array
    {
        $parts = preg_split('/[\x{06D6}-\x{06DB}]/u', self::ayah($surah, $number));
        return array_values(array_filter(array_map(function ($p) { return trim((string) preg_replace('/\s+/u', ' ', $p)); }, $parts), 'strlen'));
    }

    /** «﴿…﴾ [سورة: رقم]». @param int $from first part, 0-based @param int $to last part; -1 means the end */
    public static function line(int $surah, int $number, int $from = 0, int $to = -1): string
    {
        $parts = self::parts($surah, $number);
        $to = $to < 0 ? count($parts) - 1 : $to;
        if ($from < 0 || $from > $to || $to >= count($parts)) {
            throw new ValidationError('اختر جزءًا صحيحًا من الآية.');
        }
        return '﴿' . implode(' ', array_slice($parts, $from, $to - $from + 1)) . '﴾ [' . self::surahs()[$surah] . ': ' . TemplateRenderer::digits($number) . ']';
    }

    /** Where a stored line came from. @return array{0:int,1:int,2:int,3:int}|null surah, ayah, first and last part */
    public static function find(string $line): ?array
    {
        if (!preg_match('/^﴿(.+)﴾ \[(.+): ([٠-٩0-9]+)\]$/u', trim($line), $m)) {
            return null;
        }
        $surah = array_search($m[2], self::surahs(), true);
        $number = (int) strtr($m[3], array_combine(['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'], range(0, 9)));
        if ($surah === false || $number < 1 || $number > self::count((int) $surah)) {
            return null;
        }
        $count = count(self::parts((int) $surah, $number));
        for ($a = 0; $a < $count; $a++) {
            for ($b = $a; $b < $count; $b++) {
                if (self::line((int) $surah, $number, $a, $b) === trim($line)) {
                    return [(int) $surah, $number, $a, $b];
                }
            }
        }
        return [(int) $surah, $number, 0, -1];
    }
}
