<?php
declare(strict_types=1);

namespace Wadhakkir;

/** SHA-256 integrity values. Must stay byte-identical to the Android ContentChecksum. */
final class Checksum
{
    /** sha256 over "postId \n revision \n title \n body" (UTF-8). Binds the revision to the text. */
    public static function post(string $postId, int $revision, string $title, string $body): string
    {
        return hash('sha256', $postId . "\n" . $revision . "\n" . $title . "\n" . $body);
    }
}
