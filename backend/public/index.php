<?php
declare(strict_types=1);

// Front controller. Everything except this file lives outside the web root.
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\Request;
use Wadhakkir\Response;

try {
    $app = App::build(Env::load());
    $req = Request::fromGlobals();
    if ($req->path === '/' || $req->path === '') {
        $res = Response::json(200, ['service' => 'wadhakkir-content', 'api' => '/api/v1/manifest']);
    } elseif (strpos($req->path, '/api/') === 0) {
        if ($req->path === '/api/v1/manifest') {
            // Every phone asks this first, so a post whose time has come goes out with the next sync.
            $app->content->runScheduledOnce();
        }
        $res = $app->api()->handle($req);
    } elseif (strpos($req->path, '/admin') === 0) {
        $res = $app->dashboard()->handle($req);
    } elseif ($req->path === '/privacy') {
        // The public privacy policy linked from the app and from Google Play.
        $res = Response::html(200, (string) file_get_contents(__DIR__ . '/../data/privacy.html'));
    } else {
        $res = Response::json(404, ['error' => 'not_found']);
    }
} catch (\Throwable $e) {
    error_log('fatal: ' . get_class($e) . ' ' . $e->getMessage());
    $res = Response::json(500, ['error' => 'server_error']);
}
$res->send();
