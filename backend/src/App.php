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
        $app->media = new MediaService(
            $app->pdo,
            $storage,
            $env->int('MAX_IMAGE_BYTES', 5 * 1024 * 1024),
            $env->int('MAX_VIDEO_BYTES', 100 * 1024 * 1024),
            new VideoProcessor($env->get('FFMPEG_BIN', '/usr/bin/ffmpeg'), $env->get('FFPROBE_BIN', '/usr/bin/ffprobe'))
        );
        return $app;
    }

    public function api(): Api
    {
        return new Api($this->content, $this->auth, $this->media, $this->limiter, $this->env, null, $this->lifecycle);
    }

    public function dashboard(): Dashboard
    {
        return new Dashboard($this->content, $this->auth, $this->media, $this->env, $this->lifecycle);
    }
}
