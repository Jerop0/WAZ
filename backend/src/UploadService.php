<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * Chunked, resumable video upload for the dashboard.
 *
 * Why: the shared PHP-FPM pool accepts multipart uploads of only 2 MB and ends any request after 30 s,
 * and Cloudflare (in front of the domain) refuses request bodies above 100 MB. So a video is sent as
 * raw 8 MB PUT chunks (not multipart, so upload_max_filesize does not apply) and is assembled outside
 * the web root; then a detached background process runs the normal MediaService checks (MIME sniffing,
 * size, probe, H.264/AAC transcode when needed, poster, SHA-256) without any request time limit.
 * The media asset exists only once processing succeeded, so a post can never reference a broken video.
 */
final class UploadService
{
    public const CHUNK_BYTES = 8 * 1024 * 1024;
    private const EXTENSIONS = ['mp4', 'webm'];
    private const STALE_SECONDS = 86400;

    /** @var PDO */
    private $pdo;
    /** @var MediaService */
    private $media;
    /** @var string */
    private $dir;
    /** @var int */
    private $maxBytes;
    /** @var callable(string):void starts background processing of an upload id */
    private $spawn;

    public function __construct(PDO $pdo, MediaService $media, string $dir, int $maxBytes, ?callable $spawn = null)
    {
        $this->pdo = $pdo;
        $this->media = $media;
        $this->dir = rtrim($dir, '/');
        $this->maxBytes = $maxBytes;
        $this->spawn = $spawn ?? [self::class, 'spawnWorker'];
    }

    public function maxBytes(): int
    {
        return $this->maxBytes;
    }

    private function now(): string
    {
        return gmdate('Y-m-d H:i:s');
    }

    private function path(string $id): string
    {
        if (!Uuid::isValid($id)) {
            throw new ValidationError('لم نجد الملف المرفوع. ارفعه مرة أخرى.');
        }
        return $this->dir . '/' . $id . '.part';
    }

    /** @return array{uploadId:string,chunkBytes:int,maxBytes:int} */
    public function start(?int $editorId, string $fileName, int $size): array
    {
        $ext = strtolower(pathinfo($fileName, PATHINFO_EXTENSION));
        if (!in_array($ext, self::EXTENSIONS, true)) {
            throw new ValidationError('صيغة الفيديو غير مدعومة. المسموح: MP4 أو WebM.');
        }
        if ($size <= 0) {
            throw new ValidationError('الملف فارغ.');
        }
        if ($size > $this->maxBytes) {
            throw new ValidationError('حجم الفيديو أكبر من الحد المسموح (' . self::mb($this->maxBytes) . ' ميغابايت).');
        }
        $this->cleanupStale();
        if (!is_dir($this->dir) && !mkdir($this->dir, 0750, true) && !is_dir($this->dir)) {
            throw new \RuntimeException('upload directory unavailable');
        }
        $id = Uuid::v4();
        touch($this->path($id));
        $name = preg_replace('/[^\p{L}\p{N}._ -]/u', '_', basename($fileName)) ?: 'video.' . $ext;
        $this->pdo->prepare(
            'INSERT INTO upload_sessions (upload_id, editor_id, file_name, total_bytes, received_bytes, status, created_at, updated_at)
             VALUES (?, ?, ?, ?, 0, ?, ?, ?)'
        )->execute([$id, $editorId, mb_substr($name, 0, 255, 'UTF-8'), $size, 'receiving', $this->now(), $this->now()]);
        return ['uploadId' => $id, 'chunkBytes' => self::CHUNK_BYTES, 'maxBytes' => $this->maxBytes];
    }

    /**
     * Append one chunk at [offset]. A chunk at the wrong offset is not written; the caller gets the
     * received byte count back and resumes from there (resumable after a dropped connection).
     *
     * @return array{received:int,total:int,accepted:bool}
     */
    public function appendChunk(string $id, ?int $editorId, int $offset, string $bytes): array
    {
        $row = $this->row($id, $editorId, true);
        if ($row['status'] !== 'receiving') {
            throw new ValidationError('هذا الرفع لم يعد يستقبل بيانات.');
        }
        $received = (int) $row['received_bytes'];
        $total = (int) $row['total_bytes'];
        $len = strlen($bytes);
        if ($offset !== $received) {
            return ['received' => $received, 'total' => $total, 'accepted' => false];
        }
        if ($len === 0 || $len > self::CHUNK_BYTES || $received + $len > $total) {
            throw new ValidationError('جزء الرفع غير صالح.');
        }
        $fh = fopen($this->path($id), 'ab');
        if ($fh === false || fwrite($fh, $bytes) !== $len) {
            throw new \RuntimeException('could not store chunk');
        }
        fclose($fh);
        $this->pdo->prepare('UPDATE upload_sessions SET received_bytes = ?, updated_at = ? WHERE upload_id = ?')
            ->execute([$received + $len, $this->now(), $id]);
        return ['received' => $received + $len, 'total' => $total, 'accepted' => true];
    }

    /** All bytes received: check the real file type, then process in the background. */
    public function complete(string $id, ?int $editorId): array
    {
        $row = $this->row($id, $editorId, true);
        if ($row['status'] !== 'receiving') {
            return $this->status($id, $editorId);
        }
        $path = $this->path($id);
        if ((int) $row['received_bytes'] !== (int) $row['total_bytes'] || filesize($path) !== (int) $row['total_bytes']) {
            throw new ValidationError('لم يكتمل رفع الملف بعد.');
        }
        $mime = (string) (new \finfo(FILEINFO_MIME_TYPE))->file($path);
        if (!in_array($mime, ['video/mp4', 'video/webm'], true)) {
            $this->fail($id, 'الملف ليس فيديو MP4 أو WebM صالحًا.');
            throw new ValidationError('الملف ليس فيديو MP4 أو WebM صالحًا.');
        }
        $this->pdo->prepare('UPDATE upload_sessions SET status = ?, updated_at = ? WHERE upload_id = ?')
            ->execute(['processing', $this->now(), $id]);
        ($this->spawn)($id);
        return $this->status($id, $editorId);
    }

    /** Background step (CLI worker): MediaService validates, transcodes if needed and stores the video. */
    public function process(string $id): void
    {
        $stmt = $this->pdo->prepare('SELECT * FROM upload_sessions WHERE upload_id = ?');
        $stmt->execute([$id]);
        $row = $stmt->fetch();
        if ($row === false || $row['status'] !== 'processing') {
            return;
        }
        $path = $this->path($id);
        try {
            $mediaId = $this->media->upload(
                ['error' => UPLOAD_ERR_OK, 'tmp_name' => $path, 'name' => (string) $row['file_name']],
                $row['editor_id'] === null ? null : (int) $row['editor_id']
            );
            $m = $this->media->row($mediaId);
            if ($m === null || $m['kind'] !== 'VIDEO') {
                throw new ValidationError('الملف المرفوع ليس فيديو.');
            }
            $this->pdo->prepare('UPDATE upload_sessions SET status = ?, media_id = ?, updated_at = ? WHERE upload_id = ?')
                ->execute(['ready', $mediaId, $this->now(), $id]);
        } catch (ValidationError $e) {
            $this->fail($id, $e->getMessage());
        } catch (\Throwable $e) {
            error_log('upload processing failed: ' . get_class($e));
            $this->fail($id, 'تعذّر تجهيز الفيديو.');
        } finally {
            if (is_file($path)) {
                @unlink($path);
            }
        }
    }

    /** @return array{uploadId:string,status:string,received:int,total:int,mediaId:?string,posterId:?string,error:?string} */
    public function status(string $id, ?int $editorId): array
    {
        $row = $this->row($id, $editorId, false);
        $poster = null;
        if ($row['media_id']) {
            $m = $this->media->row((string) $row['media_id']);
            $poster = $m['thumbnail_media_id'] ?? null;
        }
        return [
            'uploadId' => $id,
            'status' => (string) $row['status'],
            'received' => (int) $row['received_bytes'],
            'total' => (int) $row['total_bytes'],
            'mediaId' => $row['media_id'],
            'posterId' => $poster,
            'error' => $row['error'],
        ];
    }

    /** The ready media id of an upload, for attaching to a post; refuses unfinished uploads. */
    public function readyMediaId(string $id, ?int $editorId): string
    {
        $s = $this->status($id, $editorId);
        if ($s['status'] === 'ready' && $s['mediaId']) {
            return (string) $s['mediaId'];
        }
        if ($s['status'] === 'failed') {
            throw new ValidationError('تعذّر تجهيز الفيديو: ' . ($s['error'] ?? ''));
        }
        throw new ValidationError('الفيديو ما زال قيد الرفع أو المعالجة؛ انتظر اكتماله ثم احفظ.');
    }

    /** @return array<string,mixed> */
    private function row(string $id, ?int $editorId, bool $lock): array
    {
        $this->path($id); // validates the id
        $stmt = $this->pdo->prepare('SELECT * FROM upload_sessions WHERE upload_id = ?' . ($lock ? ' FOR UPDATE' : ''));
        $stmt->execute([$id]);
        $row = $stmt->fetch();
        if ($row === false || ($editorId !== null && $row['editor_id'] !== null && (int) $row['editor_id'] !== $editorId)) {
            throw new ValidationError('عملية الرفع غير موجودة.');
        }
        return $row;
    }

    private function fail(string $id, string $error): void
    {
        $this->pdo->prepare('UPDATE upload_sessions SET status = ?, error = ?, updated_at = ? WHERE upload_id = ?')
            ->execute(['failed', mb_substr($error, 0, 300, 'UTF-8'), $this->now(), $id]);
        $p = $this->dir . '/' . $id . '.part';
        if (is_file($p)) {
            @unlink($p);
        }
    }

    /** Unfinished uploads older than a day are removed (rows and partial files). */
    private function cleanupStale(): void
    {
        $cut = gmdate('Y-m-d H:i:s', time() - self::STALE_SECONDS);
        $stmt = $this->pdo->prepare("SELECT upload_id FROM upload_sessions WHERE status IN ('receiving','failed') AND updated_at < ?");
        $stmt->execute([$cut]);
        foreach ($stmt->fetchAll(PDO::FETCH_COLUMN) as $id) {
            $p = $this->dir . '/' . $id . '.part';
            if (is_file($p)) {
                @unlink($p);
            }
        }
        $this->pdo->prepare("DELETE FROM upload_sessions WHERE status IN ('receiving','failed') AND updated_at < ?")->execute([$cut]);
    }

    public static function mb(int $bytes): string
    {
        return (string) (int) round($bytes / 1048576);
    }

    /** Detached CLI worker, so the request returns at once and no FPM time limit applies. */
    public static function spawnWorker(string $id): void
    {
        if (!Uuid::isValid($id)) {
            return;
        }
        $php = PHP_BINDIR . '/php';
        if (!is_executable($php)) {
            $php = '/usr/bin/php';
        }
        $script = dirname(__DIR__) . '/bin/process-upload.php';
        $env = (string) (getenv('WADHAKKIR_ENV') ?: ($_SERVER['WADHAKKIR_ENV'] ?? ''));
        $cmd = 'WADHAKKIR_ENV=' . escapeshellarg($env) . ' setsid nohup ' . escapeshellarg($php) . ' ' . escapeshellarg($script)
            . ' ' . escapeshellarg($id) . ' > /dev/null 2>&1 &';
        $proc = proc_open(['/bin/sh', '-c', $cmd], [], $pipes);
        if (is_resource($proc)) {
            proc_close($proc);
        }
    }
}
