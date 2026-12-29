<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * Versioned REST API.
 *
 * Public (read-only, unauthenticated, cacheable):
 *   GET /api/v1/manifest              {schemaVersion, revision, updatedAt}   (ETag / If-None-Match)
 *   GET /api/v1/ramadan               Ramadan dates per region (expected / confirmed)
 *   GET /api/v1/catalog               published editorial catalog (templates, intentions, names, benefits)
 *   GET /api/v1/catalog/worship       published, scholar-reviewed worship library (items, pools, combos)
 *                                     separate from the post change log, so older clients never see it
 *   GET /api/v1/changes?since=&limit= changes strictly after `since`          (ETag / If-None-Match)
 *   GET /api/v1/posts/{id}            one published post (410 + tombstone when archived)
 *   GET /api/v1/media/{id}            media bytes (Range supported, content-addressed ETag)
 *   GET /api/v1/mushaf/{edition}/manifest | /pages/{NNN}.webp   offline Mushaf package (see MushafPackage)
 *
 * Admin (session cookie + X-CSRF-Token header; role checked per route):
 *   POST /api/v1/admin/login | logout, GET /api/v1/admin/me
 *   GET|POST /api/v1/admin/topics, POST /api/v1/admin/topics/{id}/publish|archive
 *   GET|POST /api/v1/admin/posts, PUT /api/v1/admin/posts/{id}, POST .../publish|archive|repost|schedule
 *   POST /api/v1/admin/media
 *
 * The JSON contract contains nothing MySQL-specific, so a Cloudflare Worker + D1 implementation can
 * serve the same endpoints for the unchanged Android client.
 */
final class Api
{
    /** @var ContentService */
    private $content;
    /** @var Auth */
    private $auth;
    /** @var MediaService */
    private $media;
    /** @var RateLimiter */
    private $limiter;
    /** @var Env */
    private $env;
    /** @var MushafPackage */
    private $mushaf;
    /** @var ContentLifecycle|null */
    private $lifecycle;
    /** @var Editorial|null */
    private $editorial;
    /** @var LineBook|null */
    private $lines;
    /** @var AppReleases|null */
    private $releases;
    /** @var QuranTexts|null */
    private $quran;
    /** @var Approvals|null */
    private $approvals;

    public function __construct(ContentService $content, Auth $auth, MediaService $media, RateLimiter $limiter, Env $env, ?MushafPackage $mushaf = null, ?ContentLifecycle $lifecycle = null, ?Editorial $editorial = null, ?LineBook $lines = null, ?AppReleases $releases = null, ?QuranTexts $quran = null, ?Approvals $approvals = null)
    {
        $this->approvals = $approvals;
        $this->quran = $quran;
        $this->releases = $releases;
        $this->lines = $lines;
        $this->editorial = $editorial;
        $this->lifecycle = $lifecycle;
        $this->mushaf = $mushaf ?? new MushafPackage($env->get('MUSHAF_DIR', dirname($env->get('MEDIA_DIR', '/srv/wadhakkir/media/x')) . '/mushaf'));
        $this->content = $content;
        $this->auth = $auth;
        $this->media = $media;
        $this->limiter = $limiter;
        $this->env = $env;
    }

    public function handle(Request $req): Response
    {
        try {
            if (!$this->limiter->allow('api|' . $req->ip, 1200, 60)) {
                return Response::json(429, ['error' => 'rate_limited'], ['Retry-After' => '60']);
            }
            $path = rtrim($req->path, '/');
            if ($path === '/api/v1/health') {
                return Response::json(200, ['status' => 'ok']);
            }
            if (strpos($path, '/api/v1/admin') === 0) {
                return $this->admin($req, substr($path, strlen('/api/v1/admin')));
            }
            if ($req->method !== 'GET' && $req->method !== 'HEAD') {
                return Response::json(405, ['error' => 'method_not_allowed'], ['Allow' => 'GET, HEAD']);
            }
            if ($path === '/api/v1/manifest') {
                $m = $this->content->manifest();
                return Response::json(200, $m)->withEtag('W/"rev-' . $m['revision'] . '"', $req);
            }
            if ($path === '/api/v1/worship') {
                $snapshot = $this->content->worship()->snapshot();
                return Response::json(200, $snapshot)->withEtag('W/"worship-' . hash('sha256', serialize($snapshot)) . '"', $req);
            }
            if ($path === '/api/v1/ramadan') {
                // Ramadan dates per region (expected until the local authority confirms). Plain data file.
                $raw = (string) @file_get_contents(__DIR__ . '/../data/ramadan_dates.json');
                $data = json_decode($raw, true);
                if (!is_array($data)) {
                    return Response::json(503, ['error' => 'unavailable']);
                }
                return Response::json(200, $data)->withEtag('W/"ramadan-' . md5($raw) . '"', $req);
            }
            if ($path === '/api/v1/catalog' && $this->editorial !== null) {
                $c = $this->editorial->catalog();
                return Response::json(200, $c)->withEtag('"cat-' . $c['checksum'] . '"', $req);
            }
            if ($path === '/api/v1/catalog/worship' && $this->editorial !== null) {
                // Separately versioned payload (schemaVersion 1): reviewed, published worship content only.
                $c = $this->editorial->worshipCatalog();
                return Response::json(200, $c)->withEtag('"wcat-' . $c['checksum'] . '"', $req);
            }
            if ($path === '/api/v1/lines' && $this->lines !== null) {
                // The notification lines that differ from the ones bundled in the app (1.0.2 and newer).
                if ($this->approvals !== null) {
                    $this->approvals->applySwitch($this->lines); // «أظهر للناس ما وافقت عليه فقط»; off, it changes nothing
                }
                $c = $this->lines->payload();
                return Response::json(200, $c)->withEtag('"lines-' . $c['checksum'] . '"', $req);
            }
            if ($this->releases !== null && strpos($path, '/api/v1/app/') === 0) {
                return $this->releases->handle($path, $req);
            }
            if ($this->quran !== null && strpos($path, '/api/v1/quran-') === 0) {
                return $this->quran->handle($path, $req) ?? Response::json(404, ['error' => 'not_found']);
            }
            if ($path === '/api/v1/changes') {
                return $this->changes($req);
            }
            if (preg_match('#^/api/v1/posts/([0-9a-f-]{36})$#', $path, $m)) {
                return $this->post($req, $m[1]);
            }
            if (preg_match('#^/api/v1/media/([0-9a-f-]{36})$#', $path, $m)) {
                return $this->media->serve($m[1], $req);
            }
            if (strpos($path, '/api/v1/mushaf/') === 0) {
                return $this->mushaf->handle($path, $req) ?? Response::json(404, ['error' => 'not_found']);
            }
            return Response::json(404, ['error' => 'not_found']);
        } catch (ValidationError $e) {
            return Response::json(422, ['error' => 'validation', 'message' => $e->getMessage()]);
        } catch (\Throwable $e) {
            // Never leak internals; the class name is enough to find it in the server log.
            error_log('api error: ' . get_class($e) . ' ' . $e->getMessage());
            return Response::json(500, ['error' => 'server_error']);
        }
    }

    private function changes(Request $req): Response
    {
        $sinceRaw = $req->query['since'] ?? '0';
        $limitRaw = $req->query['limit'] ?? '200';
        if (!ctype_digit((string) $sinceRaw) || !ctype_digit((string) $limitRaw)) {
            return Response::json(400, ['error' => 'bad_request', 'message' => 'since and limit must be non-negative integers']);
        }
        $data = $this->content->changesSince((int) $sinceRaw, (int) $limitRaw);
        $etag = 'W/"c-' . $data['since'] . '-' . $data['revision'] . '-' . count($data['changes']) . '"';
        return Response::json(200, $data)->withEtag($etag, $req);
    }

    private function post(Request $req, string $id): Response
    {
        $p = $this->content->publicPost($id);
        if ($p === null) {
            return Response::json(404, ['error' => 'not_found']);
        }
        if (!empty($p['archived'])) {
            return Response::json(410, ['error' => 'archived', 'postId' => $id, 'operation' => 'tombstone']);
        }
        return Response::json(200, ['payload' => $p['payload'], 'checksum' => $p['checksum']])
            ->withEtag('"' . $p['checksum'] . '"', $req);
    }

    // ---- admin ----------------------------------------------------------------------------------

    private function admin(Request $req, string $sub): Response
    {
        if (!$req->https && !$this->env->isLocal()) {
            return Response::json(403, ['error' => 'https_required']);
        }
        $this->auth->startSession($req);

        if ($sub === '/login' && $req->method === 'POST') {
            $body = $req->json() ?? [];
            $r = $this->auth->login((string) ($body['email'] ?? ''), (string) ($body['password'] ?? ''), $req->ip);
            return $r['ok']
                ? Response::json(200, ['ok' => true, 'csrfToken' => $this->auth->csrfToken()])
                : Response::json(401, ['ok' => false, 'error' => $r['error']]);
        }
        $editor = $this->auth->editor();
        if ($editor === null) {
            return Response::json(401, ['error' => 'unauthorized']);
        }
        if ($sub === '/me' && $req->method === 'GET') {
            return Response::json(200, [
                'id' => (int) $editor['id'], 'name' => $editor['display_name'], 'role' => $editor['role'],
                'csrfToken' => $this->auth->csrfToken(),
            ]);
        }
        if ($req->method !== 'GET' && !$this->auth->verifyCsrf($req->header('x-csrf-token'))) {
            return Response::json(403, ['error' => 'csrf']);
        }
        if (!$this->auth->can('editor')) {
            return Response::json(403, ['error' => 'forbidden']); // «مراجع شرعي» works on the pages of the dashboard only
        }
        $uid = (int) $editor['id'];
        $body = $req->json() ?? [];

        if ($sub === '/logout' && $req->method === 'POST') {
            $this->auth->logout();
            return Response::json(200, ['ok' => true]);
        }
        if ($sub === '/topics') {
            if ($req->method === 'GET') {
                return Response::json(200, ['topics' => $this->content->topics()]);
            }
            if ($req->method === 'POST') {
                return Response::json(201, ['topic' => $this->content->saveTopic($body, $uid, true)]);
            }
        }
        if (preg_match('#^/topics/([a-z0-9_]{2,64})/(publish|archive)$#', $sub, $m) && $req->method === 'POST') {
            $rev = $m[2] === 'publish'
                ? $this->content->publishTopic($m[1], isset($body['version']) ? (string) $body['version'] : null, $uid)
                : $this->content->archiveTopic($m[1], $uid);
            return Response::json(200, ['revision' => $rev]);
        }
        if ($sub === '/posts') {
            if ($req->method === 'GET') {
                return Response::json(200, ['posts' => $this->content->posts($req->query['topic'] ?? null, $req->query['status'] ?? null)]);
            }
            if ($req->method === 'POST') {
                return Response::json(201, ['postId' => $this->content->createPost($body, $uid)]);
            }
        }
        if (preg_match('#^/posts/([0-9a-f-]{36})$#', $sub, $m) && $req->method === 'PUT') {
            $this->content->saveDraft($m[1], $body, $uid);
            return Response::json(200, ['ok' => true]);
        }
        if (preg_match('#^/posts/([0-9a-f-]{36})/(publish|archive|repost|schedule)$#', $sub, $m) && $req->method === 'POST') {
            switch ($m[2]) {
                case 'publish':
                    $rev = $this->lifecycle !== null
                        ? $this->lifecycle->publishPost($m[1], $uid, (string) ($body['summary'] ?? ''), !empty($body['notify']))
                        : $this->content->publishPost($m[1], $uid, (string) ($body['summary'] ?? ''), !empty($body['notify']));
                    return Response::json(200, ['revision' => $rev]);
                case 'archive':
                    return Response::json(200, ['revision' => $this->content->archivePost($m[1], $uid)]);
                case 'repost':
                    return Response::json(200, ['eventId' => $this->content->repost($m[1], $uid)]);
                default:
                    $at = Validation::optionalDate((string) ($body['publishAt'] ?? ''), 'وقت النشر');
                    if ($at === null) {
                        throw new ValidationError('وقت النشر مطلوب.');
                    }
                    return Response::json(201, ['scheduleId' => $this->content->schedule($m[1], $at, !empty($body['notify']), $uid)]);
            }
        }
        if ($this->lifecycle !== null) {
            $r = $this->lifecycleRoute($req, $sub, $uid, $body);
            if ($r !== null) {
                return $r;
            }
        }
        if ($sub === '/media' && $req->method === 'POST') {
            if (!isset($req->files['file']) || !is_array($req->files['file'])) {
                throw new ValidationError('الملف مطلوب.');
            }
            return Response::json(201, ['mediaId' => $this->media->upload($req->files['file'], $uid)]);
        }
        return Response::json(404, ['error' => 'not_found']);
    }

    /**
     * Unpublish / restore / permanent delete / media removal / history. Permanent deletes require
     * {"confirm": "<the same id>"} in the body so a mistyped URL can never delete anything.
     *
     * @param array<string,mixed> $body
     */
    private function lifecycleRoute(Request $req, string $sub, int $uid, array $body): ?Response
    {
        $l = $this->lifecycle;
        $m = [];
        $confirmed = function (string $id) use ($body): void {
            if ((string) ($body['confirm'] ?? '') !== $id) {
                throw new ValidationError('تأكيد الحذف النهائي مطلوب.');
            }
        };
        if (preg_match('#^/posts/([0-9a-f-]{36})/(unpublish|restore)$#', $sub, $m) && $req->method === 'POST') {
            $rev = $m[2] === 'unpublish' ? $l->unpublishPost($m[1], $uid) : $l->restorePost($m[1], $uid, isset($body['topicId']) ? (string) $body['topicId'] : null);
            return Response::json(200, ['revision' => $rev]);
        }
        if (preg_match('#^/posts/([0-9a-f-]{36})$#', $sub, $m) && $req->method === 'DELETE') {
            $confirmed($m[1]);
            return Response::json(200, $l->deletePost($m[1], $uid));
        }
        if (preg_match('#^/posts/([0-9a-f-]{36})/history$#', $sub, $m) && $req->method === 'GET') {
            $h = $l->publicationHistory($m[1]);
            unset($h['row']['draft_payload']);
            return Response::json(200, $h);
        }
        if (preg_match('#^/topics/([a-z0-9_]{2,64})/impact$#', $sub, $m) && $req->method === 'GET') {
            return Response::json(200, $l->topicImpact($m[1]));
        }
        if (preg_match('#^/topics/([a-z0-9_]{2,64})/restore$#', $sub, $m) && $req->method === 'POST') {
            return Response::json(200, ['revision' => $this->content->publishTopic($m[1], null, $uid)]);
        }
        if (preg_match('#^/topics/([a-z0-9_]{2,64})$#', $sub, $m) && $req->method === 'DELETE') {
            $confirmed($m[1]);
            return Response::json(200, $l->deleteTopic($m[1], (string) ($body['posts'] ?? ''), $uid));
        }
        if (preg_match('#^/media/([0-9a-f-]{36})/usage$#', $sub, $m) && $req->method === 'GET') {
            return Response::json(200, ['usedBy' => $l->mediaUsage($m[1])]);
        }
        if (preg_match('#^/media/([0-9a-f-]{36})$#', $sub, $m) && $req->method === 'DELETE') {
            $confirmed($m[1]);
            return Response::json(200, ['filesRemoved' => $l->deleteMedia($m[1], $uid)]);
        }
        if ($sub === '/deletions' && $req->method === 'GET') {
            if (!$this->auth->can('admin')) {
                return Response::json(403, ['error' => 'forbidden']);
            }
            return Response::json(200, ['deletions' => $l->deletionRecords()]);
        }
        return null;
    }
}
