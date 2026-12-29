<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/** Wires the object graph once so the web entry point, CLI tools and tests build it identically. */
final class App
{
    /** @var Env */
    public $env;
    /** @var PDO */
    public $pdo;
    /** @var ContentService */
    public $content;
    /** @var Auth */
    public $auth;
    /** @var MediaService */
    public $media;
    /** @var RateLimiter */
    public $limiter;
    /** @var ContentLifecycle */
    public $lifecycle;
    /** @var UploadService */
    public $uploads;
    /** @var Editorial */
    public $editorial;
    /** @var LineBook */
    public $lines;
    /** @var AppReleases */
    public $releases;
    /** @var QuranTexts */
    public $quran;
    /** @var TextBook */
    public $texts;
    /** @var Approvals */
    public $approvals;
    /** @var TextEditor */
    public $textEditor;

    public static function build(Env $env, ?PDO $pdo = null, ?MediaStorage $storage = null): self
    {
        $app = new self();
        $app->env = $env;
        $app->pdo = $pdo ?? Db::connect($env);
        $app->content = new ContentService($app->pdo, $env->get('APP_PUBLIC_URL'));
        $app->auth = new Auth($app->pdo, $env);
        $app->limiter = new RateLimiter($app->pdo);
        $storage = $storage ?? new LocalMediaStorage($env->get('MEDIA_DIR'));
        $app->lifecycle = new ContentLifecycle($app->pdo, $app->content, $storage);
        $app->editorial = new Editorial($app->pdo, $app->content);
        $app->lines = new LineBook($app->pdo, $app->editorial, $app->content);
        $app->releases = new AppReleases($app->pdo, $env->get('APP_FILES_DIR', dirname(rtrim($env->get('MEDIA_DIR'), '/')) . '/app-files'), $env->get('APP_PUBLIC_URL'));
        $app->quran = new QuranTexts($app->pdo);
        $app->media = new MediaService(
            $app->pdo,
            $storage,
            $env->int('MAX_IMAGE_BYTES', 5 * 1024 * 1024),
            self::videoLimitBytes($env),
            new VideoProcessor($env->get('FFMPEG_BIN', '/usr/bin/ffmpeg'), $env->get('FFPROBE_BIN', '/usr/bin/ffprobe'))
        );
        $app->uploads = new UploadService(
            $app->pdo,
            $app->media,
            rtrim($env->get('MEDIA_DIR'), '/') . '-incoming',
            self::videoLimitBytes($env)
        );
        $app->texts = new TextBook($app->pdo, $app->lines, $app->editorial, $app->content);
        $app->approvals = new Approvals($app->pdo, $app->texts, $app->lines, $app->editorial, $app->content, $app->lifecycle);
        $app->textEditor = new TextEditor($app->pdo, $app->texts, $app->lines, $app->editorial, $app->content, null, $app->media, $app->uploads);
        return $app;
    }

    /**
     * The one video upload limit (dashboard display, upload start, every chunk, final processing).
     * VIDEO_UPLOAD_LIMIT_MB, default 500. Videos arrive in 8 MB chunks, so the 2 MB PHP multipart limit,
     * the 100 MB Cloudflare request limit and the 110 MB nginx body limit do not cap the file size.
     */
    public static function videoLimitBytes(Env $env): int
    {
        return max(1, $env->int('VIDEO_UPLOAD_LIMIT_MB', 500)) * 1024 * 1024;
    }

    public function api(): Api
    {
        return new Api($this->content, $this->auth, $this->media, $this->limiter, $this->env, null, $this->lifecycle, $this->editorial, $this->lines, $this->releases, $this->quran, $this->approvals);
    }

    public function dashboard(): Dashboard
    {
        return new Dashboard($this->content, $this->auth, $this->media, $this->env, $this->lifecycle, $this->uploads, $this->editorial, $this->lines, $this->releases, $this->quran,
            $this->texts, $this->approvals, $this->textEditor);
    }
}
