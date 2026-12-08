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
        'audio/mpeg' => ['AUDIO', 'mp3'],
        'audio/mp4' => ['AUDIO', 'm4a'],
        'audio/x-m4a' => ['AUDIO', 'm4a'],
        'audio/aac' => ['AUDIO', 'aac'],
        'audio/ogg' => ['AUDIO', 'ogg'],
    ];

    /** @var PDO */
    private $pdo;
    /** @var MediaStorage */
    private $storage;
    /** @var int */
    private $maxImage;
    /** @var int */
    private $maxVideo;
    /** @var VideoProcessor|null */
    private $video;

    public function __construct(PDO $pdo, MediaStorage $storage, int $maxImageBytes, int $maxVideoBytes, ?VideoProcessor $video = null)
    {
        $this->pdo = $pdo;
        $this->storage = $storage;
        $this->maxImage = $maxImageBytes;
        $this->maxVideo = $maxVideoBytes;
        $this->video = $video;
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
            throw new ValidationError('نوع الملف غير مسموح. المسموح: JPEG وPNG وWebP وMP4 وWebM وMP3 وM4A وAAC وOGG.');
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
        $name = preg_replace('/[^\p{L}\p{N}._ -]/u', '_', basename((string) ($file['name'] ?? 'file'))) ?: 'file';

        if ($kind === 'AUDIO') {
            // Duration from ffprobe when available; the server never trusts a client-declared duration.
            $duration = null;
            if ($this->video !== null && $this->video->available()) {
                $seconds = $this->video->probeAudioDuration($tmp);
                if ($seconds === null) {
                    throw new ValidationError('تعذّر قراءة الملف الصوتي؛ قد يكون تالفًا.');
                }
                $duration = (int) round($seconds);
            }
            return $this->store($tmp, 'AUDIO', $ext, $mime, $name, null, null, $duration, null, $editorId);
        }
        if ($kind !== 'VIDEO' || $this->video === null || !$this->video->available()) {
            return $this->store($tmp, $kind, $ext, $mime, $name, $width, $height, null, null, $editorId);
        }

        // Video: verify it decodes, make an Android-friendly H.264/AAC MP4 only when needed (never
        // upscaled), keep the original upload, and generate a poster frame.
        @set_time_limit(1200);
        $probe = $this->video->probe($tmp);
        if ($probe === null) {
            throw new ValidationError('تعذّر قراءة الفيديو؛ قد يكون الملف تالفًا.');
        }
        $work = [];
        try {
            $playback = $tmp;
            $sourceId = null;
            if (VideoProcessor::needsTranscode($probe)) {
                $out = tempnam(sys_get_temp_dir(), 'wav') . '.mp4';
                $work[] = $out;
                if (!$this->video->transcode($tmp, $out, $probe)) {
                    throw new ValidationError('تعذّر تجهيز الفيديو للتشغيل على الأجهزة.');
                }
                $sourceId = $this->store($tmp, 'SOURCE', $ext, $mime, $name, $probe['width'], $probe['height'], (int) round($probe['duration']), null, $editorId);
                $playback = $out;
                $mime = 'video/mp4';
                $ext = 'mp4';
                $probe = $this->video->probe($out) ?? $probe;
            }
            $thumbId = null;
            $jpg = tempnam(sys_get_temp_dir(), 'wap') . '.jpg';
            $work[] = $jpg;
            if ($this->video->poster($playback, $jpg, $probe)) {
                $info = @getimagesize($jpg);
                $thumbId = $this->store($jpg, 'IMAGE', 'jpg', 'image/jpeg', 'poster.jpg', $info ? (int) $info[0] : null, $info ? (int) $info[1] : null, null, null, $editorId);
            }
            $id = $this->store($playback, 'VIDEO', $ext, $mime, $name, $probe['width'], $probe['height'], (int) round($probe['duration']), $thumbId, $editorId);
            if ($sourceId !== null) {
                $this->pdo->prepare('UPDATE media_assets SET thumbnail_media_id = ? WHERE media_id = ?')->execute([$id, $sourceId]);
            }
            return $id;
        } finally {
            foreach ($work as $f) {
                if (is_file($f)) {
                    @unlink($f);
                }
                $base = substr($f, 0, -4);
                if (is_file($base)) {
                    @unlink($base);
                }
            }
        }
    }

    /** Store one file and its row; the file is removed again if the row cannot be written. */
    private function store(string $path, string $kind, string $ext, string $mime, string $name, ?int $width, ?int $height, ?int $duration, ?string $thumbId, ?int $editorId): string
    {
        $size = (int) filesize($path);
        $sha = hash_file('sha256', $path);
        $id = Uuid::v4();
        $key = bin2hex(random_bytes(16)) . '.' . $ext;
        $this->storage->put($path, $key);
        try {
            $this->pdo->prepare(
                'INSERT INTO media_assets (media_id, kind, original_name, mime, size_bytes, sha256, storage_key, width, height, duration_sec, thumbnail_media_id, uploaded_by, created_at)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
            )->execute([$id, $kind, mb_substr($name, 0, 255, 'UTF-8'), $mime, $size, $sha, $key, $width, $height, $duration, $thumbId, $editorId, gmdate('Y-m-d H:i:s')]);
        } catch (\Throwable $e) {
            $this->storage->delete($key); // never leave an orphan file behind
            throw $e;
        }
        return $id;
    }

    /** @return array<string,mixed>|null */
    public function row(string $mediaId): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM media_assets WHERE media_id = ?');
        $stmt->execute([$mediaId]);
        $r = $stmt->fetch();
        return $r === false ? null : $r;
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
