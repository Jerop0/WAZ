<?php
declare(strict_types=1);

namespace Wadhakkir;

final class Uuid
{
    /** RFC 4122 version 4 from a CSPRNG. */
    public static function v4(): string
    {
        $b = random_bytes(16);
        $b[6] = chr((ord($b[6]) & 0x0f) | 0x40);
        $b[8] = chr((ord($b[8]) & 0x3f) | 0x80);
        $h = bin2hex($b);
        return sprintf('%s-%s-%s-%s-%s', substr($h, 0, 8), substr($h, 8, 4), substr($h, 12, 4), substr($h, 16, 4), substr($h, 20, 12));
    }

    /** Deterministic (RFC 4122 v5-style) id so re-running an import never creates duplicates. */
    public static function fromName(string $name): string
    {
        $h = sha1('wadhakkir-legacy:' . $name);
        return sprintf('%s-%s-5%s-%s%s-%s', substr($h, 0, 8), substr($h, 8, 4), substr($h, 13, 3),
            dechex((hexdec(substr($h, 16, 2)) & 0x3f) | 0x80), substr($h, 18, 2), substr($h, 20, 12));
    }

    public static function isValid(string $value): bool
    {
        return (bool) preg_match('/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/', $value);
    }
}
