<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * The versions of the app that phones with the copy from us install by themselves.
 *   GET /api/v1/app/latest?channel=all|test   the newest version of a channel, or 204
 *   GET /api/v1/app/file/{code}-{hash}        its APK, also from the middle (Range)
 *
 * The phone sends nothing about itself. Files live outside the web root in {root}/{code}-{hash}.apk and are never
 * overwritten. A version is added only by bin/publish-app.php on the server itself; the dashboard moves it between channels.
 */
final class AppReleases
{
    public const STATES = ['NEW', 'TEST', 'ALL', 'STOPPED'];
    public const MAX_NOTES = 3;

    /** @var PDO */
    private $pdo;
    /** @var string */
    private $root;
    /** @var string */
    private $publicUrl;

    public function __construct(PDO $pdo, string $root, string $publicUrl)
    {
        $this->pdo = $pdo;
        $this->root = rtrim($root, '/');
        $this->publicUrl = rtrim($publicUrl, '/');
    }

    /** @return array<string,mixed>|null the newest offered version; «test» sees those of everyone too */
    public function latest(string $channel): ?array
    {
        $in = $channel === 'test' ? "'TEST','ALL'" : "'ALL'";
        $row = $this->pdo->query("SELECT * FROM app_releases WHERE state IN ($in) ORDER BY version_code DESC LIMIT 1")->fetch();
        return $row === false ? null : $row;
    }

    /** @return array<int,array<string,mixed>> newest first */
    public function all(): array
    {
        return $this->pdo->query('SELECT * FROM app_releases ORDER BY version_code DESC LIMIT 50')->fetchAll();
    }

    /** @return array<string,mixed>|null */
    public function row(int $code): ?array
    {
        $st = $this->pdo->prepare('SELECT * FROM app_releases WHERE version_code = ?');
        $st->execute([$code]);
        $row = $st->fetch();
        return $row === false ? null : $row;
    }

    /** @return array<int,string> */
    public static function notes(string $text): array
    {
        $lines = array_values(array_filter(array_map('trim', preg_split('/\R/u', $text) ?: []), 'strlen'));
        if (count($lines) > self::MAX_NOTES) {
            throw new ValidationError('«ما الجديد» ثلاثة أسطر على الأكثر.');
        }
        foreach ($lines as $l) {
            if (mb_strlen($l) > 160) {
                throw new ValidationError('السطر طويل. اختصره إلى ١٦٠ حرفًا على الأكثر.');
            }
        }
        return $lines;
    }

    public function handle(string $path, Request $req): Response
    {
        if ($path === '/api/v1/app/latest') {
            $row = $this->latest(($req->query['channel'] ?? 'all') === 'test' ? 'test' : 'all');
            if ($row === null) {
                return new Response(204, ['Cache-Control' => 'no-store']);
            }
            $r = Response::json(200, [
                'versionCode' => (int) $row['version_code'], 'versionName' => $row['version_name'], 'minSdk' => (int) $row['min_sdk'],
                'size' => (int) $row['size_bytes'], 'sha256' => $row['sha256'],
                'url' => $this->publicUrl . '/api/v1/app/file/' . self::name($row), 'notesAr' => self::notes((string) $row['notes_ar']),
            ]);
            // «أوقف هذه النسخة» must reach every phone at once: no cache on the way may answer for the server.
            $r->headers['Cache-Control'] = 'no-store';
            return $r;
        }
        if (preg_match('#^/api/v1/app/file/(\d{1,9})-([0-9a-f]{8})$#', $path, $m)) {
            $row = $this->row((int) $m[1]);
            if ($row !== null && in_array($row['state'], ['TEST', 'ALL'], true) && self::name($row) === $m[1] . '-' . $m[2]) {
                return $this->file($this->path($row), (string) $row['sha256'], $req);
            }
        }
        return Response::json(404, ['error' => 'not_found'], ['Cache-Control' => 'no-store']);
    }

    private function file(string $file, string $sha, Request $req): Response
    {
        $size = is_file($file) ? (int) filesize($file) : 0;
        $stream = $size > 0 ? fopen($file, 'rb') : false;
        if ($stream === false) {
            return Response::json(404, ['error' => 'not_found'], ['Cache-Control' => 'no-store']);
        }
        $headers = ['Content-Type' => 'application/vnd.android.package-archive', 'Accept-Ranges' => 'bytes', 'Cache-Control' => 'no-store', 'ETag' => '"' . $sha . '"'];
        $from = 0;
        $status = 200;
        $range = $req->header('range');
        // Only «from here to the end», which is all that a broken download needs.
        if ($range !== null && preg_match('/^bytes=(\d{1,10})-$/', trim($range), $m)) {
            $from = (int) $m[1];
            if ($from >= $size) {
                fclose($stream);
                return new Response(416, ['Content-Range' => "bytes */$size", 'Cache-Control' => 'no-store']);
            }
            $status = 206;
            $headers['Content-Range'] = "bytes $from-" . ($size - 1) . "/$size";
            fseek($stream, $from);
        }
        $headers['Content-Length'] = (string) ($size - $from);
        $r = new Response($status, $headers);
        if ($req->method === 'GET') {
            $r->stream = $stream;
            $r->streamLength = $size - $from;
        } else {
            fclose($stream);
        }
        return $r;
    }

    /** @param array<string,mixed> $row */
    private static function name(array $row): string
    {
        return $row['version_code'] . '-' . substr((string) $row['sha256'], 0, 8);
    }

    /** @param array<string,mixed> $row */
    public function path(array $row): string
    {
        return $this->root . '/' . self::name($row) . '.apk';
    }

    /**
     * Adds a version whose APK was checked by tools/publish_app_update.sh. The number must be higher than every earlier one,
     * the file is copied and compared before the row is written, and an existing file is never replaced.
     */
    public function add(string $apk, int $code, string $name, int $minSdk, string $notes, string $state): array
    {
        if (!in_array($state, ['NEW', 'TEST'], true)) {
            throw new ValidationError('A new version starts as NEW or TEST; only the dashboard sends it to everyone.');
        }
        $last = (int) $this->pdo->query('SELECT COALESCE(MAX(version_code), 0) FROM app_releases')->fetchColumn();
        if ($code <= $last) {
            throw new ValidationError("versionCode $code is not higher than $last.");
        }
        if (!preg_match('/^\d+(\.\d+){1,3}$/', $name) || $minSdk < 21 || $minSdk > 99) {
            throw new ValidationError('The name or the lowest Android version of the file is not valid.');
        }
        $lines = self::notes($notes);
        $sha = (string) hash_file('sha256', $apk);
        $row = ['version_code' => $code, 'sha256' => $sha];
        $target = $this->path($row);
        if (!is_dir($this->root) && !mkdir($this->root, 0750, true)) {
            throw new \RuntimeException('cannot create ' . $this->root);
        }
        if (file_exists($target)) {
            throw new ValidationError(basename($target) . ' is already there and is never overwritten.');
        }
        $part = $target . '.part';
        if (!copy($apk, $part) || hash_file('sha256', $part) !== $sha || !rename($part, $target)) {
            @unlink($part);
            throw new \RuntimeException('the copy is not the same as the file');
        }
        chmod($target, 0644);
        $now = gmdate('Y-m-d H:i:s');
        $this->pdo->prepare('INSERT INTO app_releases (version_code, version_name, min_sdk, size_bytes, sha256, notes_ar, state, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
            ->execute([$code, $name, $minSdk, (int) filesize($target), $sha, implode("\n", $lines), $state, $now, $now]);
        return $this->row($code) ?? $row;
    }

    public function setNotes(int $code, string $notes): void
    {
        $this->pdo->prepare('UPDATE app_releases SET notes_ar = ?, updated_at = ? WHERE version_code = ?')
            ->execute([implode("\n", self::notes($notes)), gmdate('Y-m-d H:i:s'), $code]);
    }

    public function setState(int $code, string $state): void
    {
        $row = $this->row($code);
        if ($row === null || !in_array($state, ['TEST', 'ALL', 'STOPPED'], true)) {
            throw new ValidationError('هذه النسخة غير موجودة.');
        }
        if ($state !== 'STOPPED' && !is_file($this->path($row))) {
            throw new ValidationError('ملف هذه النسخة غير موجود على الخادم.');
        }
        $this->pdo->prepare('UPDATE app_releases SET state = ?, updated_at = ? WHERE version_code = ?')->execute([$state, gmdate('Y-m-d H:i:s'), $code]);
    }
}
