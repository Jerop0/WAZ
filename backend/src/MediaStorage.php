<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * Storage seam for uploaded media. The VPS uses [LocalMediaStorage]; a Cloudflare R2 implementation
 * can replace it later without touching the API, the dashboard or the Android app, because clients only
 * ever see absolute URLs plus SHA-256 values from the change feed.
 */
interface MediaStorage
{
    /** Store the file at $sourcePath under the opaque $key. */
    public function put(string $sourcePath, string $key): void;

    /** @return resource|null a readable binary stream, or null when missing */
    public function open(string $key);

    public function size(string $key): ?int;

    public function delete(string $key): void;
}
