<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * ffprobe/ffmpeg wrapper for uploaded videos. Everything runs on server-side temp files with
 * escaped arguments and a hard timeout; it never fetches anything remote.
 *
 * - probe(): real width/height/duration/codecs (the upload is refused when it cannot be decoded);
 * - needsTranscode(): only when the file is not already H.264 video + AAC (or silent) in MP4;
 * - transcode(): H.264/AAC MP4 with +faststart, never upscaled (bounded by 1920x1080 and the source);
 * - poster(): one JPEG frame, at most 1280 px wide and never wider than the source.
 */
final class VideoProcessor
{
    /** @var string */
    private $ffmpeg;
    /** @var string */
    private $ffprobe;
    /** @var int */
    private $timeoutSec;

    public function __construct(string $ffmpeg = '/usr/bin/ffmpeg', string $ffprobe = '/usr/bin/ffprobe', int $timeoutSec = 900)
    {
        $this->ffmpeg = $ffmpeg;
        $this->ffprobe = $ffprobe;
        $this->timeoutSec = $timeoutSec;
    }

    public function available(): bool
    {
        return is_executable($this->ffmpeg) && is_executable($this->ffprobe) && function_exists('proc_open');
    }

    /** Duration in seconds of a file that has an audio stream; null when it does not decode as audio. */
    public function probeAudioDuration(string $path): ?float
    {
        list($code, $out) = $this->run([$this->ffprobe, '-v', 'error', '-print_format', 'json', '-show_streams', '-show_format', $path]);
        if ($code !== 0) {
            return null;
        }
        $j = json_decode($out, true);
        if (!is_array($j) || !isset($j['streams']) || !is_array($j['streams'])) {
            return null;
        }
        foreach ($j['streams'] as $st) {
            if (($st['codec_type'] ?? '') === 'audio') {
                return (float) ($j['format']['duration'] ?? $st['duration'] ?? 0);
            }
        }
        return null;
    }

    /** @return array{width:int,height:int,duration:float,vcodec:string,acodec:?string,format:string}|null */
    public function probe(string $path): ?array
    {
        list($code, $out) = $this->run([$this->ffprobe, '-v', 'error', '-print_format', 'json', '-show_streams', '-show_format', $path]);
        if ($code !== 0) {
            return null;
        }
        $j = json_decode($out, true);
        if (!is_array($j) || !isset($j['streams']) || !is_array($j['streams'])) {
            return null;
        }
        $video = null;
        $audio = null;
        foreach ($j['streams'] as $s) {
            if (($s['codec_type'] ?? '') === 'video' && $video === null && empty($s['disposition']['attached_pic'])) {
                $video = $s;
            } elseif (($s['codec_type'] ?? '') === 'audio' && $audio === null) {
                $audio = $s;
            }
        }
        if ($video === null || (int) ($video['width'] ?? 0) < 16 || (int) ($video['height'] ?? 0) < 16) {
            return null;
        }
        $w = (int) $video['width'];
        $h = (int) $video['height'];
        $rotate = (int) ($video['tags']['rotate'] ?? 0);
        foreach (($video['side_data_list'] ?? []) as $sd) {
            if (isset($sd['rotation'])) {
                $rotate = (int) $sd['rotation'];
            }
        }
        if (abs($rotate) % 180 === 90) {
            list($w, $h) = [$h, $w]; // displayed orientation
        }
        return [
            'width' => $w,
            'height' => $h,
            'duration' => (float) ($j['format']['duration'] ?? $video['duration'] ?? 0),
            'vcodec' => (string) ($video['codec_name'] ?? ''),
            'acodec' => $audio !== null ? (string) ($audio['codec_name'] ?? '') : null,
            'format' => (string) ($j['format']['format_name'] ?? ''),
        ];
    }

    /** @param array{vcodec:string,acodec:?string,format:string} $probe */
    public static function needsTranscode(array $probe): bool
    {
        $isMp4 = strpos($probe['format'], 'mp4') !== false;
        return !($isMp4 && $probe['vcodec'] === 'h264' && ($probe['acodec'] === null || $probe['acodec'] === 'aac'));
    }

    /** Scale filter that only ever shrinks: fits 1920x1080 (either orientation) and keeps even sizes. */
    public static function scaleFilter(int $w, int $h): string
    {
        $landscape = $w >= $h;
        $maxW = $landscape ? 1920 : 1080;
        $maxH = $landscape ? 1080 : 1920;
        $f = min(1.0, $maxW / max(1, $w), $maxH / max(1, $h));
        $tw = max(2, (int) (floor($w * $f / 2) * 2));
        $th = max(2, (int) (floor($h * $f / 2) * 2));
        return 'scale=' . $tw . ':' . $th;
    }

    /** @param array{width:int,height:int,acodec:?string} $probe */
    public function transcode(string $in, string $out, array $probe): bool
    {
        $args = [$this->ffmpeg, '-y', '-v', 'error', '-i', $in, '-map', '0:v:0', '-map', '0:a:0?',
            '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '21', '-pix_fmt', 'yuv420p',
            '-vf', self::scaleFilter($probe['width'], $probe['height']),
            '-c:a', 'aac', '-b:a', '128k', '-movflags', '+faststart', '-f', 'mp4', $out];
        list($code) = $this->run($args);
        return $code === 0 && is_file($out) && filesize($out) > 0;
    }

    /** @param array{width:int,duration:float} $probe */
    public function poster(string $in, string $out, array $probe): bool
    {
        $at = $probe['duration'] > 2 ? '1' : '0';
        $w = min(1280, $probe['width']);
        $args = [$this->ffmpeg, '-y', '-v', 'error', '-ss', $at, '-i', $in, '-frames:v', '1',
            '-vf', 'scale=' . $w . ':-2', '-q:v', '3', '-f', 'image2', $out];
        list($code) = $this->run($args);
        return $code === 0 && is_file($out) && filesize($out) > 0;
    }

    /** @param array<int,string> $args @return array{0:int,1:string} */
    private function run(array $args): array
    {
        $cmd = 'timeout ' . (int) $this->timeoutSec . ' ' . implode(' ', array_map('escapeshellarg', $args));
        $proc = proc_open($cmd, [1 => ['pipe', 'w'], 2 => ['pipe', 'w']], $pipes);
        if (!is_resource($proc)) {
            return [-1, ''];
        }
        $out = (string) stream_get_contents($pipes[1]);
        stream_get_contents($pipes[2]);
        fclose($pipes[1]);
        fclose($pipes[2]);
        return [proc_close($proc), $out];
    }
}
