<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * Safe placeholder substitution: `{slot}` is replaced by a plain string, nothing else is interpreted.
 * No expressions, loops, includes or code. A missing value removes its slot and the punctuation left
 * dangling around it. The Android TemplateRenderer applies the same rules; both are checked against
 * app/src/test/resources/catalog/render_cases.json.
 */
final class TemplateRenderer
{
    /** Accepted spellings of the same slot. */
    public const ALIASES = ['allah_name' => 'name', 'postTitle' => 'post_title', 'post' => 'post_title'];

    /** @return array<int,string> canonical slot names used in [text] */
    public static function slotsIn(string $text): array
    {
        preg_match_all('/\{([A-Za-z_]{1,24})\}/', $text, $m);
        $out = [];
        foreach ($m[1] as $s) {
            $out[self::ALIASES[$s] ?? $s] = true;
        }
        return array_keys($out);
    }

    public static function hasMalformedBraces(string $text): bool
    {
        $stripped = (string) preg_replace('/\{[A-Za-z_]{1,24}\}/', '', $text);
        return strpbrk($stripped, '{}') !== false;
    }

    /** @param array<string,string> $values */
    public static function render(string $template, array $values): string
    {
        $out = (string) preg_replace_callback('/\{([A-Za-z_]{1,24})\}/', function (array $m) use ($values): string {
            $key = self::ALIASES[$m[1]] ?? $m[1];
            return trim((string) ($values[$key] ?? ''));
        }, $template);
        return self::tidy($out);
    }

    public static function tidy(string $s): string
    {
        $s = (string) preg_replace('/\(\s*\)|«\s*»|"\s*"/u', '', $s);
        $lines = [];
        foreach (explode("\n", str_replace("\r", '', $s)) as $line) {
            $line = (string) preg_replace('/[ \t]{2,}/u', ' ', $line);
            $line = (string) preg_replace('/\s+([.,،؛:!?؟])/u', '$1', $line);
            $line = (string) preg_replace('/^[\s.,،؛:·\-]+/u', '', $line);
            $line = (string) preg_replace('/([.,،؛:])\1+/u', '$1', $line);
            $lines[] = trim($line);
        }
        $s = (string) preg_replace("/\n{3,}/", "\n\n", implode("\n", $lines));
        return trim($s);
    }

    /** The digits of a whole text. */
    public static function arabicDigits(string $s): string
    {
        return strtr($s, ['0' => '٠', '1' => '١', '2' => '٢', '3' => '٣', '4' => '٤', '5' => '٥', '6' => '٦', '7' => '٧', '8' => '٨', '9' => '٩']);
    }

    /** Arabic-Indic digits, as the app shows numbers. */
    public static function digits(int $n): string
    {
        return strtr((string) $n, ['0' => '٠', '1' => '١', '2' => '٢', '3' => '٣', '4' => '٤', '5' => '٥', '6' => '٦', '7' => '٧', '8' => '٨', '9' => '٩']);
    }

    /** "دقيقة واحدة", "دقيقتين", "٣ دقائق", "١١ دقيقة"; 0 => "الآن". */
    public static function minutesPhrase(int $n): string
    {
        if ($n <= 0) {
            return 'الآن';
        }
        if ($n === 1) {
            return 'دقيقة واحدة';
        }
        if ($n === 2) {
            return 'دقيقتين';
        }
        return self::digits($n) . ($n <= 10 ? ' دقائق' : ' دقيقة');
    }
}
