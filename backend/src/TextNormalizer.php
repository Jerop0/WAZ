<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * Plain-text cleanup for editorial input (same rules as the app's ArabicTextNormalizer): <br> -> line
 * break, <p> boundaries -> blank line, other tags removed (only real tag syntax), entities decoded,
 * CRLF/CR -> LF, control characters and BOM removed, spaces tidied. Arabic letters, harakat, Quranic
 * marks, punctuation and bidi marks are kept. Idempotent. Never changes the wording.
 */
final class TextNormalizer
{
    public static function normalize(string $text): string
    {
        $current = $text;
        for ($i = 0; $i < 3; $i++) {
            $next = self::pass($current);
            if ($next === $current) {
                return $next;
            }
            $current = $next;
        }
        return $current;
    }

    public static function normalizeOrNull(?string $text): ?string
    {
        return $text === null ? null : self::normalize($text);
    }

    private static function pass(string $s): string
    {
        $s = str_replace(["\r\n", "\r"], "\n", $s);
        $s = html_entity_decode($s, ENT_QUOTES | ENT_HTML5, 'UTF-8');
        $s = str_replace("\u{00A0}", ' ', $s);
        $s = (string) preg_replace('/<\s*br\s*\/?\s*>/iu', "\n", $s);
        $s = (string) preg_replace('/<\s*\/\s*p\s*>|<\s*p(?:\s[^>]*)?>/iu', "\n\n", $s);
        $s = (string) preg_replace('/<[\/!]?[A-Za-z][^<>]*>/u', '', $s);
        $s = (string) preg_replace('/[\x{0000}-\x{0008}\x{000B}\x{000C}\x{000E}-\x{001F}\x{007F}\x{FEFF}]/u', '', $s);
        $lines = array_map(function (string $l): string {
            return trim((string) preg_replace('/[ \t]+/u', ' ', $l), " \t");
        }, explode("\n", $s));
        $s = (string) preg_replace("/\n{3,}/", "\n\n", implode("\n", $lines));
        return trim($s, " \t\n");
    }
}
