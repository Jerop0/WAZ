<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/** Validates and stores uploads. The client's file name and declared type are never trusted. */
final class MediaService
{
    /** MIME (sniffed from content) -> [kind, extension]. Executables and everything else are refused. */
    private const ALLOWED = [
        'image/jpeg' => ['IMAGE', 'jpg'],
        'image/png' => ['IMAGE', 'png'],
        'image/webp' => ['IMAGE', 'webp'],
        'video/mp4' => ['VIDEO', 'mp4'],
        'video/webm' => ['VIDEO', 'webm'],
    ];

    /** @var PDO */
    private $pdo;
    /** @var MediaStorage */
    private $storage;
    /** @var int */
    private $maxImage;
    /** @var int */
    private $maxVideo;

    public function __construct(PDO $pdo, MediaStorage $storage, int $maxImageBytes, int $maxVideoBytes)
    {
        $this->pdo = $pdo;
        $this->storage = $storage;
        $this->maxImage = $maxImageBytes;
        $this->maxVideo = $maxVideoBytes;
    }

    /**
     * @param array<string,mixed> $file one $_FILES entry @return string media_id
     */
    public function upload(array $file, ?int $editorId): string
    {
        $err = (int) ($file['error'] ?? UPLOAD_ERR_NO_FILE);
        if ($err !== UPLOAD_ERR_OK) {
            throw new ValidationError($err === UPLOAD_ERR_INI_SIZE || $err === UPLOAD_ERR_FORM_SIZE ? 'الملف أكبر من الحد المسموح.' : 'تعذّر رفع الملف.');
        }
        $tmp = (string) ($file['tmp_name'] ?? '');
        if ($tmp === '' || !is_file($tmp)) {
            throw new ValidationError('تعذّر رفع الملف.');
        }
        $size = (int) filesize($tmp);
        $finfo = new \finfo(FILEINFO_MIME_TYPE);
        $mime = (string) $finfo->file($tmp);
        if (!isset(self::ALLOWED[$mime])) {
            throw new ValidationError('نوع الملف غير مسموح. المسموح: JPEG وPNG وWebP وMP4 وWebM.');
        }
        list($kind, $ext) = self::ALLOWED[$mime];
        $max = $kind === 'IMAGE' ? $this->maxImage : $this->maxVideo;
        if ($size <= 0 || $size > $max) {
            throw new ValidationError('حجم الملف غير مسموح.');
        }
        $width = null;
        $height = null;
        if ($kind === 'IMAGE') {
            $info = @getimagesize($tmp);
            if ($info === false || $info[0] < 1 || $info[1] < 1 || $info[0] > 8000 || $info[1] > 8000) {
                throw new ValidationError('الصورة تالفة أو أبعادها غير مناسبة.');
            }
            $width = (int) $info[0];
            $height = (int) $info[1];
        }
        $sha = hash_file('sha256', $tmp);
        $id = Uuid::v4();
        $key = bin2hex(random_bytes(16)) . '.' . $ext;
        $name = preg_replace('/[^\p{L}\p{N}._ -]/u', '_', basename((string) ($file['name'] ?? 'file'))) ?: 'file';

        $this->storage->put($tmp, $key);
        try {
            $this->pdo->prepare(
                'INSERT INTO media_assets (media_id, kind, original_name, mime, size_bytes, sha256, storage_key, width, height, uploaded_by, created_at)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
            )->execute([$id, $kind, mb_substr($name, 0, 255, 'UTF-8'), $mime, $size, $sha, $key, $width, $height, $editorId, gmdate('Y-m-d H:i:s')]);
        } catch (\Throwable $e) {
            $this->storage->delete($key); // never leave an orphan file behind
            throw $e;
        }
        return $id;
    }

    /** @return array<int,array<string,mixed>> */
    public function list(): array
    {
        return $this->pdo->query('SELECT media_id, kind, original_name, mime, size_bytes, sha256, created_at FROM media_assets ORDER BY created_at DESC LIMIT 200')->fetchAll();
    }

    /** Stream a stored file for the public media endpoint. Supports a single byte range (video seeking). */
    public function serve(string $mediaId, Request $req): Response
    {
        if (!Uuid::isValid($mediaId)) {
            return Response::json(404, ['error' => 'not_found']);
        }
        $stmt = $this->pdo->prepare('SELECT mime, size_bytes, sha256, storage_key FROM media_assets WHERE media_id = ?');
        $stmt->execute([$mediaId]);
        $row = $stmt->fetch();
        if ($row === false) {
            return Response::json(404, ['error' => 'not_found']);
        }
        $stream = $this->storage->open((string) $row['storage_key']);
        if ($stream === null) {
            return Response::json(404, ['error' => 'not_found']);
        }
        $size = (int) $row['size_bytes'];
        $headers = [
            'Content-Type' => (string) $row['mime'],
            'Content-Disposition' => 'inline',
            'Accept-Ranges' => 'bytes',
            'Cache-Control' => 'public, max-age=31536000, immutable', // content-addressed: the bytes never change
        ];
        $status = 200;
        $length = $size;
        $range = $req->header('range');
        if ($range !== null && preg_match('/^bytes=(\d*)-(\d*)$/', trim($range), $m) && ($m[1] !== '' || $m[2] !== '')) {
            if ($m[1] === '') {
                $start = max(0, $size - (int) $m[2]);
                $end = $size - 1;
            } else {
                $start = (int) $m[1];
                $end = $m[2] === '' ? $size - 1 : min((int) $m[2], $size - 1);
            }
            if ($start > $end || $start >= $size) {
                fclose($stream);
                return new Response(416, ['Content-Range' => "bytes */$size"], '');
            }
            fseek($stream, $start);
            $length = $end - $start + 1;
            $status = 206;
            $headers['Content-Range'] = "bytes $start-$end/$size";
            $r = new Response($status, $headers, '');
            $r->stream = $this->limitedStream($stream, $length);
            $r->streamLength = $length;
            $headers['Content-Length'] = (string) $length;
            $r->headers = $headers;
            return $r;
        }
        $headers['Content-Length'] = (string) $length;
        $r = new Response($status, $headers, '');
        $r->stream = $stream;
        $r->streamLength = $length;
        return $r->withEtag('"' . $row['sha256'] . '"', $req);
    }

    /** @param resource $stream @return resource */
    private function limitedStream($stream, int $length)
    {
        // Copy the requested slice to a temp stream so fpassthru() sends exactly [length] bytes.
        $out = fopen('php://temp', 'w+b');
        stream_copy_to_stream($stream, $out, $length);
        fclose($stream);
        rewind($out);
        return $out;
    }
}
