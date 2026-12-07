<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * Read-only delivery of the offline Mushaf page package built by tools/build_mushaf_package.py:
 *   GET /api/v1/mushaf/{edition}/manifest          manifest.json (page hashes, sura/juz starts)
 *   GET /api/v1/mushaf/{edition}/pages/{NNN}.webp  one page image (immutable, cacheable by a CDN)
 *
 * Files live outside the web root in MUSHAF_DIR/{edition}/. Nothing here is writable over HTTP, and
 * the path is built only from a strictly validated edition slug and a 3-digit page number.
 */
final class MushafPackage
{
    /** @var string */
    private $root;

    public function __construct(string $root)
    {
        $this->root = rtrim($root, '/');
    }

    public function handle(string $path, Request $req): ?Response
    {
        if (!preg_match('#^/api/v1/mushaf/([a-z0-9][a-z0-9-]{2,63})/(manifest|pages/(\d{3})\.webp)$#', $path, $m)) {
            return null;
        }
        $dir = $this->root . '/' . $m[1];
        if ($m[2] === 'manifest') {
            return $this->file($dir . '/manifest.json', 'application/json; charset=utf-8', false, $req);
        }
        $page = (int) $m[3];
        if ($page < 1 || $page > 604) {
            return Response::json(404, ['error' => 'not_found']);
        }
        return $this->file($dir . '/pages/' . $m[3] . '.webp', 'image/webp', true, $req);
    }

    private function file(string $file, string $mime, bool $immutable, Request $req): Response
    {
        if (!is_file($file)) {
            return Response::json(404, ['error' => 'not_found']);
        }
        $size = (int) filesize($file);
        $etag = '"' . dechex((int) filemtime($file)) . '-' . dechex($size) . '"';
        $r = new Response(200, [
            'Content-Type' => $mime,
            'Content-Length' => (string) $size,
        ]);
        $r = $r->withEtag($etag, $req);
        // withEtag marks responses no-cache; page images never change for an edition.
        $r->headers['Cache-Control'] = $immutable ? 'public, max-age=31536000, immutable' : 'public, max-age=300';
        if ($r->status === 200 && $req->method === 'GET') {
            $stream = fopen($file, 'rb');
            if ($stream === false) {
                return Response::json(404, ['error' => 'not_found']);
            }
            $r->stream = $stream;
            $r->streamLength = $size;
        } elseif ($r->status === 304) {
            unset($r->headers['Content-Length']);
        }
        return $r;
    }
}
