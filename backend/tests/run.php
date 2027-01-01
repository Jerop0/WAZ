<?php
declare(strict_types=1);

// Backend test runner (no framework needed). Runs against a THROWAWAY database named in the env file
// given by WADHAKKIR_TEST_ENV (default /srv/wadhakkir/.env.test). The database name must end in "_test":
// the runner truncates every table in it.
//   WADHAKKIR_TEST_ENV=/srv/wadhakkir/.env.test php tests/run.php
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Checksum;
use Wadhakkir\ContentService;
use Wadhakkir\Env;
use Wadhakkir\ContentLifecycle;
use Wadhakkir\UploadService;
use Wadhakkir\LocalMediaStorage;
use Wadhakkir\Portability;
use Wadhakkir\Request;
use Wadhakkir\ValidationError;

$envPath = getenv('WADHAKKIR_TEST_ENV') ?: '/srv/wadhakkir/.env.test';
$GLOBALS['envPath'] = $envPath;
$env = Env::load($envPath);
if (substr($env->get('DB_NAME'), -5) !== '_test') {
    fwrite(STDERR, "refusing to run: DB_NAME must end in _test\n");
    exit(2);
}
$app = App::build($env);
// The live folder of the app's versions lies beside the media folder: the tests must never write there.
$app->releases = new Wadhakkir\AppReleases($app->pdo, sys_get_temp_dir() . '/wdk-test-app-files', $env->get('APP_PUBLIC_URL'));
$pdo = $app->pdo;
$GLOBALS['failures'] = 0;
$GLOBALS['passes'] = 0;

function reset_db(PDO $pdo): void
{
    foreach (['posts', 'topics', 'content_changes', 'content_revisions', 'repost_events', 'scheduled_publications', 'audit_logs', 'editor_accounts', 'media_assets', 'rate_limits', 'hadith', 'deletion_records', 'upload_sessions', 'post_attachments', 'worship_library', 'editorial_items', 'editorial_versions', 'editorial_links', 'line_state', 'line_layout', 'app_releases', 'quran_texts', 'quran_sources', 'quran_pace', 'text_approvals', 'text_versions', 'dashboard_state'] as $t) {
        $pdo->exec("TRUNCATE TABLE $t");
    }
    $pdo->exec("UPDATE catalog_state SET revision = 0, updated_at = UTC_TIMESTAMP() WHERE id = 1");
    $pdo->exec("UPDATE content_manifest SET revision = 0, updated_at = UTC_TIMESTAMP() WHERE id = 1");
}

function test(string $name, callable $fn): void
{
    global $pdo;
    // WADHAKKIR_TEST_ONLY=word runs the tests whose name contains it, while working on one area. Unset = all.
    $only = (string) getenv('WADHAKKIR_TEST_ONLY');
    if ($only !== '' && strpos($name, $only) === false) {
        return;
    }
    // WADHAKKIR_TEST_SHARD=2/4 runs every fourth test from the second, so parts can run side by side, each on its
    // own *_test database and media folder. Unset = all, as in CI.
    static $number = 0;
    if (sscanf((string) getenv('WADHAKKIR_TEST_SHARD'), '%d/%d', $part, $parts) === 2 && $number++ % $parts !== $part - 1) {
        return;
    }
    reset_db($pdo);
    if (session_status() === PHP_SESSION_ACTIVE) {
        session_write_close();
    }
    $_SESSION = [];
    try {
        $fn();
        $GLOBALS['passes']++;
        fwrite(STDOUT, "  ok   $name\n");
    } catch (Throwable $e) {
        $GLOBALS['failures']++;
        fwrite(STDOUT, "  FAIL $name\n       " . get_class($e) . ': ' . $e->getMessage() . ' @' . basename($e->getFile()) . ':' . $e->getLine() . "\n");
    }
}

/** A media check that cannot run here. Allowed locally; a failure when WADHAKKIR_REQUIRE_MEDIA is set (CI). */
function skip_media(string $why): void
{
    if (getenv('WADHAKKIR_REQUIRE_MEDIA')) {
        throw new RuntimeException('media check could not run: ' . trim($why));
    }
    fwrite(STDOUT, $why);
}

function check($cond, string $msg = 'assertion failed'): void
{
    if (!$cond) {
        throw new RuntimeException($msg);
    }
}

function same($expected, $actual, string $what = 'value'): void
{
    if ($expected !== $actual) {
        throw new RuntimeException("$what: expected " . var_export($expected, true) . ' got ' . var_export($actual, true));
    }
}

function throws(string $class, callable $fn, string $what = 'call'): void
{
    try {
        $fn();
    } catch (Throwable $e) {
        if ($e instanceof $class) {
            return;
        }
        throw new RuntimeException("$what threw " . get_class($e) . ", expected $class: " . $e->getMessage());
    }
    throw new RuntimeException("$what should have thrown $class");
}

function postInput(array $over = []): array
{
    return array_merge([
        'topic_id' => 'death_hereafter', 'section' => 'POSTS', 'type' => 'ARTICLE', 'title' => 'عنوان تجريبي',
        'body' => 'نص تجريبي للمنشور.', 'category' => 'hereafter', 'language' => 'ar', 'notification_eligible' => 1, 'sort_order' => 0,
    ], $over);
}

function seedTopic(ContentService $c, string $id = 'death_hereafter'): void
{
    $c->saveTopic(['topic_id' => $id, 'title' => 'الموت والآخرة', 'section' => 'POSTS'], null, true);
    $c->publishTopic($id, '1.0', null);
}

function newPublished(ContentService $c, array $over = []): string
{
    $id = $c->createPost(postInput($over), null);
    $c->publishPost($id, null, 'first');
    return $id;
}

function api(App $app, string $method, string $path, array $query = [], array $headers = [], ?array $json = null, bool $https = true, array $files = []): Wadhakkir\Response
{
    $req = new Request($method, $path, $query, $headers, [], $files, $json === null ? '' : json_encode($json), '10.0.0.1', $https);
    return $app->api()->handle($req);
}

function decode(Wadhakkir\Response $r): array
{
    $d = json_decode($r->body, true);
    return is_array($d) ? $d : [];
}

function makeEditor(App $app, string $email = 'ed@example.org', string $pw = 'correct horse battery', string $role = 'editor'): int
{
    return $app->auth->createEditor($email, 'محرر', $pw, $role);
}

function pngFile(int $w = 8, int $h = 8): string
{
    $path = tempnam(sys_get_temp_dir(), 'wdk');
    $im = imagecreatetruecolor($w, $h);
    imagepng($im, (string) $path);
    imagedestroy($im);
    return (string) $path;
}

fwrite(STDOUT, "WADHAKKIR backend tests (db: " . $env->get('DB_NAME') . ")\n");

// ---------------------------------------------------------------- migrations / schema
test('migrations are idempotent and create every required table', function () use ($pdo) {
    $tables = $pdo->query('SHOW TABLES')->fetchAll(PDO::FETCH_COLUMN);
    foreach (['topics', 'posts', 'content_revisions', 'content_manifest', 'content_changes', 'repost_events', 'editor_accounts', 'audit_logs', 'scheduled_publications', 'media_assets', 'schema_migrations'] as $t) {
        check(in_array($t, $tables, true), "missing table $t");
    }
    $out = shell_exec('WADHAKKIR_ENV=' . escapeshellarg($GLOBALS['envPath'] ?? '/srv/wadhakkir/.env.test') . ' php ' . escapeshellarg(__DIR__ . '/../bin/migrate.php') . ' 2>&1');
    check(strpos((string) $out, 'up to date') !== false, 'second migrate run must be a no-op: ' . $out);
});

test('worship library exposes published items, protects draft edits and drops archived targets', function () use ($app) {
    $c = $app->content;
    $lib = $c->worship();
    seedTopic($c);
    $pid = newPublished($c);
    $lib->save('slots', ['context' => '21:00', 'posts' => [$pid], 'enabled' => 1], null);
    $lib->save('intentions', ['context' => 'work', 'label' => 'عمل', 'detail' => 'تجربة'], null);
    $lib->save('names', ['label' => 'مثال', 'detail' => 'معنى تجريبي', 'reference' => 'مصدر تجريبي', 'enabled' => 1], null);
    $id = $c->saveHadith(null, ['collection' => 'اختبار', 'text' => 'نص تجريبي'], null);
    $c->publishHadith($id, null);
    $c->saveHadith($id, ['collection' => 'اختبار', 'text' => 'مسودة جديدة'], null);
    $data = decode(api($app, 'GET', '/api/v1/worship'));
    same('نص تجريبي', $data['hadith'][0]['text']);
    same([$pid], $data['slots'][0]['posts']);
    same('مثال', $data['names'][0]['label']);
    same([], $data['intentions']);
    foreach (['posts', 'hadith'] as $type) {
        $lib->archive($type, array_column($lib->cards($type), 'stamp', 'id'), 1, null);
    }
    same([], $lib->snapshot()['slots']);
    same([], $lib->snapshot()['hadith']);
    throws(ValidationError::class, function () use ($lib, $pid) {
        $lib->save('slots', ['context' => '21:00', 'posts' => [$pid]], null);
    }, 'archived post');
});

test('bulk archive refuses stale rows or count mismatch and rolls back the entire batch', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $a = newPublished($c);
    $b = newPublished($c);
    $lib = $c->worship();
    $selection = array_column($lib->cards('posts'), 'stamp', 'id');
    throws(ValidationError::class, function () use ($lib, $selection) { $lib->archive('posts', $selection, 1, null); }, 'wrong count');
    $selection[max($a, $b)] = 'stale';
    throws(ValidationError::class, function () use ($lib, $selection) { $lib->archive('posts', $selection, 2, null); }, 'stale batch');
    same(2, count($c->posts(null, 'PUBLISHED')));
});

test('migration 005 upgrades a pre-005 database without losing posts, topics, media or history', function () use ($app, $pdo) {
    $c = $app->content;
    seedTopic($c);
    seedTopic($c, 'character_general');
    $png = pngFile();
    $thumb = $app->media->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $png, 'name' => 'a.png'], null);
    $kept = newPublished($c, ['title' => 'منشور باقٍ', 'thumbnail_media_id' => $thumb]);
    $moved = newPublished($c, ['title' => 'حسن الخلق', 'topic_id' => 'character_general']);
    // Rebuild the state a release before 005 left behind.
    $pdo->exec("UPDATE topics SET section = 'CHARACTER' WHERE topic_id = 'character_general'");
    $pdo->exec("UPDATE posts SET section = 'CHARACTER' WHERE post_id = " . $pdo->quote($moved));
    $pdo->exec('DROP TABLE post_attachments');
    $pdo->exec("DELETE FROM schema_migrations WHERE version = '005_attachments_ramadan'");
    $snapshot = function () use ($pdo) {
        $out = [];
        foreach (['posts', 'topics'] as $t) {
            $rows = $pdo->query("SELECT * FROM $t ORDER BY 1")->fetchAll(PDO::FETCH_ASSOC);
            foreach ($rows as &$r) {
                unset($r['section']);
            }
            unset($r);
            $out[$t] = $rows;
        }
        foreach (['media_assets', 'content_revisions', 'content_changes', 'content_manifest'] as $t) {
            $out[$t] = $pdo->query("SELECT * FROM $t ORDER BY 1")->fetchAll(PDO::FETCH_ASSOC);
        }
        return $out;
    };
    $before = $snapshot();
    $migrate = 'WADHAKKIR_ENV=' . escapeshellarg($GLOBALS['envPath']) . ' php ' . escapeshellarg(__DIR__ . '/../bin/migrate.php') . ' 2>&1';
    check(strpos((string) shell_exec($migrate), 'applied 005_attachments_ramadan') !== false, '005 applied');
    check(strpos((string) shell_exec($migrate), 'up to date') !== false, 'second run is a no-op');
    same($before, $snapshot(), 'everything except the section is untouched');
    same('POSTS', $c->postRow($moved)['section'], 'former section is now a topic inside POSTS');
    same('POSTS', $c->postRow($kept)['section']);
    same(0, (int) $pdo->query('SELECT COUNT(*) FROM post_attachments')->fetchColumn(), 'attachments table ready and empty');
    $c->addAttachment($moved, $thumb, [], null);
    same(1, count($c->postPayload($c->postRow($moved))['attachments']), 'attachments work after the upgrade');
    @unlink($png);
});

test('checksum matches the Android known vector', function () {
    same('e7ebdec7ec0da82b7aae5ba8f24f6f7248cbf60f14b2c4e98d288ebfc9eb5e36', Checksum::post('id', 2, 'عنوان', 'نص'));
});

// ---------------------------------------------------------------- versioning
test('topic v1.0 -> v1.1 -> v2.0 keeps stable post ids and only ships changed posts', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $ids = [newPublished($c, ['title' => 'منشور أ']), newPublished($c, ['title' => 'منشور ب']), newPublished($c, ['title' => 'منشور ج'])];
    $afterV10 = $c->manifest()['revision'];
    same(4, count(array_filter($c->changesSince(0, 100)['changes'], function ($ch) { return $ch['entityType'] === 'post' || $ch['entityType'] === 'topic'; })), 'v1.0 = topic + 3 posts');

    // v1.1: edit ONE post (draft -> publish). Same id, revision 2.
    $c->saveDraft($ids[1], postInput(['title' => 'منشور ب', 'body' => 'نص مصحَّح']), null);
    $c->publishPost($ids[1], null, 'تصحيح');
    $c->publishTopic('death_hereafter', '1.1', null);
    $delta = $c->changesSince($afterV10, 100)['changes'];
    $postChanges = array_values(array_filter($delta, function ($ch) { return $ch['entityType'] === 'post'; }));
    same(1, count($postChanges), 'only the edited post is shipped');
    same($ids[1], $postChanges[0]['entityId'], 'stable id');
    same(2, $postChanges[0]['entityRevision'], 'post revision');
    same(3, (int) $pdoCount = (int) $app->pdo->query("SELECT COUNT(*) FROM posts")->fetchColumn(), 'still three posts');
    $topic = array_values(array_filter($delta, function ($ch) { return $ch['entityType'] === 'topic'; }))[0];
    same('1.1', $topic['payload']['currentVersion'], 'topic display version');

    // v2.0: a NEW fourth post; the other three are untouched.
    $afterV11 = $c->manifest()['revision'];
    $fourth = newPublished($c, ['title' => 'منشور د']);
    $c->publishTopic('death_hereafter', '2.0', null);
    $delta2 = array_values(array_filter($c->changesSince($afterV11, 100)['changes'], function ($ch) { return $ch['entityType'] === 'post'; }));
    same(1, count($delta2), 'only the new post');
    same($fourth, $delta2[0]['entityId']);
    same(1, $delta2[0]['entityRevision']);
    same(4, (int) $app->pdo->query("SELECT COUNT(*) FROM posts")->fetchColumn(), 'four posts');
});

test('topic version is independent of post revisions and the manifest revision', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = newPublished($c);
    $c->publishTopic('death_hereafter', '3.7', null);
    $row = $c->topicRow('death_hereafter');
    same('3.7', $row['current_version']);
    same(1, (int) $c->postRow($id)['post_revision']);
    same('3.7', $c->changesSince(0, 100)['changes'][2]['payload']['currentVersion'], 'topic change carries the display version');
    throws(ValidationError::class, function () use ($c) { $c->publishTopic('death_hereafter', 'abc', null); }, 'bad version');
});

// ---------------------------------------------------------------- manifest / changes
test('global revision is strictly increasing and contiguous; changes are ordered and incremental', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    for ($i = 0; $i < 5; $i++) {
        newPublished($c, ['title' => "منشور $i"]);
    }
    $all = $c->changesSince(0, 100);
    $revs = array_map(function ($x) { return $x['revision']; }, $all['changes']);
    $sorted = $revs;
    sort($sorted);
    same($sorted, $revs, 'ascending');
    same(range(1, count($revs)), $revs, 'contiguous from 1');
    same($c->manifest()['revision'], $all['revision'], 'covers everything');
    $page1 = $c->changesSince(0, 2);
    check($page1['hasMore'] === true && count($page1['changes']) === 2, 'paging');
    same(2, $page1['revision'], 'revision of a partial page is its last change');
    $page2 = $c->changesSince($page1['revision'], 100);
    same(3, $page2['changes'][0]['revision'], 'resumes exactly after the cursor');
    $none = $c->changesSince($c->manifest()['revision'], 10);
    same([], $none['changes'], 'nothing newer');
    same($c->manifest()['revision'], $none['revision']);
});

test('every post change carries a verifiable checksum bound to its revision', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = newPublished($c);
    $c->saveDraft($id, postInput(['body' => 'v2']), null);
    $c->publishPost($id, null);
    foreach ($c->changesSince(0, 100)['changes'] as $ch) {
        if ($ch['entityType'] !== 'post' || $ch['operation'] !== 'upsert') {
            continue;
        }
        $p = $ch['payload'];
        same(Checksum::post($p['postId'], $p['postRevision'], $p['title'], $p['body']), $ch['checksum'], 'checksum');
        same($ch['entityRevision'], $p['postRevision']);
    }
});

test('manifest and changes endpoints support ETag / If-None-Match', function () use ($app) {
    seedTopic($app->content);
    $r = api($app, 'GET', '/api/v1/manifest');
    same(200, $r->status);
    $etag = $r->headers['ETag'];
    $r2 = api($app, 'GET', '/api/v1/manifest', [], ['If-None-Match' => $etag]);
    same(304, $r2->status);
    same('', $r2->body);
    newPublished($app->content);
    same(200, api($app, 'GET', '/api/v1/manifest', [], ['If-None-Match' => $etag])->status, 'new revision invalidates the ETag');
    $c1 = api($app, 'GET', '/api/v1/changes', ['since' => '0']);
    same(200, $c1->status);
    same(304, api($app, 'GET', '/api/v1/changes', ['since' => '0'], ['If-None-Match' => $c1->headers['ETag']])->status);
});

test('public API validates its input and is read-only', function () use ($app) {
    same(400, api($app, 'GET', '/api/v1/changes', ['since' => '-1'])->status);
    same(400, api($app, 'GET', '/api/v1/changes', ['since' => 'x'])->status);
    same(405, api($app, 'POST', '/api/v1/manifest')->status);
    same(404, api($app, 'GET', '/api/v1/nope')->status);
    same(404, api($app, 'GET', '/api/v1/posts/00000000-0000-4000-8000-000000000000')->status);
    same(404, api($app, 'GET', '/api/v1/posts/../../etc/passwd')->status);
});

// ---------------------------------------------------------------- edits, reposts, tombstones
test('a normal edit does not re-notify; "notify" and explicit repost create distinct events on the same post', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = newPublished($c);
    $c->saveDraft($id, postInput(['body' => 'تعديل عادي']), null);
    $c->publishPost($id, null, 'edit', false);
    same(0, (int) $app->pdo->query('SELECT COUNT(*) FROM repost_events')->fetchColumn(), 'plain edit creates no repost');
    $before = $c->manifest()['revision'];

    $c->saveDraft($id, postInput(['body' => 'تعديل مهم']), null);
    $c->publishPost($id, null, 'important', true);
    $events = $app->pdo->query('SELECT * FROM repost_events')->fetchAll();
    same(1, count($events), 'notify creates exactly one event');
    same('update', $events[0]['reason']);
    same($id, $events[0]['post_id'], 'same stable post id');

    $eventId = $c->repost($id, null);
    check($eventId !== $events[0]['event_id'], 'a repost is a distinct event');
    same(2, (int) $app->pdo->query('SELECT COUNT(*) FROM repost_events')->fetchColumn());
    same(1, (int) $app->pdo->query('SELECT COUNT(*) FROM posts')->fetchColumn(), 'no duplicate post');
    $kinds = array_map(function ($ch) { return $ch['entityType']; }, $c->changesSince($before, 100)['changes']);
    check(in_array('repost', $kinds, true), 'repost is in the change feed');
});

test('the first publication never creates a repost even with notify', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = $c->createPost(postInput(), null);
    $c->publishPost($id, null, '', true);
    same(0, (int) $app->pdo->query('SELECT COUNT(*) FROM repost_events')->fetchColumn());
});

test('archive writes a tombstone, keeps the row and history, and hides the post', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = newPublished($c);
    $before = $c->manifest()['revision'];
    $c->archivePost($id, null);
    $ch = $c->changesSince($before, 10)['changes'];
    same(1, count($ch));
    same('tombstone', $ch[0]['operation']);
    same(null, $ch[0]['payload']);
    same('ARCHIVED', $c->postRow($id)['status'], 'row kept');
    same(1, (int) $app->pdo->query("SELECT COUNT(*) FROM content_revisions WHERE post_id = '$id'")->fetchColumn(), 'revision history kept');
    same(410, api($app, 'GET', "/api/v1/posts/$id")->status);
    throws(ValidationError::class, function () use ($c, $id) { $c->repost($id, null); }, 'repost of an archived post');
    // Re-publishing an archived post brings it back with a higher revision (same id).
    $c->publishPost($id, null);
    same(2, (int) $c->postRow($id)['post_revision']);
    same(200, api($app, 'GET', "/api/v1/posts/$id")->status);
});

test('unpublished drafts are invisible; editing a published post keeps serving the live text until publish', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $draft = $c->createPost(postInput(['title' => 'مسودة']), null);
    same(404, api($app, 'GET', "/api/v1/posts/$draft")->status, 'draft not public');
    same(0, count($c->changesSince(0, 50)['changes']) - 1, 'only the topic change exists');
    $id = newPublished($c, ['title' => 'حي']);
    $c->saveDraft($id, postInput(['title' => 'حي', 'body' => 'نص مسودة معلّق']), null);
    $live = decode(api($app, 'GET', "/api/v1/posts/$id"));
    check($live['payload']['body'] !== 'نص مسودة معلّق', 'live text unchanged by a draft');
    $c->publishPost($id, null);
    same('نص مسودة معلّق', decode(api($app, 'GET', "/api/v1/posts/$id"))['payload']['body']);
});

// ---------------------------------------------------------------- atomic publication
test('a failure during publication rolls back everything and never advances the manifest', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = newPublished($c);
    $rev = $c->manifest()['revision'];
    $postRev = (int) $c->postRow($id)['post_revision'];
    try {
        $c->transaction(function () use ($c, $id) {
            $c->saveDraft($id, postInput(['body' => 'لن يُنشر']), null);
            $c->publishPost($id, null, 'will roll back');
            throw new RuntimeException('simulated crash after writing');
        });
        throw new LogicException('expected failure');
    } catch (RuntimeException $e) {
        same('simulated crash after writing', $e->getMessage());
    }
    same($rev, $c->manifest()['revision'], 'manifest unchanged');
    same($postRev, (int) $c->postRow($id)['post_revision'], 'post revision unchanged');
    same($rev, count($c->changesSince(0, 100)['changes']), 'no partial change rows');
});

test('an invalid pending draft cannot be published and changes nothing', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = newPublished($c);
    $rev = $c->manifest()['revision'];
    $app->pdo->prepare('UPDATE posts SET draft_payload = ? WHERE post_id = ?')->execute([json_encode(postInput(['category' => 'bogus'])), $id]);
    throws(ValidationError::class, function () use ($c, $id) { $c->publishPost($id, null); }, 'publish invalid draft');
    same($rev, $c->manifest()['revision']);
});

// ---------------------------------------------------------------- validation
test('server-side validation rejects bad input', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    foreach ([
        'bad topic id' => ['topic_id' => 'Bad Topic!'],
        'unknown topic' => ['topic_id' => 'nope_topic'],
        'empty title' => ['title' => ' '],
        'huge body' => ['body' => str_repeat('ا', 20001)],
        'bad category' => ['category' => 'sports'],
        'bad section' => ['section' => 'ADMIN'],
        'non-https video' => ['video_url' => 'http://example.org/v.mp4'],
        'javascript url' => ['video_url' => 'javascript:alert(1)'],
        'bad media id' => ['thumbnail_media_id' => '../../etc/passwd'],
        'unknown media id' => ['thumbnail_media_id' => '00000000-0000-4000-8000-000000000000'],
        'bad date' => ['expires_at' => 'not a date'],
        'control chars' => ['title' => "عن\x00وان"],
    ] as $label => $over) {
        throws(ValidationError::class, function () use ($c, $over) { $c->createPost(postInput($over), null); }, $label);
    }
    throws(ValidationError::class, function () use ($c) { $c->saveTopic(['topic_id' => 'x', 'title' => 'y'], null, true); }, 'short topic id');
    throws(ValidationError::class, function () use ($c) { $c->saveTopic(['topic_id' => 'death_hereafter', 'title' => 'مكرر'], null, true); }, 'duplicate topic');
});

test('SQL injection strings are stored as data and never executed', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $evil = "x'; DROP TABLE posts; -- ";
    $id = $c->createPost(postInput(['title' => $evil . 'ab', 'source' => $evil]), null);
    same($evil . 'ab', $c->postRow($id)['title']);
    check((int) $app->pdo->query('SELECT COUNT(*) FROM posts')->fetchColumn() === 1);
});

// ---------------------------------------------------------------- scheduling
test('scheduled publication: past times rejected, due posts published exactly once, archived cancels', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = $c->createPost(postInput(), null);
    throws(ValidationError::class, function () use ($c, $id) { $c->schedule($id, gmdate('Y-m-d H:i:s', time() - 60), false, null); }, 'past');
    $sid = $c->schedule($id, gmdate('Y-m-d H:i:s', time() + 3600), false, null);
    same(0, $c->runScheduled(), 'not due yet');
    $app->pdo->prepare("UPDATE scheduled_publications SET publish_at = ? WHERE id = ?")->execute([gmdate('Y-m-d H:i:s', time() - 5), $sid]);
    same(1, $c->runScheduled());
    same('PUBLISHED', $c->postRow($id)['status']);
    same(0, $c->runScheduled(), 'exactly once');
    $id2 = $c->createPost(postInput(['title' => 'آخر']), null);
    $c->publishPost($id2, null);
    $sid2 = $c->schedule($id2, gmdate('Y-m-d H:i:s', time() + 3600), false, null);
    $c->archivePost($id2, null);
    same('cancelled', $app->pdo->query("SELECT status FROM scheduled_publications WHERE id = $sid2")->fetchColumn());
});

// ---------------------------------------------------------------- authentication / authorization
test('passwords are hashed, login is generic on failure and locks after repeated failures', function () use ($app) {
    makeEditor($app);
    $hash = $app->pdo->query('SELECT password_hash FROM editor_accounts')->fetchColumn();
    check($hash !== 'correct horse battery' && password_verify('correct horse battery', $hash), 'stored as a password hash');
    throws(ValidationError::class, function () use ($app) { makeEditor($app, 'weak@example.org', 'short'); }, 'weak password');
    $r1 = $app->auth->login('ed@example.org', 'wrong', '10.1.1.1');
    $r2 = $app->auth->login('nobody@example.org', 'wrong', '10.1.1.2');
    same($r1['error'], $r2['error'], 'same message for unknown and wrong-password accounts');
    for ($i = 0; $i < 8; $i++) {
        $app->auth->login('ed@example.org', 'wrong', '10.1.1.' . (10 + $i));
    }
    $locked = $app->auth->login('ed@example.org', 'correct horse battery', '10.1.1.99');
    check($locked['ok'] === false, 'locked even with the right password');
});

test('login is rate limited per IP', function () use ($app) {
    // Never depend on whether this slow password loop happens to cross a 15-minute boundary.
    $now = 899;
    $limiter = new Wadhakkir\RateLimiter($app->pdo, function () use (&$now) { return $now; });
    $auth = new Wadhakkir\Auth($app->pdo, $app->env, $limiter);
    for ($i = 0; $i < 25; $i++) {
        $r = $auth->login('x' . $i . '@example.org', 'whatever', '10.9.9.9');
        same($i >= 20, strpos((string) $r['error'], 'كثيرة') !== false, 'IP boundary ' . $i);
    }
    $now++;
    $r = $auth->login('x25@example.org', 'whatever', '10.9.9.9');
    same(false, strpos((string) $r['error'], 'كثيرة'), 'new window');
});

test('admin API requires authentication, CSRF, HTTPS and respects roles', function () use ($app, $env) {
    same(401, api($app, 'GET', '/api/v1/admin/topics')->status, 'anonymous');
    same(401, api($app, 'POST', '/api/v1/admin/posts', [], [], postInput())->status, 'anonymous write');
    makeEditor($app);
    // Plain HTTP is refused outside local development.
    $prod = App::build(new Env(array_merge(['APP_ENV' => 'production'], [
        'APP_PUBLIC_URL' => 'https://example.org', 'DB_NAME' => 'x', 'DB_USER' => 'x', 'DB_PASS' => 'x',
        'MEDIA_DIR' => sys_get_temp_dir() . '/wdk-test-media',
    ])), $app->pdo);
    same(403, api($prod, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery'], false)->status, 'http refused in production');
});

test('admin API session flow: login, CSRF enforced on writes, create/publish/archive', function () use ($app) {
    makeEditor($app);
    // PHP CLI has no cookie jar; start a session manually exactly as the entry point would.
    $bad = api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'nope']);
    same(401, $bad->status);
    $ok = api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery']);
    same(200, $ok->status, 'login');
    $csrf = decode($ok)['csrfToken'];
    same(200, api($app, 'GET', '/api/v1/admin/me')->status);
    same(403, api($app, 'POST', '/api/v1/admin/topics', [], [], ['topic_id' => 'death_hereafter', 'title' => 'الموت'])->status, 'missing CSRF');
    same(403, api($app, 'POST', '/api/v1/admin/topics', [], ['X-CSRF-Token' => 'forged'], ['topic_id' => 'death_hereafter', 'title' => 'الموت'])->status, 'wrong CSRF');
    same(201, api($app, 'POST', '/api/v1/admin/topics', [], ['X-CSRF-Token' => $csrf], ['topic_id' => 'death_hereafter', 'title' => 'الموت'])->status);
    same(200, api($app, 'POST', '/api/v1/admin/topics/death_hereafter/publish', [], ['X-CSRF-Token' => $csrf], ['version' => '1.0'])->status);
    $created = api($app, 'POST', '/api/v1/admin/posts', [], ['X-CSRF-Token' => $csrf], postInput());
    same(201, $created->status);
    $pid = decode($created)['postId'];
    same(422, api($app, 'POST', '/api/v1/admin/posts', [], ['X-CSRF-Token' => $csrf], postInput(['category' => 'x']))->status, 'validation -> 422');
    same(200, api($app, 'POST', "/api/v1/admin/posts/$pid/publish", [], ['X-CSRF-Token' => $csrf], ['summary' => 'x'])->status);
    same(200, api($app, 'GET', "/api/v1/posts/$pid")->status);
    same(200, api($app, 'POST', "/api/v1/admin/posts/$pid/archive", [], ['X-CSRF-Token' => $csrf])->status);
    same(410, api($app, 'GET', "/api/v1/posts/$pid")->status);
    same(200, api($app, 'POST', '/api/v1/admin/logout', [], ['X-CSRF-Token' => $csrf])->status);
    same(401, api($app, 'GET', '/api/v1/admin/me')->status, 'logged out');
});

test('public endpoints expose no admin data and secrets never appear in responses', function () use ($app) {
    seedTopic($app->content);
    newPublished($app->content);
    makeEditor($app);
    foreach (['/api/v1/manifest', '/api/v1/changes'] as $p) {
        $body = api($app, 'GET', $p)->body;
        foreach (['password', 'DB_PASS', 'editor', 'ed@example.org', 'draft_payload'] as $needle) {
            check(stripos($body, $needle) === false, "$p leaks $needle");
        }
    }
});

// ---------------------------------------------------------------- media
test('uploads: type sniffing, size limits, safe keys, no executables', function () use ($app) {
    $m = $app->media;
    $png = pngFile();
    $id = $m->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $png, 'name' => '../../evil.php.png'], null);
    $row = $app->content->mediaRow($id);
    same('IMAGE', $row['kind']);
    same('image/png', $row['mime']);
    same(hash_file('sha256', $png), $row['sha256'], 'sha256 stored');
    check((bool) preg_match('/^[0-9a-f]{32}\.png$/', $row['storage_key']), 'generated key, extension from sniffed type');
    check(strpos($row['original_name'], '/') === false && strpos($row['original_name'], '..') === false || strpos($row['original_name'], '/') === false, 'name sanitised');

    $php = tempnam(sys_get_temp_dir(), 'wdk');
    file_put_contents($php, '<?php system($_GET["c"]);');
    throws(ValidationError::class, function () use ($m, $php) { $m->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $php, 'name' => 'shell.jpg'], null); }, 'php disguised as jpg');
    $html = tempnam(sys_get_temp_dir(), 'wdk');
    file_put_contents($html, '<html><script>alert(1)</script></html>');
    throws(ValidationError::class, function () use ($m, $html) { $m->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $html, 'name' => 'x.png'], null); }, 'html disguised as png');
    $fakePng = tempnam(sys_get_temp_dir(), 'wdk');
    file_put_contents($fakePng, "\x89PNG\r\n\x1a\n" . str_repeat('A', 50));
    throws(ValidationError::class, function () use ($m, $fakePng) { $m->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $fakePng, 'name' => 'x.png'], null); }, 'corrupt image');
    throws(ValidationError::class, function () use ($m) { $m->upload(['error' => UPLOAD_ERR_NO_FILE], null); }, 'no file');
    throws(ValidationError::class, function () use ($m) { $m->upload(['error' => UPLOAD_ERR_INI_SIZE], null); }, 'php size limit');

    $tiny = new Wadhakkir\MediaService($app->pdo, new LocalMediaStorage(sys_get_temp_dir() . '/wdk-test-media'), 10, 10);
    throws(ValidationError::class, function () use ($tiny, $png) { $tiny->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $png, 'name' => 'a.png'], null); }, 'over size limit');
    foreach ([$png, $php, $html, $fakePng] as $f) {
        @unlink($f);
    }
});

test('storage refuses path traversal keys', function () {
    $s = new LocalMediaStorage(sys_get_temp_dir() . '/wdk-test-media');
    foreach (['../../etc/passwd', '/etc/passwd', 'a/b.png', "x\0.png", 'shell.php', str_repeat('a', 32) . '.php.png'] as $key) {
        throws(InvalidArgumentException::class, function () use ($s, $key) { $s->open($key); }, "key $key");
    }
});

test('media endpoint: content-addressed ETag, Range support, 404 for unknown/invalid ids', function () use ($app) {
    $png = pngFile(16, 16);
    $id = $app->media->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $png, 'name' => 'a.png'], null);
    $r = api($app, 'GET', "/api/v1/media/$id");
    same(200, $r->status);
    same('image/png', $r->headers['Content-Type']);
    same(filesize($png), (int) $r->headers['Content-Length']);
    $etag = $r->headers['ETag'];
    same(304, api($app, 'GET', "/api/v1/media/$id", [], ['If-None-Match' => $etag])->status);
    $part = api($app, 'GET', "/api/v1/media/$id", [], ['Range' => 'bytes=0-9']);
    same(206, $part->status);
    same('10', $part->headers['Content-Length']);
    same(416, api($app, 'GET', "/api/v1/media/$id", [], ['Range' => 'bytes=99999-'])->status);
    same(404, api($app, 'GET', '/api/v1/media/00000000-0000-4000-8000-000000000000')->status);
    same(404, api($app, 'GET', '/api/v1/media/..%2f..%2fetc')->status);
    @unlink($png);
});

test('media metadata travels in the change feed (thumbnail + video) with verifiable SHA-256, separate from text', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $png = pngFile();
    $thumb = $app->media->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $png, 'name' => 't.png'], null);
    $mp4 = tempnam(sys_get_temp_dir(), 'wdk') . '.mp4';
    // A real, decodable H.264 clip: uploads are now probed and an undecodable file is refused.
    exec('ffmpeg -v error -f lavfi -i testsrc=size=160x120:rate=10 -t 1 -c:v libx264 -pix_fmt yuv420p ' . escapeshellarg($mp4), $o, $code);
    $mime = $code === 0 ? (new finfo(FILEINFO_MIME_TYPE))->file($mp4) : 'none';
    if ($mime !== 'video/mp4') {
        skip_media("       (skipping video part: finfo reports $mime)\n");
        $video = null;
    } else {
        $video = $app->media->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $mp4, 'name' => 'v.mp4'], null);
    }
    $id = $c->createPost(postInput(['type' => $video ? 'VIDEO' : 'ARTICLE', 'thumbnail_media_id' => $thumb, 'video_media_id' => (string) $video]), null);
    $c->publishPost($id, null);
    $media = array_values(array_filter($c->changesSince(0, 100)['changes'], function ($ch) { return $ch['entityType'] === 'media'; }));
    check(count($media) >= 1, 'media metadata emitted');
    foreach ($media as $m) {
        $row = $c->mediaRow($m['entityId']);
        same($row['sha256'], $m['payload']['sha256']);
        same($row['sha256'], $m['checksum']);
        same(0, strpos($m['payload']['url'], 'http'), 'absolute url');
        check(strpos(json_encode($m), 'storage_key') === false, 'storage key never leaves the server');
    }
    $post = array_values(array_filter($c->changesSince(0, 100)['changes'], function ($ch) { return $ch['entityType'] === 'post'; }))[0];
    check($post['payload']['thumbnailUrl'] !== null, 'post references the thumbnail by url');
    @unlink($png);
    @unlink($mp4);
});

// ---------------------------------------------------------------- hadith, topic codes, legacy import
// ---------------------------------------------------------------- the texts of the Quran page
test('quran texts: a source is asked once, its answer is kept whole, and silence is never another text', function () use ($app) {
    $asked = [];
    $answers = [];
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $url) use (&$asked, &$answers): array {
        $asked[] = $url;
        foreach ($answers as $part => $a) {
            if (strpos($url, $part) !== false) {
                return $a;
            }
        }
        return [0, ''];
    });
    $get = function (string $path) use ($q): Wadhakkir\Response { return $q->handle('/api/v1/quran-text/' . $path, new Request('GET', '/api/v1/quran-text/' . $path)); };
    same(503, $get('mokhtasar/67/1')->status, 'the source is silent');
    $text = '_تعاظم وكثر_ خير الله {الملك} ¬١ حاشية¥';
    $answers = ['aya/tafsir-mokhtasar/67/1' => [200, json_encode(['content' => $text, 'aya_number' => 1])], 'word/eerab-word/67/1/2' => [200, json_encode(['content' => 'اسم موصول', 'word' => 'الَّذِي'])],
        'word/word-pic' => [404, '{"error":"Word not found."}'], 'amaaken' => [200, json_encode(['content' => '', 'word' => 'x'])]];
    $asked = [];
    $r = $get('mokhtasar/67/1');
    same([200, $text], [$r->status, decode($r)['text']], 'every sign of the source stays');
    check(strpos(decode($r)['book'], 'المختصر') === 0, 'with its book');
    $get('mokhtasar/67/1');
    same(1, count($asked), 'asked once');
    same('الَّذِي', decode($get('eerab/67/1/2'))['word'], 'the word goes with the answer');
    same([404, 404], [$get('pic/2/60/9')->status, $get('amaaken/2/61/20')->status], 'nothing here');
    foreach (['mokhtasar/115/1', 'mokhtasar/67/31', 'mokhtasar/67', 'eerab/67/1', 'fawaed/page/605', 'fadael-sowar/1', 'tr-unknown_key/1/1'] as $bad) {
        same(404, $get($bad)->status, $bad);
    }
    $q->change('mokhtasar', ['is_on' => 0]);
    same(404, $get('mokhtasar/67/1')->status, 'switched off in the dashboard');
    same(1, $q->clear('mokhtasar'));
});

test('quran words: a whole ayah in one request, one word as a single object, and a silent source is asked again', function () use ($app) {
    $asked = [];
    $answers = [];
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $url) use (&$asked, &$answers): array {
        $asked[] = substr($url, strpos($url, '/word/'));
        return $answers[count($asked) - 1] ?? [0, ''];
    });
    $get = function (string $path) use ($q): Wadhakkir\Response { return $q->handle('/api/v1/quran-words/' . $path, new Request('GET', '/x')); };
    $w = function (int $n, string $word, string $text): array { return ['word_number' => $n, 'word' => $word, 'content' => $text]; };
    // 112:1 has four words; the third is missing in the answer and the fourth is empty.
    $answers = [[0, ''], [200, json_encode([$w(2, 'هُوَ', 'ضمير'), $w(1, 'قُلْ', 'أمر من القول.'), $w(4, 'أَحَدٌ', ' ')])], [200, json_encode($w(1, 'يس', 'حروف'))]];
    same(503, $get('maani/112/1')->status, 'silence is not an empty book');
    $r = decode($get('maani/112/1'));
    same([[1, 'قُلْ', 'أمر من القول.'], [2, 'هُوَ', 'ضمير']], array_map('array_values', $r['words']), 'each word under its own number, as it came');
    check(strpos($r['book'], 'الإصدار الأول') !== false, 'the edition is named');
    $get('maani/112/1');
    same(['يس'], array_column(decode($get('maani/36/1'))['words'], 'word'), 'a single object');
    same(['/word/meaning-word-oldv/112/1/1/4', '/word/meaning-word-oldv/112/1/1/4', '/word/meaning-word-oldv/36/1/1/1'], $asked, 'nothing is asked twice');
    same('أمر من القول.', decode($q->handle('/api/v1/quran-text/maani/112/1/1', new Request('GET', '/x')))['text'], 'one word from the same store');
    foreach (['maani/112/5', 'maani/115/1', 'saadi/112/1', 'pic/112/1'] as $bad) {
        same(404, $get($bad)->status, $bad);
    }
    $q->change('maani', ['is_on' => 0]);
    same(404, $get('maani/112/1')->status, 'switched off in the dashboard');
    same([4, 1, 21], [Wadhakkir\QuranText::wordCount(112, 1), Wadhakkir\QuranText::wordCount(36, 1), Wadhakkir\QuranText::wordCount(2, 142)], 'the words of an ayah');
});

test('quran texts: a refusal is a rest for everybody, and is never kept as «nothing here»', function () use ($app) {
    $asked = 0;
    $status = 500;
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $url) use (&$asked, &$status): array {
        $asked++;
        return [$status, '{"error":"Failed to fetch"}'];
    });
    $get = function (string $path) use ($q): Wadhakkir\Response { return $q->handle('/api/v1/' . $path, new Request('GET', '/x')); };
    foreach ([500, 429] as $status) {
        $app->pdo->exec('DELETE FROM quran_pace');
        $asked = 0;
        same([503, 503, 503], [$get('quran-words/maani/112/1')->status, $get('quran-words/eerab/112/1')->status, $get('quran-text/saadi/112/1')->status], "after $status");
        same(1, $asked, 'the source is left alone while it rests');
        check($q->restSeconds('surah') >= 65, 'more than a minute');
        check(!$q->bringRange('saadi', 112, 1, 4), 'the collector too');
    }
    same(0, (int) $app->pdo->query('SELECT COUNT(*) FROM quran_texts')->fetchColumn(), 'nothing is kept');
    $app->pdo->exec('DELETE FROM quran_pace');
    $status = 200;
    same(503, $get('quran-words/maani/112/1')->status, 'an error that comes with 200');
    $gap = new Wadhakkir\QuranTexts($app->pdo, function (string $u): array { return [404, '{}']; }, 0.3);
    $t = microtime(true);
    $gap->bringOne('saadi', '112:1');
    $gap->bringOne('saadi', '112:2');
    check(microtime(true) - $t >= 0.29, 'two requests keep their distance');
});

test('quran pack: a surah in one file, only from what is kept, and it says whether it is complete', function () use ($app) {
    $asked = [];
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $url) use (&$asked): array {
        $asked[] = substr($url, strpos($url, '/v1/') + 4);
        $one = function (int $n): array { return ['aya_number' => $n, 'content' => "نص $n"]; };
        return strpos($url, '/112/1/3') ? [200, json_encode([$one(1), $one(3)])] : [200, json_encode($one(4))];
    });
    $pack = function (string $path, string $etag = '') use ($q): Wadhakkir\Response {
        $r = new Request('GET', '/x');
        if ($etag !== '') {
            $r->headers['if-none-match'] = $etag;
        }
        return $q->handle('/api/v1/quran-pack/' . $path, $r);
    };
    $read = function (Wadhakkir\Response $r): array {
        $lines = array_map(function ($l) { return json_decode($l, true); }, array_filter(explode("\n", (string) gzdecode($r->body))));
        return $lines[0] + ['texts' => array_slice($lines, 1)];
    };
    $d = $read($pack('saadi/112'));
    same([false, [], []], [$d['complete'], $d['texts'], $d['none']], 'nothing is kept yet');
    same([], $asked, 'a pack never asks the source');
    same([1, 2, 3, 4], $q->missing('saadi', 112));
    same([[1, 20], [21, 40], [41, 52]], $q->missingRanges('saadi', 14), 'twenty at a time');
    check($q->bringRange('saadi', 112, 1, 3), 'a range');
    $d = $read($pack('saadi/112'));
    same([false, ['112:1', '112:3'], ['112:2']], [$d['complete'], array_column($d['texts'], 'p'), $d['none']]);
    same([[4, 4]], $q->missingRanges('saadi', 112));
    check($q->bringRange('saadi', 112, 4, 4), 'one ayah comes as a single object');
    same([], $q->missing('saadi', 112));
    $r = $pack('saadi/112');
    $d = $read($r);
    same([true, ['نص 1', 'نص 3', 'نص 4'], []], [$d['complete'], array_column($d['texts'], 't'), $d['none']]);
    same(['aya/tafsir-saadi/112/1/3', 'aya/tafsir-saadi/112/4'], $asked);
    same($r->body, $pack('saadi/112')->body, 'built once');
    same(3, $q->counts()['saadi']);
    same(false, isset($q->counts()['pack']), 'a pack is not a text');
    foreach (['saadi/115', 'saadi/all', 'fawaed/2', 'pic/2', 'none/2'] as $bad) {
        same(404, $pack($bad)->status, $bad);
    }
    same([77430, 6236, 604], [Wadhakkir\QuranTexts::placeCount('maani', null), Wadhakkir\QuranTexts::placeCount('saadi', null), Wadhakkir\QuranTexts::placeCount('fawaed', null)]);
    $q->change('saadi', ['is_on' => 0]);
    same(404, $pack('saadi/112')->status, 'switched off');
});

test('quran books: a whole file fills a book, a broken one changes nothing, and the source is never asked again', function () use ($app) {
    $asked = 0;
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $u) use (&$asked): array { $asked++; return [200, '{"content":"من المصدر"}']; });
    $get = function (string $path) use ($q): Wadhakkir\Response { return $q->handle('/api/v1/' . $path, new Request('GET', '/x')); };
    $file = tempnam(sys_get_temp_dir(), 'book') . '.jsonl.gz';
    $write = function (array $lines) use ($file): void { file_put_contents($file, gzencode(implode('', array_map(function ($l) { return json_encode($l, JSON_UNESCAPED_UNICODE) . "\n"; }, $lines)))); };
    $lines = [];
    for ($s = 1; $s <= 114; $s++) {
        $lines[] = ['p' => (string) $s, 't' => "فضل السورة $s ¬حاشية¥"];
    }
    unset($lines[1]['t']);
    same(200, $get('quran-text/fadael/3')->status);
    same(1, $asked, 'before it was filled the source is asked');
    $refused = function (array $lines) use ($q, $write, $file): bool {
        $write($lines);
        try {
            $q->fillFromFile('fadael', $file);
        } catch (RuntimeException $e) {
            return true;
        }
        return false;
    };
    check($refused(array_slice($lines, 0, 113)), 'a surah is missing');
    check($refused(array_merge($lines, [$lines[0]])), 'a surah comes twice');
    check($refused(array_merge(array_slice($lines, 0, 113), [['p' => '115', 't' => 'x']])), 'no such surah');
    same(['fadael' => 1], $q->counts(), 'and nothing was changed');
    same(false, $q->isFilled('fadael'));
    $write($lines);
    same('114 places, 113 with a text', $q->fillFromFile('fadael', $file));
    same([113, true], [$q->counts()['fadael'], $q->isFilled('fadael')]);
    same('فضل السورة 3 ¬حاشية¥', decode($get('quran-text/fadael/3'))['text'], 'exactly as the file has it');
    same('', decode($get('quran-text/fadael/3'))['version'], 'no version of its own');
    // A book that is asked place by place looks again after a month; a filled one never does.
    $app->pdo->exec("UPDATE quran_texts SET fetched_at = '2020-01-01 00:00:00'");
    same(404, $get('quran-text/fadael/2')->status, 'nothing here, for good');
    $pack = json_decode(strtok((string) gzdecode($get('quran-pack/fadael/all')->body), "\n"), true);
    same([true, []], [$pack['complete'], $pack['none']]);
    same(1, $asked, 'the source was not asked again');
    same('113 kept, 113 the same', $q->compareWithFile('fadael', $file));
    // The words: «مَالِيَ» is one word of our text, so 27:20 has eleven places.
    same([11, 7], [Wadhakkir\QuranText::wordCount(27, 20), Wadhakkir\QuranText::wordCount(36, 22)]);
    @unlink($file);
});

test('quran texts: a sura of QuranEnc is kept at once, with its version', function () use ($app) {
    $n = 0;
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $url) use (&$n): array {
        $n++;
        if (strpos($url, 'translations/list') !== false) {
            return [200, json_encode(['translations' => [['key' => 'english_rwwad', 'title' => 'الترجمة الإنجليزية', 'language_iso_code' => 'en', 'version' => '1.0.22']]])];
        }
        return [200, json_encode(['result' => [['aya' => '1', 'translation' => 'one', 'footnotes' => 'note'], ['aya' => '2', 'translation' => 'two', 'footnotes' => ''], ['aya' => '3', 'translation' => '', 'footnotes' => '']]])];
    });
    $get = function (string $path) use ($q): Wadhakkir\Response { return $q->handle('/api/v1/quran-text/' . $path, new Request('GET', '/x')); };
    $d = decode($get('tr-english_rwwad/112/1'));
    same(["one\n\nnote", '1.0.22', 'QuranEnc.com'], [$d['text'], $d['version'], $d['publisher']]);
    $before = $n;
    same('two', decode($get('tr-english_rwwad/112/2'))['text']);
    same(404, $get('tr-english_rwwad/112/3')->status);
    same($before, $n, 'the whole sura came with the first question');
});

test('quran texts: a picture passes through this server, and only from its own source', function () use ($app) {
    $url = 'https://panel.surahpedia.com/storage/media/a-medium.jpg';
    $jpeg = "\xFF\xD8\xFFpicture";
    $asked = [];
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $u) use (&$url, $jpeg, &$asked): array {
        $asked[] = $u;
        return strpos($u, 'word-pic') !== false ? [200, json_encode(['word' => 'x', 'media' => [['medium_url' => $url]]])] : [200, $jpeg];
    });
    $get = function (string $path) use ($q): Wadhakkir\Response { return $q->handle('/api/v1/' . $path, new Request('GET', '/x')); };
    same('/api/v1/quran-image/2/19/2', decode($get('quran-text/pic/2/19/2'))['text']);
    $r = $get('quran-image/2/19/2');
    same([200, 'image/jpeg', $jpeg], [$r->status, $r->headers['Content-Type'], $r->body]);
    $get('quran-image/2/19/2');
    same(2, count($asked), 'the address once and the picture once');
    $url = 'https://example.com/a.jpg';
    same(404, $get('quran-image/2/19/3')->status, 'another site is never asked');
    same(false, in_array($url, $asked, true));
});

test('quran voices: every recitation has its times, and one that is off is not offered', function () use ($app) {
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $u): array { return [0, '']; });
    $get = function (string $path) use ($q): Wadhakkir\Response { return $q->handle('/api/v1/quran-voices' . $path, new Request('GET', '/x')); };
    $list = decode($get(''));
    same([11, true], [count($list['voices']), $list['more']]);
    foreach ($list['voices'] as $v) {
        $times = json_decode((string) gzdecode($get('/' . $v['id'])->body), true);
        check(count($times) > 5500 && strpos($v['audio'], 'https://everyayah.com/data/') === 0, $v['id']);
    }
    $q->change('voice:Husary_64kbps', ['is_on' => 0]);
    $q->change('source:audio', ['address' => 'https://audio.example/data']);
    $list = decode($get(''));
    same(10, count($list['voices']));
    check(strpos($list['voices'][0]['audio'], 'https://audio.example/data/') === 0, 'the address of the dashboard');
    same([404, 404], [$get('/Husary_64kbps')->status, $get('/unknown')->status]);
});

test('quran dashboard: books and voices go off and on, saved texts are emptied, and an address must be https', function () use ($app) {
    $q = new Wadhakkir\QuranTexts($app->pdo, function (string $u): array { return [200, json_encode(['content' => 'نص'])]; });
    $page = new Wadhakkir\QuranDashboard($q, function (string $title, string $body, int $status = 200): Wadhakkir\Response { return Wadhakkir\Response::html($status, $body); }, function (): string { return '<csrf>'; });
    $q->handle('/api/v1/quran-text/saadi/1/1', new Request('GET', '/x'));
    $post = function (array $values) use ($page): Wadhakkir\Response { $r = new Request('POST', '/admin/quran'); $r->post = $values; return $page->route($r, '/admin/quran'); };
    $html = $page->route(new Request('GET', '/admin/quran'), '/admin/quran')->body;
    check(strpos($html, 'تفسير السعدي') !== false && strpos($html, 'محمود خليل الحصري') !== false && strpos($html, '<csrf>') !== false, 'the page');
    same(303, $post(['do' => 'off', 'name' => 'saadi'])->status);
    same(false, $q->isOn('saadi'));
    $post(['do' => 'on', 'name' => 'saadi']);
    same(true, $q->isOn('saadi'));
    same(['saadi' => 1], $q->counts());
    $post(['do' => 'clear', 'name' => 'saadi']);
    same([], $q->counts());
    same(404, $post(['do' => 'off', 'name' => 'anything'])->status);
    $post(['do' => 'address', 'name' => 'source:surah', 'address' => 'http://bad.example']);
    same(Wadhakkir\QuranTexts::SURAH, $q->address('surah'));
    $post(['do' => 'address', 'name' => 'source:surah', 'address' => 'https://new.example/api/v1']);
    same('https://new.example/api/v1', $q->address('surah'));
});

// ---------------------------------------------------------------- the versions of the app
/** @return array{0:string,1:string} a file that stands for an APK, and its hash */
function fakeApk(string $text): array
{
    $f = tempnam(sys_get_temp_dir(), 'apk');
    file_put_contents($f, $text);
    return [$f, hash('sha256', $text)];
}

function cleanAppFiles(App $app): void
{
    foreach ($app->releases->all() as $r) {
        @unlink($app->releases->path($r));
    }
}

test('app: a phone is offered a version only on its channel, and nothing once it is stopped', function () use ($app) {
    $rel = $app->releases;
    same(204, api($app, 'GET', '/api/v1/app/latest', ['channel' => 'all'])->status, 'nothing yet');
    [$f, $sha] = fakeApk(random_bytes(5000));
    try {
        $rel->add($f, 6, '1.1.0', 26, "سطر أول\n\nسطر ثانٍ", 'TEST');
        same(204, api($app, 'GET', '/api/v1/app/latest', ['channel' => 'all'])->status, 'not for everyone');
        $r = api($app, 'GET', '/api/v1/app/latest', ['channel' => 'test']);
        $d = decode($r);
        same([6, '1.1.0', 26, 5000, $sha, ['سطر أول', 'سطر ثانٍ']], [$d['versionCode'], $d['versionName'], $d['minSdk'], $d['size'], $d['sha256'], $d['notesAr']]);
        same('no-store', $r->headers['Cache-Control'], 'a stop must reach every phone');
        $rel->setState(6, 'ALL');
        same(6, decode(api($app, 'GET', '/api/v1/app/latest'))['versionCode']);
        $path = (string) parse_url($d['url'], PHP_URL_PATH);
        same(200, api($app, 'GET', $path)->status);
        $rel->setState(6, 'STOPPED');
        same(204, api($app, 'GET', '/api/v1/app/latest', ['channel' => 'test'])->status);
        same(404, api($app, 'GET', $path)->status, 'the file goes with it');
    } finally {
        cleanAppFiles($app);
        unlink($f);
    }
});

test('app: a broken download is continued, and a wrong name finds nothing', function () use ($app) {
    $bytes = random_bytes(4000);
    [$f] = fakeApk($bytes);
    try {
        $app->releases->add($f, 7, '1.2.0', 26, '', 'TEST');
        $path = (string) parse_url(decode(api($app, 'GET', '/api/v1/app/latest', ['channel' => 'test']))['url'], PHP_URL_PATH);
        $r = api($app, 'GET', $path, [], ['Range' => 'bytes=1000-']);
        same([206, 'bytes 1000-3999/4000', '3000'], [$r->status, $r->headers['Content-Range'], $r->headers['Content-Length']]);
        same(substr($bytes, 1000), stream_get_contents($r->stream));
        same($bytes, stream_get_contents(api($app, 'GET', $path)->stream));
        same(416, api($app, 'GET', $path, [], ['Range' => 'bytes=4000-'])->status);
        foreach (['/api/v1/app/file/7-00000000', '/api/v1/app/file/8-00000000', '/api/v1/app/file/../../.env', '/api/v1/app/file/7'] as $bad) {
            same(404, api($app, 'GET', $bad)->status, $bad);
        }
    } finally {
        cleanAppFiles($app);
        unlink($f);
    }
});

test('app: a number that is not higher, a fourth line of news, or a direct way to everyone is refused', function () use ($app) {
    [$f] = fakeApk('one');
    [$g] = fakeApk('two');
    try {
        $app->releases->add($f, 7, '1.2.0', 26, '', 'TEST');
        foreach ([7, 6] as $code) {
            throws(ValidationError::class, function () use ($app, $g, $code) { $app->releases->add($g, $code, '1.2.1', 26, '', 'TEST'); }, "code $code");
        }
        throws(ValidationError::class, function () use ($app, $g) { $app->releases->add($g, 8, '1.2.1', 26, '', 'ALL'); }, 'only the dashboard');
        throws(ValidationError::class, function () use ($app, $g) { $app->releases->add($g, 8, '1.2.1', 26, "1\n2\n3\n4", 'TEST'); }, 'four lines');
        same('one', file_get_contents($app->releases->path($app->releases->row(7))), 'the file is not overwritten');
    } finally {
        cleanAppFiles($app);
        unlink($f);
        unlink($g);
    }
});

test('app: the dashboard asks before each of the three buttons, and an editor cannot press them', function () use ($app) {
    [$f] = fakeApk('three');
    try {
        $app->releases->add($f, 9, '1.3.0', 26, 'قديم', 'NEW');
        signIn($app);
        check(strpos(dash($app, 'GET', '/admin/home')->body, 'href="/admin/app"') !== false, 'the card on the first page');
        $page = dash($app, 'GET', '/admin/app')->body;
        check(strpos($page, 'جرّبها على هاتفي أولًا') !== false && strpos($page, 'أرسلها للجميع') === false, 'his phone comes first');
        foreach (['test' => 'TEST', 'all' => 'ALL', 'stop' => 'STOPPED'] as $action => $state) {
            $before = $app->releases->row(9)['state'];
            check(strpos(dash($app, 'GET', "/admin/app/9/$action")->body, '؟</h2>') !== false, "$action asks");
            same($before, $app->releases->row(9)['state'], 'asking changes nothing');
            same(303, dash($app, 'POST', "/admin/app/9/$action")->status);
            same($state, $app->releases->row(9)['state']);
        }
        dash($app, 'POST', '/admin/app/9/notes', ['notes' => "أ\nب"]);
        same("أ\nب", $app->releases->row(9)['notes_ar']);
        signIn($app, 'editor', 'editor@example.org');
        same(403, dash($app, 'POST', '/admin/app/9/all')->status);
        same('STOPPED', $app->releases->row(9)['state']);
    } finally {
        cleanAppFiles($app);
        unlink($f);
    }
});

test('hadith: the 80 replace the two retired collections, which are archived and not deleted, and a second run changes nothing', function () use ($app) {
    $c = $app->content;
    $old = $c->saveHadith(null, ['collection' => 'الأربعون القدسية', 'text' => 'نص قديم للحديث'], null);
    $c->publishHadith($old, null);
    $rows = json_decode((string) file_get_contents(__DIR__ . '/../data/hadith_80.json'), true);
    same(['archived' => 1, 'added' => 80], $c->replaceHadithLibrary($rows, false), 'dry run');
    same('PUBLISHED', $c->hadithRow($old)['status'], 'a dry run changes nothing');
    same(['archived' => 1, 'added' => 80], $c->replaceHadithLibrary($rows, true));
    same('ARCHIVED', $c->hadithRow($old)['status']);
    $texts = $app->pdo->query("SELECT text FROM hadith WHERE status = 'PUBLISHED' ORDER BY sort_order")->fetchAll(PDO::FETCH_COLUMN);
    same(array_column($rows, 'textAr'), $texts, 'letter by letter');
    same(['archived' => 0, 'added' => 0], $c->replaceHadithLibrary($rows, true));
});

test('topic code is generated automatically and never has to be typed', function () use ($app) {
    $t = $app->content->saveTopic(['title' => 'موضوع جديد', 'section' => 'POSTS'], null, true);
    check((bool) preg_match('/^topic_[0-9a-f]{32}$/', $t['topic_id']), 'generated uuid-style code');
});

test('hadith: publish raises revision with a checksum, archive writes a tombstone, grade is never inferred', function () use ($app) {
    $c = $app->content;
    $id = $c->saveHadith(null, ['collection' => 'الأربعون النووية', 'number_text' => '1', 'text' => 'إنما الأعمال بالنيات'], null);
    $rev0 = $c->manifest()['revision'];
    $c->publishHadith($id, null);
    $ch = $c->changesSince($rev0, 10)['changes'][0];
    same('hadith', $ch['entityType']);
    same(1, $ch['entityRevision']);
    same(null, $ch['payload']['grade'], 'empty grade stays empty');
    same(Checksum::post($id, 1, 'الأربعون النووية', 'إنما الأعمال بالنيات'), $ch['checksum']);
    $c->saveHadith($id, ['collection' => 'الأربعون النووية', 'text' => 'نص معدّل للحديث', 'grade' => 'صحيح'], null);
    $c->publishHadith($id, null);
    same(2, (int) $c->hadithRow($id)['revision']);
    $c->archiveHadith($id, null);
    $last = end($c->changesSince(0, 100)['changes']);
    same('tombstone', $last['operation']);
    throws(ValidationError::class, function () use ($c) { $c->saveHadith(null, ['collection' => 'x', 'text' => 'قصير'], null); }, 'short');
});

test('legacy import loads every post without a bundled video and every hadith once, with legacy ids for app adoption', function () use ($app) {
    $out = shell_exec('WADHAKKIR_ENV=' . escapeshellarg($GLOBALS['envPath']) . ' php ' . escapeshellarg(__DIR__ . '/../bin/import-legacy.php') . ' --assets=' . escapeshellarg(__DIR__ . '/../../app/src/main/assets') . ' 2>&1');
    check(strpos((string) $out, '"posts":21') !== false && strpos((string) $out, '"hadith":82') !== false, 'first run imports everything: ' . $out);
    $again = shell_exec('WADHAKKIR_ENV=' . escapeshellarg($GLOBALS['envPath']) . ' php ' . escapeshellarg(__DIR__ . '/../bin/import-legacy.php') . ' --assets=' . escapeshellarg(__DIR__ . '/../../app/src/main/assets') . ' 2>&1');
    check(strpos((string) $again, '"posts":0') !== false && strpos((string) $again, '"hadith":0') !== false, 'second run imports nothing: ' . $again);
    same(21, (int) $app->pdo->query("SELECT COUNT(*) FROM posts WHERE status = 'PUBLISHED'")->fetchColumn());
    same(21, (int) $app->pdo->query('SELECT COUNT(DISTINCT legacy_local_id) FROM posts')->fetchColumn());
    $p = $app->content->changesSince(0, 500);
    $legacy = array_filter($p['changes'], function ($ch) { return $ch['entityType'] === 'post' && ($ch['payload']['legacyLocalId'] ?? null) === 1001; });
    same(1, count($legacy), 'post 1001 carries its legacy id');
});

// ---------------------------------------------------------------- portability
test('export/import round-trips into an empty store and refuses a non-empty one', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = newPublished($c);
    $c->saveDraft($id, postInput(['body' => 'v2']), null);
    $c->publishPost($id, null, 's', true);
    $c->archivePost(newPublished($c, ['title' => 'سيؤرشف']), null);
    $port = new Portability($app->pdo);
    $data = $port->export();
    check(strpos(json_encode($data), 'password_hash') === false, 'no account data in exports');
    $rev = $c->manifest()['revision'];
    throws(RuntimeException::class, function () use ($port, $data) { $port->import($data); }, 'import into non-empty');
    reset_db($app->pdo);
    $port->import($data);
    same($rev, $c->manifest()['revision'], 'manifest state restored');
    same(count($data['content_changes']), count($c->changesSince(0, 500)['changes']), 'change log restored');
    same(2, (int) $app->pdo->query('SELECT COUNT(*) FROM posts')->fetchColumn());
    same(1, (int) $app->pdo->query('SELECT COUNT(*) FROM repost_events')->fetchColumn());
});

// ---------------------------------------------------------------- offline Mushaf package
test('mushaf package serves the manifest and page images read-only and rejects anything else', function () {
    $root = sys_get_temp_dir() . '/wa-mushaf-' . bin2hex(random_bytes(4));
    mkdir($root . '/test-ed/pages', 0700, true);
    file_put_contents($root . '/test-ed/manifest.json', '{"edition":"test-ed","pageCount":604}');
    file_put_contents($root . '/test-ed/pages/050.webp', 'RIFFxxxxWEBP');
    $m = new Wadhakkir\MushafPackage($root);
    $get = function (string $path, array $h = []) use ($m) {
        return $m->handle($path, new Request('GET', $path, [], $h, [], [], '', '10.0.0.1', true));
    };
    $man = $get('/api/v1/mushaf/test-ed/manifest');
    same(200, $man->status, 'manifest');
    check(is_resource($man->stream), 'manifest streamed');
    same('public, max-age=300', $man->headers['Cache-Control'], 'manifest revalidates');
    $page = $get('/api/v1/mushaf/test-ed/pages/050.webp');
    same(200, $page->status, 'page');
    same('image/webp', $page->headers['Content-Type'], 'mime');
    check(strpos($page->headers['Cache-Control'], 'immutable') !== false, 'pages are immutable');
    same(304, $get('/api/v1/mushaf/test-ed/pages/050.webp', ['if-none-match' => $page->headers['ETag']])->status, 'conditional GET');
    same(404, $get('/api/v1/mushaf/test-ed/pages/051.webp')->status, 'missing page');
    same(404, $get('/api/v1/mushaf/test-ed/pages/605.webp')->status, 'out of range');
    check($get('/api/v1/mushaf/../etc/manifest') === null, 'no traversal');
    check($get('/api/v1/mushaf/test-ed/pages/50.webp') === null, 'strict page format');
    check($get('/api/v1/mushaf/Test_Ed/manifest') === null, 'strict edition slug');
    if (is_resource($man->stream)) { fclose($man->stream); }
    if (is_resource($page->stream)) { fclose($page->stream); }
    unlink($root . '/test-ed/pages/050.webp');
    unlink($root . '/test-ed/manifest.json');
    rmdir($root . '/test-ed/pages');
    rmdir($root . '/test-ed');
    rmdir($root);
});

// ---------------------------------------------------------------- simple editor, uploaded video only
test('the three-field editor input keeps the topic, section and stored metadata decided by the backend', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $in = $c->simplePostInput('death_hereafter', ['title' => 'عنوان', 'body' => 'نص'], null, null, false);
    same('POSTS', $in['section'], 'section from topic');
    same('ARTICLE', $in['type'], 'no video -> article');
    same(1, $in['notification_eligible'], 'eligible by default');
    $id = $c->createPost($in, null);
    $app->pdo->prepare("UPDATE posts SET source = 'مصدر محفوظ', sort_order = 7 WHERE post_id = ?")->execute([$id]);
    $row = $c->postRow($id);
    $edit = $c->simplePostInput('', ['title' => 'عنوان جديد', 'body' => 'نص جديد'], $row, null, false);
    same('مصدر محفوظ', $edit['source'], 'stored source kept');
    same(7, $edit['sort_order'], 'stored order kept');
    same('death_hereafter', $edit['topic_id'], 'topic from the existing post');
    throws(ValidationError::class, function () use ($c) {
        $c->simplePostInput('nope_topic', ['title' => 'x', 'body' => 'y'], null, null, false);
    }, 'unknown topic');
});

test('external video links are refused and never published', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    throws(ValidationError::class, function () use ($c) {
        $c->createPost(postInput(['video_url' => 'https://www.youtube.com/watch?v=abc']), null);
    }, 'youtube link');
    $id = newPublished($c);
    $app->pdo->prepare("UPDATE posts SET video_url = 'https://example.org/legacy.mp4' WHERE post_id = ?")->execute([$id]);
    $payload = $c->postPayload($c->postRow($id));
    check($payload['videoUrl'] === null, 'a legacy external link is not exposed publicly');
});

test('uploaded videos are probed, made Android-playable without upscaling, and get a poster', function () use ($app) {
    seedTopic($app->content);
    $vp = new Wadhakkir\VideoProcessor();
    if (!$vp->available()) {
        fwrite(STDOUT, "  skip (ffmpeg not available)\n");
        return;
    }
    $dir = sys_get_temp_dir() . '/wa-vid-' . bin2hex(random_bytes(4));
    mkdir($dir);
    $webm = $dir . '/clip.webm';
    $mp4 = $dir . '/clip.mp4';
    exec('ffmpeg -v error -f lavfi -i testsrc=size=320x240:rate=15 -f lavfi -i sine=frequency=440 -t 2 -c:v libvpx -b:v 200k -c:a libopus ' . escapeshellarg($webm), $o1, $c1);
    exec('ffmpeg -v error -f lavfi -i testsrc=size=640x360:rate=15 -t 2 -c:v libx264 -pix_fmt yuv420p -movflags +faststart ' . escapeshellarg($mp4), $o2, $c2);
    check($c1 === 0 && $c2 === 0, 'fixtures generated');
    $up = function (string $path, string $name) use ($app) {
        return $app->media->upload(['tmp_name' => $path, 'error' => UPLOAD_ERR_OK, 'name' => $name, 'size' => filesize($path)], null);
    };
    $id = $up($webm, 'clip.webm');
    $row = $app->media->row($id);
    same('VIDEO', $row['kind'], 'playback asset');
    same('video/mp4', $row['mime'], 'WebM transcoded to MP4');
    same(320, (int) $row['width'], 'width kept (no upscaling)');
    same(240, (int) $row['height'], 'height kept (no upscaling)');
    check((int) $row['duration_sec'] >= 1, 'duration recorded');
    check($row['thumbnail_media_id'] !== null && $app->media->row((string) $row['thumbnail_media_id'])['kind'] === 'IMAGE', 'poster generated');
    $src = $app->pdo->query("SELECT COUNT(*) FROM media_assets WHERE kind = 'SOURCE'")->fetchColumn();
    same(1, (int) $src, 'original upload preserved');
    same(64, strlen((string) $row['sha256']), 'checksum stored');

    $id2 = $up($mp4, 'clip.mp4');
    $row2 = $app->media->row($id2);
    same(hash_file('sha256', $mp4), $row2['sha256'], 'an H.264 MP4 is kept as uploaded');
    same(1, (int) $app->pdo->query("SELECT COUNT(*) FROM media_assets WHERE kind = 'SOURCE'")->fetchColumn(), 'no extra original for MP4');

    $bad = $dir . '/bad.mp4';
    file_put_contents($bad, "\x00\x00\x00\x18ftypmp42" . str_repeat("\x00", 64));
    $thrown = false;
    try { $up($bad, 'bad.mp4'); } catch (ValidationError $e) { $thrown = true; } catch (Throwable $e) { $thrown = true; }
    check($thrown, 'an undecodable video is refused');

    $in = $app->content->simplePostInput('death_hereafter', ['title' => 'مع فيديو', 'body' => ''], null, $id, false);
    same('VIDEO', $in['type'], 'video post');
    same($row['thumbnail_media_id'], $in['thumbnail_media_id'], 'poster linked as thumbnail');
    foreach (glob($dir . '/*') as $f) { unlink($f); }
    rmdir($dir);
});


// ---------------------------------------------------------------- deletion, archive/restore, media lifecycle

function uploadPng(App $app): string
{
    $png = pngFile();
    $id = $app->media->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $png, 'name' => 'p.png'], null);
    @unlink($png);
    return $id;
}

function fileExists(App $app, string $mediaId, ?string $key = null): bool
{
    $key = $key ?? (string) $app->media->row($mediaId)['storage_key'];
    return (new LocalMediaStorage($app->env->get('MEDIA_DIR')))->size($key) !== null;
}

test('permanent delete: tombstone, earlier payloads redacted, row and texts gone, minimal deletion record', function () use ($app) {
    $c = $app->content;
    $l = $app->lifecycle;
    seedTopic($c);
    $thumb = uploadPng($app);
    $key = (string) $app->media->row($thumb)['storage_key'];
    $id = newPublished($c, ['title' => 'عنوان سيُحذف', 'body' => 'نص سري سيُحذف', 'thumbnail_media_id' => $thumb]);
    $c->repost($id, null);
    $before = $c->manifest()['revision'];
    $r = $l->deletePost($id, null);
    same(1, $r['mediaRemoved'], 'unused thumbnail removed');
    check(!fileExists($app, $thumb, $key), 'file deleted from storage');
    same(null, $c->postRow($id), 'row gone');
    same(0, (int) $app->pdo->query("SELECT COUNT(*) FROM content_revisions WHERE post_id = '$id'")->fetchColumn(), 'revision texts gone');
    $after = $c->changesSince($before, 50)['changes'];
    $tomb = array_values(array_filter($after, function ($ch) use ($id) { return $ch['entityType'] === 'post' && $ch['entityId'] === $id; }));
    same(1, count($tomb));
    same('tombstone', $tomb[0]['operation']);
    same(['reason' => 'deleted'], $tomb[0]['payload']);
    // A client syncing from zero never sees the deleted text or media url.
    $all = json_encode($c->changesSince(0, 500), JSON_UNESCAPED_UNICODE);
    check(strpos($all, 'نص سري') === false && strpos($all, 'عنوان سيُحذف') === false, 'no deleted text in the change log');
    check(strpos($all, $thumb . '"') === false || strpos($all, '/api/v1/media/' . $thumb) === false, 'no deleted media url');
    $revs = array_map(function ($ch) { return $ch['revision']; }, $c->changesSince(0, 500)['changes']);
    same(range(1, count($revs)), $revs, 'revisions stay contiguous and ordered');
    $rec = $app->pdo->query("SELECT * FROM deletion_records WHERE entity_type = 'post'")->fetch();
    same($id, $rec['entity_id']);
    same('عنوان سيُحذف', $rec['title']);
    same(1, (int) $rec['last_revision']);
    check(strpos(json_encode($rec, JSON_UNESCAPED_UNICODE), 'نص سري') === false, 'record keeps no body');
    same(1, (int) $app->pdo->query("SELECT COUNT(*) FROM audit_logs WHERE action = 'post.delete'")->fetchColumn(), 'audited');
    same(404, api($app, 'GET', "/api/v1/posts/$id")->status);
    same(1, (int) $app->pdo->query("SELECT COUNT(*) FROM repost_events WHERE post_id = '$id'")->fetchColumn(), 'repost ids kept for history');
});

test('media used by another post is never deleted; it goes with the last post that uses it', function () use ($app) {
    $c = $app->content;
    $l = $app->lifecycle;
    seedTopic($c);
    $thumb = uploadPng($app);
    $a = newPublished($c, ['thumbnail_media_id' => $thumb]);
    $b = newPublished($c, ['title' => 'منشور آخر', 'thumbnail_media_id' => $thumb]);
    same(0, $l->deletePost($a, null)['mediaRemoved'], 'still used by b');
    check(fileExists($app, $thumb), 'file kept');
    throws(ValidationError::class, function () use ($l, $thumb) { $l->deleteMedia($thumb, null); }, 'direct delete of used media');
    same(1, count($l->mediaUsage($thumb)));
    same(1, $l->deletePost($b, null)['mediaRemoved']);
    same(null, $c->mediaRow($thumb));
});

test('a pending draft that references media protects it; replacing media removes the superseded file on publish', function () use ($app) {
    $c = $app->content;
    $l = $app->lifecycle;
    seedTopic($c);
    $old = uploadPng($app);
    $new = uploadPng($app);
    $id = newPublished($c, ['thumbnail_media_id' => $old]);
    $c->saveDraft($id, postInput(['thumbnail_media_id' => $new]), null);
    same(1, count($l->mediaUsage($new)), 'draft reference counts');
    throws(ValidationError::class, function () use ($l, $new) { $l->deleteMedia($new, null); }, 'draft media protected');
    $key = (string) $app->media->row($old)['storage_key'];
    $l->publishPost($id, null, 'replace');
    same(2, (int) $c->postRow($id)['post_revision'], 'replacement raises the revision');
    same($new, $c->postRow($id)['thumbnail_media_id']);
    same(null, $c->mediaRow($old), 'old row removed');
    check(!fileExists($app, $old, $key), 'old file removed');
    $tomb = array_values(array_filter($c->changesSince(0, 500)['changes'], function ($ch) use ($old) { return $ch['entityType'] === 'media' && $ch['entityId'] === $old; }));
    same('tombstone', end($tomb)['operation'], 'clients told to drop the old file');
    // An unused upload can be deleted directly.
    $orphan = uploadPng($app);
    same(1, $l->deleteMedia($orphan, null));
});

test('archive is reversible: restore republishes with a higher revision; unpublish hides until republished', function () use ($app) {
    $c = $app->content;
    $l = $app->lifecycle;
    seedTopic($c);
    $id = newPublished($c);
    $c->archivePost($id, null);
    throws(ValidationError::class, function () use ($l, $id) { $l->unpublishPost($id, null); }, 'unpublish needs a published post');
    $l->restorePost($id, null);
    same('PUBLISHED', $c->postRow($id)['status']);
    same(2, (int) $c->postRow($id)['post_revision'], 'restore is a new revision, never the hidden one');
    $before = $c->manifest()['revision'];
    $l->unpublishPost($id, null);
    $ch = $c->changesSince($before, 10)['changes'];
    same('tombstone', $ch[0]['operation']);
    same(['reason' => 'unpublished'], $ch[0]['payload']);
    same('DRAFT', $c->postRow($id)['status']);
    $l->publishPost($id, null);
    same(3, (int) $c->postRow($id)['post_revision']);
    // A never-published archived draft restores as a draft.
    $d = $c->createPost(postInput(), null);
    $c->archivePost($d, null);
    same(0, $l->restorePost($d, null));
    same('DRAFT', $c->postRow($d)['status']);
});

test('topic delete shows its impact, needs an explicit choice and never silently deletes posts', function () use ($app) {
    $c = $app->content;
    $l = $app->lifecycle;
    seedTopic($c);
    seedTopic($c, 'repentance');
    $p1 = newPublished($c);
    $p2 = $c->createPost(postInput(['thumbnail_media_id' => uploadPng($app)]), null);
    $i = $l->topicImpact('death_hereafter');
    same(['posts' => 2, 'published' => 1, 'drafts' => 1, 'archived' => 0, 'media' => 1], $i);
    throws(ValidationError::class, function () use ($l) { $l->deleteTopic('death_hereafter', '', null); }, 'choice required');
    $l->deleteTopic('death_hereafter', ContentLifecycle::TOPIC_POSTS_ARCHIVE, null);
    same(null, $c->topicRow('death_hereafter'));
    same('ARCHIVED', $c->postRow($p1)['status'], 'posts kept and archived');
    same('ARCHIVED', $c->postRow($p2)['status']);
    $last = $c->changesSince(0, 500)['changes'];
    $t = array_values(array_filter($last, function ($ch) { return $ch['entityType'] === 'topic' && $ch['entityId'] === 'death_hereafter'; }));
    same(['reason' => 'deleted'], end($t)['payload']);
    throws(ValidationError::class, function () use ($l, $p1) { $l->restorePost($p1, null); }, 'restore needs a target topic');
    $l->restorePost($p1, null, 'repentance');
    same('repentance', $c->postRow($p1)['topic_id']);
    same('PUBLISHED', $c->postRow($p1)['status']);
    // Delete mode removes the posts permanently.
    $p3 = newPublished($c, ['topic_id' => 'repentance']);
    $r = $l->deleteTopic('repentance', ContentLifecycle::TOPIC_POSTS_DELETE, null);
    same(2, $r['posts']);
    same(null, $c->postRow($p3));
    same(null, $c->postRow($p1));
    same(3, (int) $app->pdo->query("SELECT COUNT(*) FROM deletion_records WHERE entity_type IN ('post','topic') AND entity_id <> 'death_hereafter'")->fetchColumn());
});

test('admin API: permanent delete needs explicit confirmation; deletion view is admin-only; history separates server facts', function () use ($app) {
    makeEditor($app);
    $c = $app->content;
    seedTopic($c);
    $pid = newPublished($c);
    $c->repost($pid, null);
    $csrf = decode(api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery']))['csrfToken'];
    $h = decode(api($app, 'GET', "/api/v1/admin/posts/$pid/history"));
    same(1, count($h['reposts']));
    check(!isset($h['row']['draft_payload']), 'no internal draft blob');
    same(422, api($app, 'DELETE', "/api/v1/admin/posts/$pid", [], ['X-CSRF-Token' => $csrf], [])->status, 'unconfirmed');
    same(403, api($app, 'DELETE', "/api/v1/admin/posts/$pid", [], [], ['confirm' => $pid])->status, 'csrf');
    same(200, api($app, 'DELETE', "/api/v1/admin/posts/$pid", [], ['X-CSRF-Token' => $csrf], ['confirm' => $pid])->status);
    same(null, $c->postRow($pid));
    same(403, api($app, 'GET', '/api/v1/admin/deletions')->status, 'editor cannot list deletions');
    api($app, 'POST', '/api/v1/admin/logout', [], ['X-CSRF-Token' => $csrf]);
    makeEditor($app, 'admin@example.org', 'correct horse battery', 'admin');
    api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'admin@example.org', 'password' => 'correct horse battery']);
    same(1, count(decode(api($app, 'GET', '/api/v1/admin/deletions'))['deletions']));
});

test('admin worship pages render and reject missing CSRF', function () use ($app) {
    makeEditor($app, 'admin@example.org', 'correct horse battery', 'admin');
    $csrf = decode(api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'admin@example.org', 'password' => 'correct horse battery']))['csrfToken'];
    $dash = function (string $method, string $path, array $post = []) use ($app) {
        return $app->dashboard()->handle(new Request($method, $path, [], [], $post, [], '', '10.0.0.1', true));
    };
    foreach (['names', 'intentions', 'slots', 'bulk', 'tasks'] as $tab) {
        same(200, $dash('GET', '/admin/' . $tab)->status, $tab);
    }
    same(403, $dash('POST', '/admin/bulk')->status);
    // The names and intentions are lines now (LineDashboard): the older form behind these addresses is gone and writes nothing.
    same(403, $dash('POST', '/admin/intentions', ['label' => 'مثال'])->status, 'still no writing without the token');
    same(404, $dash('POST', '/admin/intentions', ['_csrf' => $csrf, 'label' => 'مثال', 'context' => 'work', 'detail' => 'نص تجريبي'])->status);
    same([], $app->content->worship()->snapshot()['intentions']);
});

test('dashboard: delete confirmation names the post, refuses without acknowledgement, then deletes', function () use ($app) {
    makeEditor($app);
    $c = $app->content;
    seedTopic($c);
    $pid = newPublished($c, ['title' => 'منشور للحذف']);
    $csrf = decode(api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery']))['csrfToken'];
    $dash = function (string $method, string $path, array $post = []) use ($app) {
        return $app->dashboard()->handle(new Request($method, $path, [], [], $post, [], '', '10.0.0.1', true));
    };
    $edit = $dash('GET', "/admin/posts/$pid");
    check(strpos($edit->body, "/admin/posts/$pid/delete") !== false && strpos($edit->body, 'أرشفة') !== false, 'delete and archive visible on the editor');
    $confirm = $dash('GET', "/admin/posts/$pid/delete");
    same(200, $confirm->status);
    check(strpos($confirm->body, 'منشور للحذف') !== false, 'confirmation identifies the post');
    same(422, $dash('POST', "/admin/posts/$pid/delete", ['_csrf' => $csrf])->status, 'needs acknowledgement');
    check($c->postRow($pid) !== null, 'nothing deleted yet');
    same(303, $dash('POST', "/admin/posts/$pid/delete", ['_csrf' => $csrf, 'understand' => '1'])->status, 'redirect after delete');
    same(null, $c->postRow($pid));
    same(403, $dash('GET', '/admin/deleted')->status, 'deleted view is admin-only');
    same(403, $dash('GET', '/admin/bulk')->status);
    same(403, $dash('POST', '/admin/lines/12/off', ['_csrf' => $csrf])->status, 'only the admin switches a line');
    same(200, $dash('GET', '/admin/archived')->status);
});

test('pasted markup is stored as plain text; wording and Arabic marks are unchanged', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $id = $c->createPost(postInput(['title' => 'عنوانٌ&nbsp;<b>مهم</b>', 'body' => "<p>إِنَّمَا الأَعْمَالُ</p><p>بِالنِّيَّاتِ</p>سطر<br/>آخر\r\n3 < 5"]), null);
    $row = $c->postRow($id);
    same('عنوانٌ مهم', $row['title']);
    same("إِنَّمَا الأَعْمَالُ\n\nبِالنِّيَّاتِ\n\nسطر\nآخر\n3 < 5", $row['body']);
    same($row['body'], Wadhakkir\TextNormalizer::normalize($row['body']), 'idempotent');
    $h = $c->saveHadith(null, ['collection' => 'الأربعون النووية', 'text' => 'نص الحديث<br>الثاني'], null);
    same("نص الحديث\nالثاني", $c->hadithRow($h)['text']);
});

test('tombstones of posts adopted from bundled app content carry the legacy id', function () use ($app) {
    $c = $app->content;
    $l = $app->lifecycle;
    seedTopic($c);
    $a = $c->createPost(postInput(), null, null, 501);
    $c->publishPost($a, null);
    $before = $c->manifest()['revision'];
    $c->archivePost($a, null);
    same(['legacyLocalId' => 501], $c->changesSince($before, 5)['changes'][0]['payload']);
    $l->restorePost($a, null);
    $before = $c->manifest()['revision'];
    $l->deletePost($a, null);
    $last = array_values(array_filter($c->changesSince($before, 20)['changes'], function ($ch) { return $ch['entityType'] === 'post'; }));
    same(['reason' => 'deleted', 'legacyLocalId' => 501], end($last)['payload']);
    // Ordinary posts keep the minimal payloads.
    $b = newPublished($c);
    $before = $c->manifest()['revision'];
    $c->archivePost($b, null);
    same(null, $c->changesSince($before, 5)['changes'][0]['payload']);
});

// ---------------------------------------------------------------- chunked video upload

function uploadSvc(App $app, int $max = 50 * 1024 * 1024): UploadService
{
    $dir = sys_get_temp_dir() . '/wdk_up_' . bin2hex(random_bytes(3));
    $svc = null;
    $svc = new UploadService($app->pdo, $app->media, $dir, $max, function (string $id) use (&$svc) { $svc->process($id); });
    return $svc;
}

test('chunked upload: format and size limits, resumable offsets, per-editor isolation', function () use ($app) {
    $u = uploadSvc($app, 1024);
    throws(ValidationError::class, function () use ($u) { $u->start(1, 'clip.avi', 10); }, 'unsupported extension');
    throws(ValidationError::class, function () use ($u) { $u->start(1, 'clip.mp4', 2048); }, 'over the limit');
    throws(ValidationError::class, function () use ($u) { $u->start(1, 'clip.mp4', 0); }, 'empty');
    $s = $u->start(1, 'clip.mp4', 10);
    same(UploadService::CHUNK_BYTES, $s['chunkBytes']);
    same(1024, $s['maxBytes']);
    $id = $s['uploadId'];
    same(['received' => 4, 'total' => 10, 'accepted' => true], $u->appendChunk($id, 1, 0, 'abcd'));
    // A repeated or out-of-order chunk is not written; the client resumes from the server's count.
    same(['received' => 4, 'total' => 10, 'accepted' => false], $u->appendChunk($id, 1, 0, 'abcd'));
    throws(ValidationError::class, function () use ($u, $id) { $u->appendChunk($id, 1, 4, str_repeat('x', 7)); }, 'beyond the declared size');
    throws(ValidationError::class, function () use ($u, $id) { $u->appendChunk($id, 2, 4, 'efgh'); }, 'another editor');
    throws(ValidationError::class, function () use ($u, $id) { $u->complete($id, 1); }, 'incomplete upload');
    $u->appendChunk($id, 1, 4, 'efghij');
    throws(ValidationError::class, function () use ($u, $id) { $u->complete($id, 1); }, 'not a real video');
    same('failed', $u->status($id, 1)['status']);
    throws(ValidationError::class, function () use ($u) { $u->appendChunk('../../etc/passwd', 1, 0, 'x'); }, 'traversal id');
});

test('chunked upload: a real video is assembled, checked, processed in the background and becomes attachable', function () use ($app) {
    $mp4 = tempnam(sys_get_temp_dir(), 'wdk') . '.mp4';
    exec('ffmpeg -v error -f lavfi -i testsrc=size=160x120:rate=10 -t 1 -c:v libx264 -pix_fmt yuv420p ' . escapeshellarg($mp4), $o, $code);
    if ($code !== 0) {
        skip_media("       (skipped: ffmpeg unavailable)\n");
        return;
    }
    $bytes = file_get_contents($mp4);
    $u = uploadSvc($app);
    $id = $u->start(7, 'مقطع.mp4', strlen($bytes))['uploadId'];
    throws(ValidationError::class, function () use ($u, $id) { $u->readyMediaId($id, 7); }, 'not ready yet');
    foreach (str_split($bytes, 1000) as $i => $part) {
        $u->appendChunk($id, 7, $i * 1000, $part);
    }
    $st = $u->complete($id, 7);
    same('ready', $st['status'], 'processed (synchronously in tests)');
    $mediaId = $u->readyMediaId($id, 7);
    $row = $app->media->row($mediaId);
    same('VIDEO', $row['kind']);
    same(hash('sha256', $bytes), $row['sha256'], 'stored bytes are the uploaded bytes');
    check($st['posterId'] !== null, 'poster generated');
    // The ready video attaches to a post through the normal editor input.
    seedTopic($app->content);
    $in = $app->content->simplePostInput('death_hereafter', ['title' => 'مع فيديو', 'body' => ''], null, $mediaId, false);
    same('VIDEO', $in['type']);
    @unlink($mp4);
});

test('dashboard upload endpoints: chunk PUT needs the CSRF header; limit and format are shown in the editor', function () use ($app) {
    makeEditor($app);
    seedTopic($app->content);
    $csrf = decode(api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery']))['csrfToken'];
    $dash = function (string $method, string $path, array $post = [], array $headers = [], string $raw = '', array $query = []) use ($app) {
        return $app->dashboard()->handle(new Request($method, $path, $query, $headers, $post, [], $raw, '10.0.0.1', true));
    };
    $start = $dash('POST', '/admin/uploads', ['_csrf' => $csrf, 'name' => 'a.mp4', 'size' => '4']);
    same(201, $start->status);
    $id = decode($start)['uploadId'];
    same(403, $dash('PUT', "/admin/uploads/$id", [], [], 'abcd', ['offset' => '0'])->status, 'no CSRF header');
    same(200, $dash('PUT', "/admin/uploads/$id", [], ['X-CSRF-Token' => $csrf], 'abcd', ['offset' => '0'])->status);
    same(4, decode($dash('GET', "/admin/uploads/$id"))['received']);
    $editor = $dash('GET', '/admin/posts/new', [], [], '', ['topic' => 'death_hereafter']);
    check(strpos($editor->body, 'الحد الأقصى 500 ميغابايت') !== false, 'limit shown');
    check(strpos($editor->body, '<script nonce=') !== false && strpos($editor->headers['Content-Security-Policy'], "script-src 'nonce-") !== false, 'script allowed only by nonce');
});

test('dashboard home is one posts list across topics with tabs, search, pagination and row actions', function () use ($app) {
    makeEditor($app);
    $c = $app->content;
    seedTopic($c);
    seedTopic($c, 'repentance');
    for ($i = 0; $i < 27; $i++) {
        newPublished($c, ['title' => "منشور $i", 'topic_id' => $i % 2 ? 'repentance' : 'death_hereafter']);
    }
    $draft = $c->createPost(postInput(['title' => 'مسودة خاصة']), null);
    decode(api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery']));
    $get = function (string $path, array $query = []) use ($app) {
        return $app->dashboard()->handle(new Request('GET', $path, $query, [], [], [], '', '10.0.0.1', true));
    };
    $home = $get('/admin/posts');
    same(200, $home->status);
    same(25, substr_count($home->body, 'class="ptitle"'), 'first page');
    check(strpos($home->body, 'صفحة 1 من 2') !== false, 'pagination');
    check(substr_count($home->body, '>حذف</a>') === 25 && substr_count($home->body, '>تحرير</a>') === 25, 'actions on every row');
    same(1, substr_count($get('/admin', ['status' => 'DRAFT'])->body, 'class="ptitle"'), 'drafts tab');
    check(strpos($get('/admin', ['q' => 'مسودة خاصة'])->body, "/admin/posts/$draft") !== false, 'search');
    same(3, substr_count($get('/admin', ['page' => '2'])->body, 'class="ptitle"'), 'second page');
    $new = $get('/admin/posts/new');
    check(strpos($new->body, 'name="topic_id"') !== false && strpos($new->body, 'name="title"') !== false, 'new post without a topic page');
    same(200, $get('/admin/topics')->status);
});

test('one record per post: paging the change feed never repeats a change, the posts list never repeats a post, a resend is an event not a post', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $a = newPublished($c, ['title' => 'منشور أ']);
    $b = newPublished($c, ['title' => 'منشور أ']); // same title on purpose: two separate posts, never merged
    for ($i = 1; $i <= 3; $i++) {
        $c->saveDraft($a, postInput(['title' => 'منشور أ', 'body' => "نص $i"]), null);
        $c->publishPost($a, null, "edit $i");
    }
    $c->repost($a, null);
    $c->repost($a, null);
    $seen = [];
    $since = 0;
    do {
        $page = $c->changesSince($since, 1);
        foreach ($page['changes'] as $ch) {
            check(!isset($seen[$ch['revision']]), 'change ' . $ch['revision'] . ' served twice');
            $seen[$ch['revision']] = true;
        }
        $since = $page['revision'];
    } while ($page['hasMore']);
    same(count($seen), (int) $app->pdo->query('SELECT COUNT(*) FROM content_changes')->fetchColumn(), 'every change exactly once');
    $ids = array_column($c->posts(), 'post_id');
    same(count($ids), count(array_unique($ids)), 'posts list unique');
    same(2, count(array_intersect($ids, [$a, $b])), 'same-title posts stay separate');
    same(2, (int) $app->pdo->query("SELECT COUNT(*) FROM repost_events WHERE post_id = '$a'")->fetchColumn(), 'two distinct resend events');
    same(2, (int) $app->pdo->query("SELECT COUNT(*) FROM posts WHERE post_id IN ('$a', '$b')")->fetchColumn(), 'resend creates no post');
});

test('attachments: ordered image attachments ship in the post payload, change the revision silently, and never publish a pending draft', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $pid = newPublished($c, ['title' => 'منشور بصورة']);
    $m = $app->media;
    $a = $m->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => pngFile(), 'name' => 'a.png'], null);
    $b = $m->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => pngFile(12, 10), 'name' => 'b.png'], null);
    $c->saveDraft($pid, postInput(['title' => 'منشور بصورة', 'body' => 'تعديل لم يُنشر']), null);
    $rev = (int) $c->postRow($pid)['post_revision'];
    $c->addAttachment($pid, $a, ['alt_text' => 'شروق', 'caption' => 'تعليق'], null);
    $c->addAttachment($pid, $b, [], null);
    $row = $c->postRow($pid);
    same($rev + 2, (int) $row['post_revision'], 'each attachment change is a new content revision');
    check($row['draft_payload'] !== null, 'the pending draft is untouched');
    check(strpos((string) $row['body'], 'تعديل لم يُنشر') === false, 'the draft text is not published');
    same(0, (int) $app->pdo->query("SELECT COUNT(*) FROM repost_events WHERE post_id = '$pid'")->fetchColumn(), 'no notification event');
    $payload = $c->postPayload($c->postRow($pid));
    same([$a, $b], array_column($payload['attachments'], 'mediaId'), 'order');
    same([true, false], array_column($payload['attachments'], 'primary'), 'first attachment is primary');
    same('شروق', $payload['attachments'][0]['altText'], 'alt text kept');
    $c->moveAttachment($pid, $b, -1, null);
    $c->setPrimaryAttachment($pid, $b, null);
    $payload = $c->postPayload($c->postRow($pid));
    same([$b, $a], array_column($payload['attachments'], 'mediaId'), 'reordered');
    same([true, false], array_column($payload['attachments'], 'primary'), 'primary moved');
    $media = $app->pdo->query("SELECT COUNT(*) FROM content_changes WHERE entity_type = 'media' AND entity_id = '$a'")->fetchColumn();
    check((int) $media > 0, 'attachment media is announced in the change feed');
    check(count($app->lifecycle->mediaUsage($a)) === 1, 'an attached image counts as used');
    $c->removeAttachment($pid, $b, null);
    $payload = $c->postPayload($c->postRow($pid));
    same([$a], array_column($payload['attachments'], 'mediaId'), 'removed');
    same([true], array_column($payload['attachments'], 'primary'), 'remaining attachment becomes primary');
    throws(ValidationError::class, function () use ($c, $pid) { $c->addAttachment($pid, 'not-a-media-id', [], null); }, 'unknown media refused');
});

test('audio attachment: server-probed duration, transcript in the feed, byte ranges, no server paths', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $pid = newPublished($c, ['title' => 'منشور بصوت']);
    $base = tempnam(sys_get_temp_dir(), 'wda');
    $mp3 = $base . '.mp3';
    exec('ffmpeg -v error -f lavfi -i anullsrc=r=44100:cl=mono -t 2 -metadata title=test ' . escapeshellarg($mp3) . ' 2>&1', $o, $code);
    if ($code !== 0) {
        skip_media("       (skipped: this machine cannot encode a test MP3)\n");
        return;
    }
    $id = $app->media->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => $mp3, 'name' => 'a.mp3'], null);
    same('AUDIO', $c->mediaRow($id)['kind']);
    $c->addAttachment($pid, $id, ['caption' => 'تسجيل', 'transcript' => 'النص المكتوب'], null);
    $payload = $c->postPayload($c->postRow($pid));
    same('AUDIO', $payload['attachments'][0]['kind']);
    same(2, (int) $payload['attachments'][0]['durationSec'], 'duration probed by the server');
    same('النص المكتوب', $payload['attachments'][0]['transcript']);
    $feed = json_encode($c->changesSince(0, 100));
    check(strpos($feed, $c->mediaRow($id)['storage_key']) === false, 'storage key stays private');
    $full = api($app, 'GET', "/api/v1/media/$id");
    same(200, $full->status);
    same('audio/mpeg', $full->headers['Content-Type']);
    same('"' . hash_file('sha256', $mp3) . '"', $full->headers['ETag'], 'ETag is the checksum the app verifies');
    $part = api($app, 'GET', "/api/v1/media/$id", [], ['Range' => 'bytes=100-199']);
    same(206, $part->status);
    same('bytes 100-199/' . filesize($mp3), $part->headers['Content-Range']);
    @unlink($mp3);
    @unlink($base);
});

test('dashboard attachments: sign-in and CSRF required; upload, edit, order, cover and confirmed removal', function () use ($app) {
    makeEditor($app);
    $c = $app->content;
    seedTopic($c);
    $pid = newPublished($c, ['title' => 'منشور بمرفقات']);
    $base = "/admin/posts/$pid/attachments";
    $dash = function (string $path, array $post = [], array $files = []) use ($app) {
        return $app->dashboard()->handle(new Request('POST', $path, [], [], $post, $files, '', '10.0.0.1', true));
    };
    $png = function (int $w): array {
        return ['file' => ['error' => UPLOAD_ERR_OK, 'tmp_name' => pngFile($w, 9), 'name' => "$w.png"]];
    };
    $dash($base, [], $png(10));
    same(0, count($c->attachments($pid)), 'an anonymous upload stores nothing');
    $csrf = decode(api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery']))['csrfToken'];
    $dash($base, ['_csrf' => 'wrong'], $png(10));
    same(0, count($c->attachments($pid)), 'a bad CSRF token stores nothing');
    same(303, $dash($base, ['_csrf' => $csrf, 'alt_text' => 'أول'], $png(10))->status);
    same(303, $dash($base, ['_csrf' => $csrf], $png(11))->status);
    list($a, $b) = array_column($c->attachments($pid), 'media_id');
    same(303, $dash("$base/$b/up", ['_csrf' => $csrf])->status);
    same([$b, $a], array_column($c->attachments($pid), 'media_id'), 'order saved');
    same(303, $dash("$base/$b/primary", ['_csrf' => $csrf])->status);
    same(303, $dash("$base/$a/save", ['_csrf' => $csrf, 'alt_text' => 'نص بديل', 'caption' => 'تعليق'])->status);
    $payload = $c->postPayload($c->postRow($pid));
    same([true, false], array_column($payload['attachments'], 'primary'), 'cover saved');
    same('نص بديل', $payload['attachments'][1]['altText'], 'edited text saved');
    same(422, $dash("$base/$a/remove", ['_csrf' => $csrf])->status, 'removal needs confirmation');
    same(2, count($c->attachments($pid)));
    same(303, $dash("$base/$a/remove", ['_csrf' => $csrf, 'confirm' => '1'])->status);
    same([$b], array_column($c->attachments($pid), 'media_id'));
});

test('export/import keeps the attachments of a post', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $pid = newPublished($c);
    $a = $app->media->upload(['error' => UPLOAD_ERR_OK, 'tmp_name' => pngFile(), 'name' => 'a.png'], null);
    $c->addAttachment($pid, $a, ['alt_text' => 'وصف'], null);
    $port = new Portability($app->pdo);
    $data = json_decode((string) json_encode($port->export()), true);
    reset_db($app->pdo);
    $port->import($data);
    $payload = $c->postPayload($c->postRow($pid));
    same([$a], array_column($payload['attachments'], 'mediaId'), 'attachment restored');
    same('وصف', $payload['attachments'][0]['altText']);
});

test('ramadan dates endpoint serves the expected Egypt date with its status and authority', function () use ($app) {
    $r = api($app, 'GET', '/api/v1/ramadan');
    same(200, $r->status);
    same(304, api($app, 'GET', '/api/v1/ramadan', [], ['If-None-Match' => $r->headers['ETag']])->status, 'ETag revalidation');
    $d = decode($r);
    $eg = $d['regions'][0];
    same('EG', $eg['id']);
    same('Africa/Cairo', $eg['timeZone']);
    same('2027-02-08', $eg['seasons'][0]['start']);
    same('expected', $eg['seasons'][0]['status'], 'never presented as confirmed before the announcement');
    check(strpos($eg['authorityAr'], 'دار الإفتاء') !== false, 'authority named');
});

test('dashboard repost sends a published post again without any content change', function () use ($app) {
    makeEditor($app);
    $c = $app->content;
    seedTopic($c);
    $pid = newPublished($c, ['title' => 'منشور لإعادة الإرسال']);
    $before = $app->pdo->query("SELECT post_revision, checksum, body, updated_at FROM posts WHERE post_id = '$pid'")->fetch();
    $csrf = decode(api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery']))['csrfToken'];
    $dash = function (string $method, string $path, array $post = [], array $query = []) use ($app) {
        return $app->dashboard()->handle(new Request($method, $path, $query, [], $post, [], '', '10.0.0.1', true));
    };
    check(strpos($dash('GET', '/admin/posts')->body, "/admin/posts/$pid/repost") !== false, 'repost on the posts list row');
    check(strpos($dash('GET', "/admin/posts/$pid")->body, "/admin/posts/$pid/repost") !== false, 'repost on the editor');
    check(strpos($dash('GET', "/admin/posts/$pid")->body, 'إعادة إرسال الإشعار الآن') !== false, 'explicit resend label');
    $rev = $c->manifest()['revision'];

    $r = $dash('POST', "/admin/posts/$pid/repost", ['_csrf' => $csrf, 'back' => 'list']);
    same(303, $r->status);
    check(strpos($r->headers['Location'], 'reposted=1') !== false, 'list confirmation');
    $r2 = $dash('POST', "/admin/posts/$pid/repost", ['_csrf' => $csrf]);
    check(strpos($r2->headers['Location'], 'saved=reposted') !== false, 'editor confirmation');
    check(strpos($dash('GET', "/admin/posts/$pid", [], ['saved' => 'reposted'])->body, 'تمت إعادة الإرسال') !== false, 'message shown');

    $after = $app->pdo->query("SELECT post_revision, checksum, body FROM posts WHERE post_id = '$pid'")->fetch();
    same((int) $before['post_revision'], (int) $after['post_revision'], 'no new revision');
    same($before['checksum'], $after['checksum'], 'content untouched');
    $events = $app->pdo->query("SELECT event_id, reason FROM repost_events WHERE post_id = '$pid'")->fetchAll();
    same(2, count($events), 'each repost is its own event');
    same(['repost', 'repost'], array_column($events, 'reason'));
    $changes = $c->changesSince($rev, 100)['changes'];
    same(['repost', 'repost'], array_column($changes, 'entityType'), 'only repost events in the feed, no post upsert');
});

test('dashboard keeps publish, silent edit, edit-with-notification and repost as distinct events', function () use ($app) {
    makeEditor($app);
    $c = $app->content;
    seedTopic($c);
    $csrf = decode(api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'ed@example.org', 'password' => 'correct horse battery']))['csrfToken'];
    $dash = function (string $method, string $path, array $post = []) use ($app) {
        return $app->dashboard()->handle(new Request($method, $path, [], [], $post, [], '', '10.0.0.1', true));
    };
    $loc = $dash('POST', '/admin/posts', ['_csrf' => $csrf, 'topic_id' => 'death_hereafter', 'title' => 'أول نشر', 'body' => 'نص', 'action' => 'publish'])->headers['Location'];
    preg_match('#/admin/posts/([0-9a-f-]{36})#', $loc, $m);
    $pid = $m[1];
    $reposts = function () use ($app, $pid) { return $app->pdo->query("SELECT reason FROM repost_events WHERE post_id = '$pid' ORDER BY change_revision")->fetchAll(PDO::FETCH_COLUMN); };
    same([], $reposts(), 'first publication is not a repost');
    $editor = $dash('GET', "/admin/posts/$pid")->body;
    check(strpos($editor, 'value="publish_notify"') !== false, 'edit-with-notification offered for a published post');

    $dash('POST', "/admin/posts/$pid", ['_csrf' => $csrf, 'title' => 'أول نشر', 'body' => 'تعديل صامت', 'action' => 'publish']);
    same([], $reposts(), 'silent edit');
    same(2, (int) $app->pdo->query("SELECT post_revision FROM posts WHERE post_id = '$pid'")->fetchColumn());

    $r = $dash('POST', "/admin/posts/$pid", ['_csrf' => $csrf, 'title' => 'أول نشر', 'body' => 'تعديل مع تنبيه', 'action' => 'publish_notify']);
    check(strpos($r->headers['Location'], 'saved=notified') !== false);
    same(['update'], $reposts(), 'edit with notification');
    same(3, (int) $app->pdo->query("SELECT post_revision FROM posts WHERE post_id = '$pid'")->fetchColumn());

    $dash('POST', "/admin/posts/$pid/repost", ['_csrf' => $csrf]);
    same(['update', 'repost'], $reposts(), 'explicit repost');
    same(3, (int) $app->pdo->query("SELECT post_revision FROM posts WHERE post_id = '$pid'")->fetchColumn(), 'repost keeps the revision');
    same(1, (int) $app->pdo->query('SELECT COUNT(*) FROM posts')->fetchColumn(), 'one stable post');
});

test('every published post is notification-eligible whatever its topic; old disabled posts are repaired through the feed', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    seedTopic($c, 'repentance');
    $death = newPublished($c, ['title' => 'الموت', 'notification_eligible' => 0]);
    $withDraft = newPublished($c, ['title' => 'مع مسودة', 'topic_id' => 'repentance', 'notification_eligible' => 0]);
    $c->saveDraft($withDraft, postInput(['title' => 'مع مسودة', 'body' => 'تعديل لم يُنشر', 'topic_id' => 'repentance', 'notification_eligible' => 0]), null);
    $ok = newPublished($c, ['title' => 'مفعّل']);

    // An editor edit can never keep an old 0.
    $row = $c->postRow($ok);
    same(1, $c->simplePostInput('', ['title' => 'x', 'body' => 'y'], array_merge($row, ['notification_eligible' => 0]), null, false)['notification_eligible']);

    $rev = $c->manifest()['revision'];
    $result = $c->enableNotificationsForAllPublished(null);
    same([$death], $result['republished']);
    same([$withDraft], $result['draftOnly']);
    same(0, (int) $app->pdo->query("SELECT COUNT(*) FROM posts WHERE status = 'PUBLISHED' AND notification_eligible = 0")->fetchColumn());
    $changes = $c->changesSince($rev, 100)['changes'];
    same(1, count($changes), 'one upsert for the repaired post');
    same($death, $changes[0]['entityId']);
    check($changes[0]['payload']['notificationEligible'] === true, 'the feed carries the new flag');
    same(0, (int) $app->pdo->query('SELECT COUNT(*) FROM repost_events')->fetchColumn(), 'repair never re-notifies');
    same('تعديل لم يُنشر', json_decode((string) $c->postRow($withDraft)['draft_payload'], true)['body'], 'pending edit kept, not published');
    same(['republished' => [], 'draftOnly' => []], $c->enableNotificationsForAllPublished(null), 'idempotent');
});

test('a curated collection publishes once, with stable ids, sources kept, and never revives a deleted post', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    $c->saveTopic(['topic_id' => 'intention_general', 'title' => 'النية', 'section' => 'INTENTION'], null, true);
    $c->publishTopic('intention_general', '1.0', null);
    $items = [
        ['key' => 'a', 'topic_id' => 'intention_general', 'title' => 'نيّة الأكل', 'body' => "سطر\n\n«نص»", 'category' => 'intention', 'source' => 'صحيح البخاري (1)', 'reference_text' => 'صحيح البخاري (1)، عن عمر', 'grade' => 'صحيح', 'sort_order' => 100],
        ['key' => 'b', 'topic_id' => 'death_hereafter', 'title' => 'كل نفس ذائقة الموت', 'body' => "سطر\n\n﴿آية﴾", 'category' => 'hereafter', 'source' => 'سورة آل عمران: 185', 'reference_text' => 'سورة آل عمران: 185', 'grade' => '', 'sort_order' => 101],
    ];
    $r = $c->publishCollection($items, null);
    same(['a', 'b'], $r['published']);
    $rows = $app->pdo->query("SELECT post_id, section, status, notification_eligible, source, grade FROM posts ORDER BY sort_order")->fetchAll();
    same(['POSTS', 'POSTS'], array_column($rows, 'section'), 'one Posts section: the intention topic lives inside POSTS');
    check(array_unique(array_column($rows, 'status')) === ['PUBLISHED'] && array_unique(array_column($rows, 'notification_eligible')) === [1], 'published and eligible');
    same('صحيح البخاري (1)', $rows[0]['source']);
    same(['published' => [], 'skipped' => ['a', 'b']], $c->publishCollection($items, null), 'idempotent');
    $app->lifecycle->deletePost($rows[1]['post_id'], null);
    same(['published' => [], 'skipped' => ['a', 'b']], $c->publishCollection($items, null), 'a deleted post stays deleted');
});


// ---- editorial catalog ---------------------------------------------------------------------------

function dash(App $app, string $method, string $path, array $post = [], array $query = []): Wadhakkir\Response
{
    if ($method === 'POST' && !isset($post['_csrf'])) {
        $post['_csrf'] = $app->auth->csrfToken();
    }
    $app->texts->forget(); // on the server every request reads the texts anew
    return $app->dashboard()->handle(new Request($method, $path, $query, [], $post, [], '', '10.0.0.1', true));
}

function signIn(App $app, string $role = 'admin', string $email = 'admin@example.org'): int
{
    $app->auth->logout();
    $id = makeEditor($app, $email, 'correct horse battery', $role);
    $r = api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => $email, 'password' => 'correct horse battery']);
    same(200, $r->status, 'login');
    return $id;
}

function bundled(): array
{
    return json_decode((string) file_get_contents(__DIR__ . '/../data/editorial_bundled.json'), true);
}

test('template renderer and minute phrases match the shared Kotlin fixture', function () {
    $cases = json_decode((string) file_get_contents(__DIR__ . '/../../app/src/test/resources/catalog/render_cases.json'), true);
    foreach ($cases['render'] as $c) {
        same($c['expected'], Wadhakkir\TemplateRenderer::render($c['template'], $c['values']), 'render ' . $c['template']);
    }
    foreach ($cases['minutes'] as $m) {
        same($m[1], Wadhakkir\TemplateRenderer::minutesPhrase($m[0]), 'minutes ' . $m[0]);
    }
    check(Wadhakkir\TemplateRenderer::hasMalformedBraces('نص {prayer'), 'unclosed brace');
    check(!Wadhakkir\TemplateRenderer::hasMalformedBraces('نص {prayer}'), 'valid slot');
});

test('schema rejects unknown slots, bad enums, missing fields and a scholar review without a reviewer', function () {
    $base = ['label' => 'ق', 'occasion' => 'prayer_before', 'body' => 'نص {prayer}'];
    same('نص {prayer}', Wadhakkir\EditorialSchema::validate('template', $base)['body']);
    throws(ValidationError::class, function () use ($base) { Wadhakkir\EditorialSchema::validate('template', ['body' => 'نص {minutes}', 'occasion' => 'prayer_after'] + $base); }, 'minutes not allowed after prayer');
    throws(ValidationError::class, function () use ($base) { Wadhakkir\EditorialSchema::validate('template', ['body' => '{system("id")}'] + $base); }, 'code is not a slot');
    throws(ValidationError::class, function () use ($base) { Wadhakkir\EditorialSchema::validate('template', ['occasion' => 'x'] + $base); }, 'unknown occasion');
    throws(ValidationError::class, function () use ($base) { Wadhakkir\EditorialSchema::validate('template', ['prayers' => ['fajr', 'midnight']] + $base); }, 'unknown prayer');
    throws(ValidationError::class, function () use ($base) { Wadhakkir\EditorialSchema::validate('template', ['body' => ''] + $base); }, 'body required');
    throws(ValidationError::class, function () use ($base) { Wadhakkir\EditorialSchema::validate('template', ['post_id' => '../../etc'] + $base); }, 'post id format');
    throws(ValidationError::class, function () { Wadhakkir\EditorialSchema::validate('name', ['name' => 'السميع', 'meaning' => 'م', 'review_state' => 'scholar_reviewed']); }, 'reviewer required');
    same(['fajr', 'isha'], Wadhakkir\EditorialSchema::validate('template', ['prayers' => ['isha', 'fajr', 'fajr']] + $base)['prayers'], 'canonical order');
});

/** Imports the bundled defaults (drafts) and publishes them, as an admin would after review. */
function importAndPublish($e): array
{
    $r = $e->importBundled(bundled());
    foreach ($r['imported'] as $id) {
        $e->publish($id, null);
    }
    return $r;
}

test('bundled import creates drafts only; publishing is explicit; untouched auto-published items return to draft', function () use ($app) {
    $e = $app->editorial;
    $drafts = $e->importBundled(bundled());
    same(count(bundled()), count($drafts['imported']));
    same(0, (int) $app->pdo->query("SELECT COUNT(*) FROM editorial_items WHERE status <> 'DRAFT'")->fetchColumn(), 'import publishes nothing');
    same([], $e->catalog()['names'], 'nothing public after import');
    foreach ($drafts['imported'] as $id) {
        $e->publish($id, null);
    }
    $row = $e->row('name_01_sami');
    $e->save('name_01_sami', ['meaning' => 'معدّل'] + $row['data'], null, (int) $row['version']);
    $e->publish('name_01_sami', null);
    $dry = $e->unpublishUntouchedBundled(true);
    check(!in_array('name_01_sami', $dry, true) && count($dry) === count(bundled()) - 1, 'edited item is left alone');
    same(count(bundled()), (int) $app->pdo->query("SELECT COUNT(*) FROM editorial_items WHERE status = 'PUBLISHED'")->fetchColumn(), 'dry run writes nothing');
    $e->unpublishUntouchedBundled(false);
    same(['name_01_sami'], array_column($e->catalog()['names'], 'id'));
    same(count(bundled()), (int) $app->pdo->query('SELECT COUNT(*) FROM editorial_items')->fetchColumn(), 'nothing deleted');
});

test('bundled import is idempotent and never overwrites an edit or revives an archived item', function () use ($app) {
    $e = $app->editorial;
    $r = importAndPublish($e);
    same(count(bundled()), count($r['imported']));
    $cat = $e->catalog();
    same(8, count($cat['names']));
    same(16, count($cat['intentions']));
    check(count($cat['templates']) >= 20, 'templates');
    $pre = array_values(array_filter($cat['templates'], function ($t) { return $t['id'] === 'tpl_prayer_before_default'; }))[0];
    same('بعد {minutes} دقيقة يدخل وقت {prayer}. تهيّأ للوقوف بين يدي الله.', $pre['body']);
    check(!isset($pre['notes']) && !isset($pre['label']), 'internal fields stay private');
    $row = $e->row('tpl_prayer_before_default');
    $e->save('tpl_prayer_before_default', ['body' => 'نص معدّل {prayer}'] + $row['data'], null, (int) $row['version']);
    $e->archive('name_07_rahim', null);
    same([], $e->importBundled(bundled())['imported'], 'second import adds nothing');
    same('نص معدّل {prayer}', $e->row('tpl_prayer_before_default')['data']['body'], 'edit kept');
    same('ARCHIVED', $e->row('name_07_rahim')['status'], 'archived stays archived');
});

test('Test A: a Dhuhr-only edit is a draft until published, other prayers keep the default, rollback restores', function () use ($app) {
    $e = $app->editorial;
    importAndPublish($e);
    $before = $e->catalog();
    $rev0 = $before['revision'];
    $copy = $e->duplicate('tpl_prayer_before_default', null);
    $row = $e->row($copy);
    $e->save($copy, array_merge($row['data'], ['prayers' => ['dhuhr'], 'body' => 'بعد {minutes_phrase} يدخل وقت {prayer}. أقبل على صلاتك بقلب حاضر.']), null, (int) $row['version']);
    same($before['checksum'], $e->catalog()['checksum'], 'a saved draft changes nothing public');
    $rev = $e->publish($copy, null);
    check($rev > $rev0, 'publication advances the catalog revision');
    $cat = $e->catalog();
    $dhuhr = array_values(array_filter($cat['templates'], function ($t) use ($copy) { return $t['id'] === $copy; }))[0];
    same(['dhuhr'], $dhuhr['prayers']);
    $p = $e->previewTemplate($e->row($copy)['data'], 'dhuhr', 10);
    same('بعد ١٠ دقائق يدخل وقت الظهر. أقبل على صلاتك بقلب حاضر.', $p['body']);
    $def = array_values(array_filter($cat['templates'], function ($t) { return $t['id'] === 'tpl_prayer_before_default'; }))[0];
    same([], $def['prayers'], 'the default still covers the other prayers');
    // Edit again, publish, then roll back to the first published text as a new version.
    $row = $e->row($copy);
    $e->save($copy, array_merge($row['data'], ['body' => 'نص ثالث {prayer}']), null, (int) $row['version']);
    $e->publish($copy, null);
    $hist = $e->history($copy);
    $firstPublished = array_values(array_filter($hist, function ($v) { return $v['action'] === 'publish'; }));
    $target = end($firstPublished);
    $v = $e->rollback($copy, (int) $target['id'], null);
    $e->publish($copy, null);
    same('بعد {minutes_phrase} يدخل وقت {prayer}. أقبل على صلاتك بقلب حاضر.', $e->row($copy)['published_data']['body']);
    same($v, (int) $e->row($copy)['published_version'], 'rollback is a new version');
    check(count($e->history($copy)) >= 7, 'history kept');
});

test('version conflicts never overwrite, archived items cannot be edited', function () use ($app) {
    $e = $app->editorial;
    $id = $e->create('intention', ['text' => 'نية العمل', 'contexts' => ['work']], null);
    $e->save($id, ['text' => 'نية العمل الحلال', 'contexts' => ['work']], null, 1);
    throws(ValidationError::class, function () use ($e, $id) { $e->save($id, ['text' => 'قديم', 'contexts' => ['work']], null, 1); }, 'stale version');
    same('نية العمل الحلال', $e->row($id)['data']['text']);
    $e->archive($id, null);
    throws(ValidationError::class, function () use ($e, $id) { $e->save($id, ['text' => 'x', 'contexts' => ['work']], null, 3); }, 'archived');
    $e->restore($id, null);
    same('DRAFT', $e->row($id)['status']);
});

test('Test B: work intention linked to الرزّاق and a post; archiving the post removes only the link', function () use ($app) {
    $e = $app->editorial;
    $c = $app->content;
    seedTopic($c);
    importAndPublish($e);
    $post = newPublished($c, ['title' => 'الرزق والتوكل']);
    $intent = $e->create('intention', ['text' => 'نية العمل: أعمل لأكفّ نفسي وأهلي بالحلال.', 'contexts' => ['work', 'income'], 'name_id' => 'name_08_razzaq', 'post_id' => $post], null);
    throws(ValidationError::class, function () use ($e) {
        $draftName = $e->create('name', ['name' => 'الوهاب', 'meaning' => 'معنى', 'review_state' => 'unreviewed'], null);
        $t = $e->create('intention', ['text' => 'نية', 'contexts' => ['daily'], 'name_id' => $draftName], null);
        $e->publish($t, null);
    }, 'cannot publish with a link to an unpublished name');
    $e->publish($intent, null);
    $tpl = $e->create('template', ['label' => 'صباح العمل', 'occasion' => 'adhkar_morning', 'body' => '{intention}', 'expanded' => '{name}: {meaning} ({reference})', 'cta' => 'اقرأ المنشور', 'intention_id' => $intent, 'name_id' => 'name_08_razzaq', 'post_id' => $post], null);
    $e->publish($tpl, null);
    $p = $e->previewTemplate($e->row($tpl)['data'], 'fajr', 0);
    same('نية العمل: أعمل لأكفّ نفسي وأهلي بالحلال.', $p['body']);
    same('الرزّاق: يرزق عباده، فخذ بالأسباب وتوكّل عليه. (الذاريات ٥٨)', $p['expanded']);
    $cat = $e->catalog();
    same([['id' => $post, 'title' => 'الرزق والتوكل', 'hasVideo' => false]], $cat['posts']);
    $usage = $e->usage('post', $post);
    same(2, count($usage), 'reverse view lists both items');
    $app->lifecycle->unpublishPost($post, null);
    $cat2 = $e->catalog();
    same([], $cat2['posts'], 'an unpublished post leaves the catalog');
    $t = array_values(array_filter($cat2['templates'], function ($x) use ($tpl) { return $x['id'] === $tpl; }))[0];
    same('', $t['postId'], 'link cleared, template kept');
    same($intent, $t['intentionId']);
    same(2, count($e->brokenPublished()), 'home page warns');
    check($cat2['checksum'] !== $cat['checksum'], 'checksum follows the change');
});

test('Test C: a Monday/Thursday fasting benefit reaches the catalog with its days and evidence', function () use ($app) {
    $e = $app->editorial;
    $id = $e->create('benefit', ['text' => 'تُعرض الأعمال يوم الاثنين والخميس.', 'evidence' => 'تُعرض الأعمال يوم الاثنين والخميس، فأحب أن يُعرض عملي وأنا صائم', 'reference' => 'سنن الترمذي ٧٤٧', 'grade' => 'حسن (الترمذي)', 'fasting_days' => ['monday', 'thursday'], 'contexts' => ['fasting'], 'review_state' => 'editor_checked'], null);
    $e->publish($id, null);
    $b = $e->catalog()['benefits'][0];
    same(['monday', 'thursday'], $b['fastingDays']);
    same('سنن الترمذي ٧٤٧', $b['reference']);
    same('editor_checked', $b['reviewState']);
    check(!array_key_exists('reviewer', $b) && !array_key_exists('notes', $b), 'reviewer-private fields stay off the public catalog');
});

test('public catalog: drafts and archived never appear; ETag 304; expired templates drop; old endpoints unchanged', function () use ($app) {
    $e = $app->editorial;
    $draft = $e->create('name', ['name' => 'الحكيم', 'meaning' => 'مسودة', 'review_state' => 'unreviewed'], null);
    $pub = $e->create('name', ['name' => 'الحليم', 'meaning' => 'منشور', 'review_state' => 'unreviewed'], null);
    $e->publish($pub, null);
    $old = $e->create('template', ['label' => 'قديم', 'occasion' => 'prayer_after', 'body' => 'نص', 'active_until' => '2020-01-01'], null);
    $e->publish($old, null);
    $r = api($app, 'GET', '/api/v1/catalog');
    same(200, $r->status);
    $d = decode($r);
    same(1, $d['schemaVersion']);
    same([$pub], array_column($d['names'], 'id'));
    same([], $d['templates'], 'expired template left out');
    same(304, api($app, 'GET', '/api/v1/catalog', [], ['if-none-match' => $r->headers['ETag']])->status);
    $row = $e->row($pub);
    $e->save($pub, ['meaning' => 'تعديل لم يُنشر'] + $row['data'], null, (int) $row['version']);
    same('منشور', decode(api($app, 'GET', '/api/v1/catalog'))['names'][0]['meaning'], 'pending edit is not public');
    same(304, api($app, 'GET', '/api/v1/catalog', [], ['if-none-match' => $r->headers['ETag']])->status, 'unchanged ETag');
    $e->archive($pub, null);
    same([], decode(api($app, 'GET', '/api/v1/catalog'))['names']);
    same(0, (int) $app->pdo->query('SELECT COUNT(*) FROM content_changes')->fetchColumn(), 'post change log untouched: older apps see nothing new');
    same(405, api($app, 'POST', '/api/v1/catalog')->status);
    unset($draft);
});

test('dashboard editorial: sign-in, CSRF, role rules, create/publish, bulk confirmation, history and escaping', function () use ($app) {
    $app->auth->logout();
    same(303, dash($app, 'GET', '/admin/e/template')->status, 'signed out -> login');
    $editor = signIn($app, 'editor', 'editor@example.org');
    same(200, dash($app, 'GET', '/admin/home')->status);
    $r = dash($app, 'POST', '/admin/e/intention', ['text' => '<script>x</script> نية', 'contexts' => ['work'], 'action' => 'draft', '_csrf' => 'wrong']);
    same(403, $r->status, 'bad CSRF refused');
    same(0, (int) $app->pdo->query('SELECT COUNT(*) FROM editorial_items')->fetchColumn());
    same(403, dash($app, 'POST', '/admin/e/intention', ['text' => 'نية', 'contexts' => ['work'], 'action' => 'publish'])->status, 'editor cannot publish');
    $r = dash($app, 'POST', '/admin/e/intention', ['text' => '<script>x</script> نية', 'contexts' => ['work'], 'action' => 'review']);
    same(303, $r->status);
    $id = (string) $app->pdo->query('SELECT item_id FROM editorial_items')->fetchColumn();
    same('REVIEW', $app->editorial->row($id)['status']);
    $page = dash($app, 'GET', '/admin/e/intention/' . $id)->body;
    check(strpos($page, '<script>x</script>') === false && strpos($page, '&lt;script&gt;') !== false, 'escaped');
    same(403, dash($app, 'POST', '/admin/e/intention/' . $id . '/publish')->status, 'editor cannot publish an existing item');
    same(403, dash($app, 'GET', '/admin/users')->status, 'editor cannot manage accounts');
    same(422, dash($app, 'POST', '/admin/e/intention/' . $id, ['text' => '', 'contexts' => ['work'], '_version' => '2'])->status, 'invalid submission explained');
    $app->auth->logout();
    signIn($app, 'admin', 'admin@example.org');
    same(303, dash($app, 'POST', '/admin/e/intention/' . $id . '/publish')->status);
    same('PUBLISHED', $app->editorial->row($id)['status']);
    $confirm = dash($app, 'POST', '/admin/e/intention/bulk', ['ids' => [$id], 'bulk' => 'archive']);
    same(200, $confirm->status);
    check(strpos($confirm->body, 'تأكيد أرشفة') !== false, 'confirmation page first');
    same('PUBLISHED', $app->editorial->row($id)['status'], 'nothing archived before confirmation');
    dash($app, 'POST', '/admin/e/intention/bulk', ['ids' => [$id], 'bulk' => 'archive', 'confirmed' => '1']);
    same('ARCHIVED', $app->editorial->row($id)['status']);
    check(strpos(dash($app, 'GET', '/admin/e/intention/' . $id . '/history')->body, 'أرشفة') !== false, 'history lists actions');
    same(200, dash($app, 'GET', '/admin/users')->status);
    same(303, dash($app, 'POST', '/admin/users/' . $editor . '/toggle')->status);
    same(0, (int) $app->pdo->query('SELECT active FROM editor_accounts WHERE id = ' . $editor)->fetchColumn(), 'deactivated');
    same([$id], array_column($app->editorial->search('intention', ['status' => 'ARCHIVED', 'q' => 'نيه'])['rows'], 'item_id'), 'search folds ta marbuta');
    same('/admin/intentions', dash($app, 'GET', '/admin/e/intention')->headers['Location'], 'the old list leads to the one page of intentions');
});

test('dashboard template editor shows allowed slots and a live preview with the linked post action', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    importAndPublish($app->editorial);
    $post = newPublished($c, ['title' => 'كيف تخشع في صلاتك؟']);
    signIn($app);
    $r = dash($app, 'POST', '/admin/e/template', ['label' => 'الظهر', 'occasion' => 'prayer_before', 'prayers' => ['dhuhr'], 'title' => 'اقترب موعد صلاة {prayer}', 'body' => 'تهيّأ للوقوف بين يدي الله', 'intention_id' => 'intention_prayer_2', 'name_id' => 'name_01_sami', 'expanded' => '{intention}' . "\n" . '{name}: {meaning}', 'post_id' => $post, 'cta' => 'اقرأ المنشور', 'weight' => '1', 'action' => 'publish']);
    same(303, $r->status);
    $loc = $r->headers['Location'];
    $page = dash($app, 'GET', substr($loc, 0, (int) strpos($loc, '?')), [], ['prayer' => 'dhuhr', 'minutes' => '10'])->body;
    check(strpos($page, 'اقترب موعد صلاة الظهر') !== false, 'title rendered');
    check(strpos($page, 'السميع: يسمع دعاءك وإن خفي صوتك.') !== false, 'name rendered');
    check(strpos($page, '[المدة المتبقية]') !== false && strpos($page, '{minutes_phrase}') === false, 'placeholders shown in Arabic');
    check(strpos($page, '<span>اقرأ المنشور</span>') !== false, 'action shown for a published post');
    $bad = dash($app, 'POST', '/admin/e/template', ['label' => 'x', 'occasion' => 'prayer_after', 'body' => 'بعد {minutes}', 'action' => 'draft']);
    same(422, $bad->status, 'slot not allowed for the occasion');
    check(strpos(dash($app, 'GET', '/admin/posts/' . $post)->body, 'مرتبط بالمحتوى التحريري') !== false, 'post editor shows usage');
});

function worshipPackage(): array
{
    $p = json_decode((string) file_get_contents(__DIR__ . '/../../content/ar/import_package.json'), true);
    check(is_array($p) && count($p['records']) > 200, 'the content package is readable');
    return $p;
}

test('worship import: a dry run writes nothing, the real run creates drafts only, re-import is a no-op', function () use ($app) {
    $e = $app->editorial;
    $pkg = worshipPackage();
    $dry = $e->importWorship($pkg, true, null);
    same([], $dry['errors'], 'every record, pool and combo validates');
    same(count($pkg['records']) + count($pkg['pools']) + count($pkg['templates']), count($dry['create']));
    same(0, (int) $app->pdo->query('SELECT COUNT(*) FROM editorial_items')->fetchColumn(), 'dry run wrote nothing');
    $res = $e->importWorship($pkg, false, null);
    same(count($dry['create']), count($res['create']));
    same(0, (int) $app->pdo->query("SELECT COUNT(*) FROM editorial_items WHERE status <> 'DRAFT'")->fetchColumn(), 'nothing published on import');
    same(0, (int) $app->pdo->query("SELECT COUNT(*) FROM editorial_items WHERE kind = 'worship' AND data NOT LIKE '%\"review_state\":\"unreviewed\"%'")->fetchColumn(), 'imports carry no approval');
    $again = $e->importWorship($pkg, false, null);
    same(0, count($again['create']) + count($again['update']), 'unchanged package changes nothing');
    $r = $e->row('name_razzaq');
    same('الرزاق', $r['data']['extra']['name']);
    check(strpos(json_encode($r['data']['sources'], JSON_UNESCAPED_UNICODE), 'سورة الذاريات') !== false, 'sources kept');
    same(0, (int) $app->pdo->query('SELECT COUNT(*) FROM content_changes')->fetchColumn(), 'post change log untouched');
    throws(Wadhakkir\ValidationError::class, function () use ($e) { $e->importWorship(['schema' => 'other'], true, null); }, 'foreign package refused');
});

test('worship publication needs a named scholar review; the worship catalog serves only reviewed, published content', function () use ($app) {
    $e = $app->editorial;
    $e->importWorship(worshipPackage(), false, null);
    throws(Wadhakkir\ValidationError::class, function () use ($e) { $e->publish('pm_021_sujud_near', null); }, 'unreviewed publish refused');
    $row = $e->row('pm_021_sujud_near');
    $e->save('pm_021_sujud_near', ['review_state' => 'scholar_reviewed', 'reviewer' => 'مراجع الاختبار', 'reviewed_at' => '2026-12-21'] + $row['data'], null, (int) $row['version']);
    $e->publish('pm_021_sujud_near', null);
    $e->publish('pool_prayer_meanings', null);
    $e->publish('tpl_fajr_editorial', null);
    $r = api($app, 'GET', '/api/v1/catalog/worship');
    same(200, $r->status);
    $d = decode($r);
    same(1, $d['schemaVersion']);
    same(['pm_021_sujud_near'], array_column($d['items'], 'id'));
    same([], $d['items'][0]['relatedItems'], 'links to unpublished items are dropped');
    same(['pm_021_sujud_near'], $d['pools'][0]['members'], 'pool reduced to published members');
    same([], $d['combos'], 'combo with an unpublished fixed slot is withheld');
    check(!isset($d['items'][0]['notes']), 'internal notes stay private');
    same(304, api($app, 'GET', '/api/v1/catalog/worship', [], ['if-none-match' => $r->headers['ETag']])->status);
    $old = decode(api($app, 'GET', '/api/v1/catalog'));
    same([], $old['templates'], 'the older catalog never sees worship kinds');
    same(['templates', 'intentions', 'names', 'benefits', 'posts', 'hadith'], array_values(array_diff(array_keys($old), ['schemaVersion', 'revision', 'checksum'])));
    $e->unpublish('pm_021_sujud_near', null);
    same([], decode(api($app, 'GET', '/api/v1/catalog/worship'))['items'], 'unpublish removes it');
});

test('worship re-import never overwrites a reviewer decision and keeps every version', function () use ($app) {
    $e = $app->editorial;
    $pkg = worshipPackage();
    $e->importWorship($pkg, false, null);
    $row = $e->row('int_work_halal');
    $e->save('int_work_halal', ['review_state' => 'scholar_reviewed', 'reviewer' => 'مراجع', 'reviewed_at' => '2026-12-21'] + $row['data'], null, (int) $row['version']);
    foreach ($pkg['records'] as $i => $r) {
        if ($r['id'] === 'int_work_halal') {
            $pkg['records'][$i]['practical_action'] = 'نص معدّل في الحزمة';
        }
    }
    $res = $e->importWorship($pkg, false, null);
    same(['int_work_halal'], $res['update']);
    $d = $e->row('int_work_halal')['data'];
    same('نص معدّل في الحزمة', $d['practical_action']);
    same('scholar_reviewed', $d['review_state'], 'reviewer decision kept');
    same(3, count($e->history('int_work_halal')), 'import, review save and re-import are three versions');
});

test('dashboard worship library: category filter, previews, combo preview, admin-only import with dry run, bulk on all matches', function () use ($app) {
    $app->editorial->importWorship(worshipPackage(), false, null);
    signIn($app, 'editor', 'editor@example.org');
    $list = dash($app, 'GET', '/admin/e/worship', [], ['category' => 'witr']);
    same(200, $list->status);
    check(strpos($list->body, 'اجعل آخر صلاتك بالليل وترًا') !== false && strpos($list->body, 'سرّ صلاتك') === false, 'category filter');
    $page = dash($app, 'GET', '/admin/e/worship/pm_021_sujud_near')->body;
    check(strpos($page, 'معاينة الإشعار المختصر') !== false && strpos($page, 'المنشور الكامل') !== false && strpos($page, 'صحيح مسلم (482)') !== false, 'previews and sources');
    $combo = dash($app, 'GET', '/admin/e/combo/tpl_fajr_editorial')->body;
    check(strpos($combo, 'حان وقت صلاة الفجر') !== false && strpos($combo, 'الرزاق') !== false, 'combo preview renders the Fajr combination');
    same(403, dash($app, 'GET', '/admin/worship-import')->status, 'editor cannot import');
    same(403, dash($app, 'POST', '/admin/e/worship/bulk', ['bulk' => 'unpublish', 'scope' => 'all'])->status, 'editor cannot unpublish');
    signIn($app, 'admin', 'admin@example.org');
    same(200, dash($app, 'GET', '/admin/worship-import')->status);
    $tmp = tempnam(sys_get_temp_dir(), 'pkg');
    file_put_contents($tmp, (string) file_get_contents(__DIR__ . '/../../content/ar/import_package.json'));
    $req = new Request('POST', '/admin/worship-import', [], [], ['_csrf' => $app->auth->csrfToken(), 'mode' => 'dry'],
        ['package' => ['tmp_name' => $tmp, 'error' => 0, 'size' => filesize($tmp)]], '', '10.0.0.1', true);
    $r = $app->dashboard()->handle($req);
    same(200, $r->status);
    check(strpos($r->body, 'لم يُحفظ شيء') !== false && strpos($r->body, 'دون تغيير: ' . (string) (int) $app->pdo->query('SELECT COUNT(*) FROM editorial_items')->fetchColumn()) !== false, 'dry run against an imported library changes nothing');
    $bad = new Request('POST', '/admin/worship-import', [], [], ['_csrf' => 'wrong', 'mode' => 'apply'], ['package' => ['tmp_name' => $tmp, 'error' => 0, 'size' => filesize($tmp)]], '', '10.0.0.1', true);
    same(403, $app->dashboard()->handle($bad)->status, 'CSRF enforced on import');
    unlink($tmp);
    $confirm = dash($app, 'POST', '/admin/e/worship/bulk', ['bulk' => 'review', 'scope' => 'all', 'f_category' => 'witr', 'f_status' => '', 'f_q' => '', 'f_occasion' => '', 'f_context' => '']);
    same(200, $confirm->status);
    check(substr_count($confirm->body, 'name="ids[]"') === 5, 'all five Witr items selected by the filter');
});

test('the privacy page names no missing file and is public', function () {
    $html = (string) file_get_contents(__DIR__ . '/../data/privacy.html');
    check(strpos($html, 'سياسة خصوصية تطبيق WaZaker') !== false && strpos($html, 'privacy policy') !== false, 'both languages');
    check(strpos($html, '[[') === false, 'no field is left to fill');
});

test('worship additions: only new records are created on a library that already holds the older ones; the long after-prayer text is complete', function () use ($app) {
    $e = $app->editorial;
    $full = worshipPackage();
    $add = json_decode((string) file_get_contents(__DIR__ . '/../../content/ar/import_additions.json'), true);
    $new = array_column($add['records'], 'id');
    $old = ['records' => array_values(array_filter($full['records'], function ($r) use ($new) { return !in_array($r['id'], $new, true); })), 'pools' => [], 'templates' => []] + $full;
    $e->importWorship($old, false, null);
    $dry = $e->importWorship($add, true, null);
    same([], $dry['errors']);
    same([], $dry['update'], 'no older record is touched');
    same(count($new) + count($add['pools']) + count($add['templates']), count($dry['create']));
    same(99, count(array_filter($full['records'], function ($r) { return $r['category'] === 'allah_names'; })), 'ninety-nine names in all');
    $e->importWorship($add, false, null);
    $text = $e->previewCombo($e->row('tpl_after_prayer')['data'], 'fajr', 0)['expanded'];
    foreach (['النيّة: ', 'قال ', 'من أسماء الله: ', '﴿'] as $part) {
        check(strpos($text, $part) !== false, "after-prayer text has «{$part}»");
    }
});

test('dashboard shows the new worship sections and all ninety-nine names', function () use ($app) {
    $app->editorial->importWorship(worshipPackage(), false, null);
    signIn($app, 'editor', 'editor@example.org');
    $all = dash($app, 'GET', '/admin/e/worship')->body;
    foreach (['فوائد الذكر', 'نوايا ما بعد الصلاة'] as $section) {
        check(strpos($all, $section) !== false, "the filter offers «{$section}»");
    }
    foreach (['allah_names' => 99, 'dhikr_benefits' => 73, 'after_prayer_intentions' => 10] as $category => $count) {
        $page = dash($app, 'GET', '/admin/e/worship', [], ['category' => $category]);
        same(200, $page->status);
        check(strpos($page->body, ">{$count} عنصر<") !== false, "{$category} lists {$count} items");
    }
});

// ---- the simple dashboard ------------------------------------------------------------------------

/** What a browser would send for the main form of an editorial page, without the owner touching anything. */
function untouchedForm(string $html): array
{
    $doc = new DOMDocument();
    @$doc->loadHTML('<?xml encoding="UTF-8">' . $html);
    $x = new DOMXPath($doc);
    $pairs = [];
    foreach ($x->query('//form[contains(@class, " ed")]//*[self::input or self::textarea or self::select]') as $el) {
        $name = $el->getAttribute('name');
        $type = $el->getAttribute('type');
        if ($name === '' || ($type === 'checkbox' && !$el->hasAttribute('checked'))) {
            continue;
        }
        if ($el->nodeName === 'select') {
            $opt = $x->query('.//option[@selected]', $el)->item(0) ?? $x->query('.//option', $el)->item(0);
            $value = $opt->getAttribute('value');
        } elseif ($el->nodeName === 'textarea') {
            // The HTML rules drop one leading line break and send every break as CRLF.
            $value = str_replace("\n", "\r\n", (string) preg_replace('/^\n/', '', $el->textContent));
        } else {
            $value = $el->getAttribute('value');
        }
        $pairs[] = rawurlencode($name) . '=' . rawurlencode($value);
    }
    check(count($pairs) < 1000, 'the form fits the 1000 inputs PHP accepts');
    parse_str(implode('&', $pairs), $post);
    return $post;
}

/** Everything a person can read on a page, tooltips and field hints included. */
function visibleText(string $html): string
{
    $html = (string) preg_replace('#<(script|style)\b.*?</\1>#su', ' ', $html);
    preg_match_all('/\b(?:title|placeholder|aria-label|alt)="([^"]*)"/u', $html, $m);
    return html_entity_decode(strip_tags((string) preg_replace('/</', ' <', $html)) . ' ' . implode(' ', $m[1]), ENT_QUOTES, 'UTF-8');
}

test('saving an editorial item without a change keeps its data identical, hidden keys and types included', function () use ($app) {
    $e = $app->editorial;
    $e->importWorship(worshipPackage(), false, null);
    signIn($app);
    // One item of every distinct shape (keys of extra and of the sources), and every pool and combination.
    $ids = [];
    foreach ($app->pdo->query("SELECT item_id, kind, data FROM editorial_items ORDER BY item_id")->fetchAll() as $r) {
        $d = json_decode($r['data'], true);
        $shape = $r['kind'] === 'worship' ? json_encode([array_keys($d['extra']), array_map(function ($s) { return array_map('gettype', $s); }, $d['sources'])]) : $r['item_id'];
        $ids[$shape] = $ids[$shape] ?? [$r['kind'], $r['item_id']];
    }
    check(count($ids) > 60, 'enough shapes covered');
    foreach ($ids as [$kind, $id]) {
        $before = $app->pdo->query("SELECT data, version FROM editorial_items WHERE item_id = '$id'")->fetch();
        $post = untouchedForm(dash($app, 'GET', "/admin/e/$kind/$id")->body);
        same(303, dash($app, 'POST', "/admin/e/$kind/$id", ['action' => 'save'] + $post)->status, "$id saves");
        same($before, $app->pdo->query("SELECT data, version FROM editorial_items WHERE item_id = '$id'")->fetch(), "$id unchanged");
    }
});

test('editing one source, name field, slot or link changes only that and keeps the keys the form does not show', function () use ($app) {
    $e = $app->editorial;
    $e->importWorship(worshipPackage(), false, null);
    signIn($app);
    $id = 'pm_021_sujud_near';
    $old = $e->row($id)['data'];
    $page = dash($app, 'GET', "/admin/e/worship/$id")->body;
    check(strpos($page, 'number_confirmed') === false && strpos($page, '"citation"') === false, 'no raw structure on the page');
    $post = untouchedForm($page);
    $post['sources'][0]['grade'] = 'درجة معدلة';
    dash($app, 'POST', "/admin/e/worship/$id", ['action' => 'save'] + $post);
    $want = $old;
    $want['sources'][0]['grade'] = 'درجة معدلة';
    same($want, $e->row($id)['data'], 'only the grade moved');

    $post = untouchedForm(dash($app, 'GET', "/admin/e/worship/$id")->body);
    $post['sources']['new'] = ['type' => 'hadith', 'citation' => 'صحيح مسلم (482)', 'text' => '', 'grade' => '', 'url' => ''];
    dash($app, 'POST', "/admin/e/worship/$id", ['action' => 'save'] + $post);
    $added = $e->row($id)['data']['sources'];
    same(['type' => 'hadith', 'citation' => 'صحيح مسلم (482)', 'collection' => 'صحيح مسلم', 'number' => 482], end($added), 'new source');
    $post = untouchedForm(dash($app, 'GET', "/admin/e/worship/$id")->body);
    $post['sources'][count($added) - 1]['remove'] = '1';
    dash($app, 'POST', "/admin/e/worship/$id", ['action' => 'save'] + $post);
    same($want, $e->row($id)['data'], 'and removed again');

    $name = $e->row('name_razzaq')['data'];
    $post = untouchedForm(dash($app, 'GET', '/admin/e/worship/name_razzaq')->body);
    $post['extra']['meaning_short'] = 'معنى معدل';
    dash($app, 'POST', '/admin/e/worship/name_razzaq', ['action' => 'save'] + $post);
    $name['extra']['meaning_short'] = 'معنى معدل';
    same($name, $e->row('name_razzaq')['data'], 'only the meaning moved');

    // A request that does not carry the structured fields never empties them.
    $row = $e->row('name_razzaq');
    dash($app, 'POST', '/admin/e/worship/name_razzaq', ['action' => 'save', '_version' => (string) $row['version'], 'title' => 'عنوان آخر'] + array_diff_key($row['data'], ['sources' => 1, 'extra' => 1, 'related_items' => 1]));
    same($row['data']['sources'], $e->row('name_razzaq')['data']['sources'], 'sources kept');

    $combo = $e->row('tpl_fajr_editorial')['data'];
    $page = dash($app, 'GET', '/admin/e/combo/tpl_fajr_editorial')->body;
    check(strpos($page, '[اسم الصلاة]') !== false && strpos($page, '{prayer}') === false, 'placeholders in Arabic');
    $post = untouchedForm($page);
    $post['title'] = 'حان الآن وقت [اسم الصلاة]';
    dash($app, 'POST', '/admin/e/combo/tpl_fajr_editorial', ['action' => 'save'] + $post);
    $combo['title'] = 'حان الآن وقت {prayer}';
    same($combo, $e->row('tpl_fajr_editorial')['data'], 'placeholder converted back');

    $pool = $e->row('pool_prayer_meanings')['data']['members'];
    $post = untouchedForm(dash($app, 'GET', '/admin/e/pool/pool_prayer_meanings')->body);
    $post['members'] = array_merge(['name_razzaq'], array_reverse(array_slice($pool, 1)));
    dash($app, 'POST', '/admin/e/pool/pool_prayer_meanings', ['action' => 'save'] + $post);
    same(array_merge(array_slice($pool, 1), ['name_razzaq']), $e->row('pool_prayer_meanings')['data']['members'], 'rotation order kept, new member last');
});

test('the schedule field is Cairo time in winter and in summer; the API still reads a bare time as UTC', function () use ($app) {
    makeEditor($app);
    seedTopic($app->content);
    signIn($app, 'editor', 'editor@example.org');
    $id = $app->content->createPost(postInput(), null);
    $year = (int) gmdate('Y') + 1;
    $pending = function () use ($app) { return $app->pdo->query("SELECT publish_at FROM scheduled_publications WHERE status = 'pending'")->fetchAll(PDO::FETCH_COLUMN); };
    foreach (["$year-01-15" => '19:00:00', "$year-07-15" => '18:00:00'] as $day => $utc) {
        same(303, dash($app, 'POST', "/admin/posts/$id/schedule", ['publish_at' => $day . 'T21:00'])->status);
        same(["$day $utc"], $pending(), '9 PM in Cairo, and the new time replaces the old one');
        check(strpos(dash($app, 'GET', "/admin/posts/$id")->body, '٩:٠٠ م') !== false, 'shown as 9 PM');
    }
    same("$year-01-15 21:00:00", Wadhakkir\Validation::optionalDate("$year-01-15T21:00", 'x'), 'API unchanged');
    same(422, dash($app, 'POST', "/admin/posts/$id/schedule", ['publish_at' => ''])->status);
    same(422, dash($app, 'POST', "/admin/posts/$id/schedule", ['publish_at' => 'tomorrow'])->status);
    same(303, dash($app, 'POST', "/admin/posts/$id/unschedule")->status);
    same([], $pending(), 'cancelled');
    // When the time comes, the next request of any phone publishes it, exactly once.
    dash($app, 'POST', "/admin/posts/$id/schedule", ['publish_at' => "$year-01-15T21:00"]);
    same(0, $app->content->runScheduledOnce(), 'not due');
    $app->pdo->exec("UPDATE scheduled_publications SET publish_at = '2026-01-01 00:00:00' WHERE status = 'pending'");
    same(1, $app->content->runScheduledOnce());
    same(0, $app->content->runScheduledOnce());
    same('PUBLISHED', $app->content->postRow($id)['status']);
});

test('times read as Cairo time in plain Arabic', function () {
    $now = strtotime('2026-12-24 20:00:00 UTC');
    same('اليوم ٩:٤٥ م', Wadhakkir\CairoTime::show('2026-12-24 19:45:00', $now));
    same('أمس ٩:٤٥ م', Wadhakkir\CairoTime::show('2026-12-23T19:45:00Z', $now));
    same('غدًا ١٢:٠٥ ص', Wadhakkir\CairoTime::show('2026-12-24 22:05:00', $now), 'the day changes at midnight in Cairo');
    same('الأحد ٢٠ ديسمبر، ٧:٠٠ ص', Wadhakkir\CairoTime::show('2026-12-20 05:00:00', $now));
    same('الأربعاء ١٥ يوليو، ٧:٠٠ ص', Wadhakkir\CairoTime::show('2026-07-15 04:00:00', $now), 'summer time');
    same('السبت ٢٠ ديسمبر ٢٠٢٥، ٧:٠٠ ص', Wadhakkir\CairoTime::show('2025-12-20 05:00:00', $now), 'another year');
    same('—', Wadhakkir\CairoTime::show(null));
});

test('the menu holds the lines, the names and the intentions, the pages the app never reads are off it, and an editor still cannot publish', function () use ($app) {
    $app->editorial->importWorship(worshipPackage(), false, null);
    signIn($app);
    $home = dash($app, 'GET', '/admin/home')->body;
    $menu = function (string $body): array {
        preg_match('#<nav aria-label="القائمة">(.*?)</nav>#su', $body, $m);
        preg_match_all('#<a href="([^"]+)">([^<]+)</a>#u', $m[1], $a);
        return array_combine($a[1], $a[2]);
    };
    same(['/admin/home' => 'الرئيسية', '/admin/lines' => 'سطور الإشعارات', '/admin/names' => 'أسماء الله الحسنى', '/admin/intentions' => 'النوايا', '/admin/posts' => 'المنشورات',
        '/admin/slots' => 'منشور الصباح والمساء', '/admin/hadith' => 'الأحاديث', '/admin/more' => 'المزيد'], $menu($home));
    $more = dash($app, 'GET', '/admin/more')->body;
    foreach (['template', 'intention', 'name', 'benefit'] as $kind) {
        check(strpos($home . $more, "/admin/e/$kind") === false, "$kind is not linked");
        same(in_array($kind, ['intention', 'name'], true) ? 303 : 200, dash($app, 'GET', "/admin/e/$kind")->status, "$kind still opens, or leads to its one page");
    }
    foreach (['topics', 'media', 'archived', 'e/worship', 'users', 'audit'] as $p) {
        check(strpos($more, "href=\"/admin/$p\"") !== false, "$p on the More page");
    }
    check(strpos($home, 'اكتب منشورًا جديدًا') !== false && strpos($home, 'ماذا يصل للناس اليوم؟') !== false, 'home');
    signIn($app, 'editor', 'editor@example.org');
    check(!isset($menu(dash($app, 'GET', '/admin/more')->body)['/admin/slots']), 'an editor is not sent to a page that refuses him');
    same(403, dash($app, 'POST', '/admin/slots', ['context' => '07:00'])->status);
    same(403, dash($app, 'POST', '/admin/e/worship/pm_021_sujud_near/publish')->status, 'editor cannot publish');
    same('DRAFT', $app->editorial->row('pm_021_sujud_near')['status']);
});

test('morning and evening cards: ticking, unticking, a stale page and an ineligible post', function () use ($app) {
    $c = $app->content;
    seedTopic($c);
    signIn($app);
    $a = newPublished($c, ['title' => 'الأول']);
    $b = newPublished($c, ['title' => 'الثاني']);
    $slots = function () use ($c) { return array_map(function ($s) { return [$s['context'], $s['posts']]; }, $c->worship()->snapshot()['slots']); };
    $page = dash($app, 'GET', '/admin/slots')->body;
    check(strpos($page, '٧ صباحًا') !== false && strpos($page, '٩ مساءً') !== false && substr_count($page, 'فيختار التطبيق منشورًا بنفسه') === 2, 'two cards that explain the empty choice');
    $seen = $c->worship()->slotStamp('07:00');
    same(303, dash($app, 'POST', '/admin/slots', ['context' => '07:00', 'posts' => [$a, $b], 'seen' => $seen])->status);
    same([['07:00', [$a, $b]]], $slots());
    same(422, dash($app, 'POST', '/admin/slots', ['context' => '07:00', 'posts' => [$a], 'seen' => $seen])->status, 'stale page refused');
    // A second row of the same time, as the old page could create, is folded into the card.
    $c->worship()->save('slots', ['context' => '07:00', 'posts' => [$b], 'enabled' => '1'], null);
    same(303, dash($app, 'POST', '/admin/slots', ['context' => '07:00', 'posts' => [$a], 'seen' => $c->worship()->slotStamp('07:00')])->status);
    same([['07:00', [$a]]], $slots());
    check(strpos(dash($app, 'GET', '/admin/home')->body, 'منشور «الأول»') !== false, 'home names the chosen post');
    same(303, dash($app, 'POST', '/admin/slots', ['context' => '07:00', 'seen' => $c->worship()->slotStamp('07:00')])->status);
    same([], $slots(), 'nothing ticked: the app chooses');
    same(422, dash($app, 'POST', '/admin/slots', ['context' => '21:00', 'posts' => ['nope'], 'seen' => $c->worship()->slotStamp('21:00')])->status);
    same(422, dash($app, 'POST', '/admin/slots', ['context' => '10:00', 'posts' => [$a], 'seen' => $c->worship()->slotStamp('10:00')])->status);
});

test('no dashboard page shows technical words, codes or raw times', function () use ($app) {
    $c = $app->content;
    $e = $app->editorial;
    seedTopic($c);
    $app->editorial->importBundled(bundled());
    $e->importWorship(worshipPackage(), false, null);
    $uid = signIn($app);
    $pid = newPublished($c, ['title' => 'منشور']);
    $c->repost($pid, $uid);
    $c->schedule($pid, gmdate('Y-m-d H:i:s', time() + 3600), false, $uid);
    $gone = newPublished($c, ['title' => 'محذوف']);
    $app->lifecycle->deletePost($gone, $uid);
    $hid = $c->saveHadith(null, ['collection' => 'صحيح مسلم', 'number_text' => '482', 'text' => 'نص للاختبار'], $uid);
    $row = $e->row('tpl_fajr_editorial');
    $e->save('tpl_fajr_editorial', ['weight' => 2, 'slots' => array_reverse(array_slice($row['data']['slots'], 0, 1, true), true) + $row['data']['slots']] + $row['data'], $uid, (int) $row['version']);
    $paths = ['/admin/home', '/admin/posts', '/admin/more', '/admin/slots', '/admin/hadith', '/admin/hadith/new', "/admin/hadith/$hid", '/admin/topics', '/admin/topics/new', '/admin/topics/death_hereafter',
        '/admin/topics/death_hereafter/edit', '/admin/topics/death_hereafter/delete', '/admin/posts/new', "/admin/posts/$pid", "/admin/posts/$pid/history", "/admin/posts/$pid/delete", "/admin/posts/$pid/preview",
        '/admin/media', '/admin/archived', '/admin/deleted', '/admin/names', '/admin/intentions', '/admin/bulk', '/admin/lines', '/admin/lines/check', '/admin/lines/new', '/admin/lines/new?type=qawl', '/admin/lines/21', '/admin/lines/193', '/admin/lines/390', '/admin/lines/266', '/admin/lines/search?q=الرزاق', '/admin/tasks', '/admin/users', '/admin/audit', '/admin/worship-import',
        '/admin/e/worship', '/admin/e/worship/pm_021_sujud_near', '/admin/e/worship/name_razzaq', '/admin/e/worship/new', '/admin/e/combo', '/admin/e/combo/new', '/admin/e/combo/tpl_fajr_editorial',
        '/admin/e/combo/tpl_fajr_editorial/history', '/admin/e/pool', '/admin/e/pool/pool_prayer_meanings', '/admin/e/template', '/admin/e/template/new', '/admin/e/intention/new', '/admin/e/name/new', '/admin/e/benefit/new', '/admin/nothing-here'];
    $found = [];
    foreach ($paths as $path) {
        parse_str((string) parse_url($path, PHP_URL_QUERY), $query);
        $r = dash($app, 'GET', (string) strtok($path, '?'), [], $query);
        same($path === '/admin/nothing-here' ? 404 : 200, $r->status, $path);
        $text = visibleText($r->body);
        foreach (['/\b(JSON|UTC|FCM|PHP|API)\b/i', '/(?<!\p{L})(ال)?(معر[ّ]?ف|حدث|كيان)(?!\p{L})/u', '/مراجعة رقم|رقم المراجعة|قاعدة البيانات/u',
            '/\{[a-z_]+\}/', '/\b[0-9a-f]{8}-[0-9a-f]{4}-/', '/\b(tpl|pool|name|int|pm)_[a-z]/', '/\d{4}-\d{2}-\d{2} \d{2}:\d{2}/', '/\b(PUBLISHED|DRAFT|ARCHIVED)\b/'] as $bad) {
            if (preg_match($bad, $text, $m)) {
                $found[] = "$path shows «{$m[0]}»";
            }
        }
        if ($r->status === 200) {
            check(strpos($r->body, '<script nonce="') !== false && substr_count($r->body, '<script') === 1, "$path runs only the script with the nonce");
        }
    }
    same([], $found, 'technical words');
});

// ---- the notification lines ----------------------------------------------------------------------

function withLines(App $app, string $role = 'admin'): Wadhakkir\LineBook
{
    // The import takes seconds and always gives the same rows: the first test keeps a copy for the others.
    static $kept = null;
    if ($kept !== null) {
        $app->pdo->beginTransaction();
        foreach ($kept as $t => $rows) {
            foreach (array_chunk($rows, 50) as $some) {
                $cols = array_keys($some[0]);
                $one = '(' . implode(',', array_fill(0, count($cols), '?')) . ')';
                $app->pdo->prepare("INSERT INTO $t (`" . implode('`,`', $cols) . '`) VALUES ' . implode(',', array_fill(0, count($some), $one)))->execute(array_merge(...array_map('array_values', $some)));
            }
        }
        $app->pdo->commit();
    } else {
        $empty = (int) $app->pdo->query('SELECT COUNT(*) FROM editorial_items')->fetchColumn() === 0;
        $app->editorial->importWorship(worshipPackage(), false, null);
        foreach ($empty ? ['editorial_items', 'editorial_versions', 'editorial_links'] : [] as $t) {
            $kept[$t] = $app->pdo->query("SELECT * FROM $t")->fetchAll();
        }
    }
    signIn($app, $role, $role . '@example.org');
    return $app->lines;
}

function lineOf(App $app, string $id): array
{
    $app->lines = new Wadhakkir\LineBook($app->pdo, $app->editorial, $app->content);
    return $app->lines->all()[$id];
}

/** What a browser sends for the form of a line that nobody touched. */
function lineForm(App $app, int $no): array
{
    $page = dash($app, 'GET', "/admin/lines/$no");
    same(200, $page->status, "line $no");
    $doc = new DOMDocument();
    @$doc->loadHTML('<?xml encoding="UTF-8">' . $page->body);
    $x = new DOMXPath($doc);
    $pairs = [];
    foreach ($x->query('//form[@data-lineform]//*[self::input or self::textarea or self::select]') as $el) {
        $name = $el->getAttribute('name');
        if ($name === '' || (in_array($el->getAttribute('type'), ['checkbox', 'radio'], true) && !$el->hasAttribute('checked'))) {
            continue;
        }
        $value = $el->nodeName === 'textarea' ? (string) preg_replace('/^\n/', '', $el->textContent) : $el->getAttribute('value');
        if ($el->nodeName === 'select') {
            $on = $x->query('.//option[@selected]', $el)->item(0) ?? $x->query('.//option', $el)->item(0);
            $value = $on->getAttribute('value');
        }
        $pairs[] = urlencode($name) . '=' . urlencode($value);
    }
    parse_str(implode('&', $pairs), $form);
    return $form;
}

/** One press of «أوافق» with all three checks, by an account of this role. */
function approveAs(App $app, string $role, string $type, string $id): array
{
    static $n = 0;
    $uid = makeEditor($app, $role . ++$n . '@example.org', 'correct horse battery', $role);
    $app->texts->forget();
    $r = $app->approvals->approve($type, $id, $app->texts->get($type, $id)['fingerprint'], ['read', 'source', 'wording'], $uid);
    $app->lines = new Wadhakkir\LineBook($app->pdo, $app->editorial, $app->content);
    return $r;
}

function phoneLines(App $app): array
{
    $r = api($app, 'GET', '/api/v1/lines');
    same(200, $r->status);
    return decode($r);
}

test('lines: the server holds exactly the lines and the Quran text of the app, and the new tables only add', function () {
    $root = __DIR__ . '/../..';
    same(hash_file('sha256', "$root/app/src/main/assets/worship/library.json"), hash_file('sha256', "$root/backend/data/lines_bundled.json"), 'the lines');
    // Since 1.1.0 the app draws the King Fahd Complex's own text; the server keeps the older one for the notification lines, which
    // phones draw in their own font. The two spell differently, but every ayah has the same consonants.
    $phone = json_decode((string) file_get_contents("$root/app/src/main/assets/quran/quran_hafs20.json"), true);
    $letters = function (string $t): string { return (string) preg_replace('/[^\x{0628}\x{062A}-\x{063A}\x{0641}-\x{0647}]/u', '', str_replace('ة', 'ه', $t)); };
    $compared = 0;
    for ($s = 1; $s <= 114; $s++) {
        foreach ($phone[(string) $s] as $i => $ayah) {
            same($letters(Wadhakkir\QuranText::ayah($s, $i + 1)), $letters($ayah), "$s:" . ($i + 1));
            $compared++;
        }
    }
    same(6236, $compared, 'the whole Quran');
    same(hash_file('sha256', "$root/app/src/main/assets/quran/surahs.json"), hash_file('sha256', "$root/backend/data/quran_surahs.json"), 'the names of the surahs');
    check(!preg_match('/\b(DROP|DELETE|TRUNCATE|ALTER|UPDATE)\b/i', (string) preg_replace('/^--.*$|--.*$/m', '', (string) file_get_contents("$root/backend/migrations/008_notification_lines.sql"))), 'additive migration');
    same(1, preg_match('/^﴿\S+ \S+﴾ \[الناس: ٢\]$/u', Wadhakkir\QuranText::line(114, 2)));
    check(strpos(Wadhakkir\QuranText::ayah(112, 1), 'بِسْمِ') === false, 'no basmala inside the first ayah');
    throws(ValidationError::class, function () { Wadhakkir\QuranText::line(114, 7); }, 'no such ayah');
});

test('lines: every name and every intention that reaches the phones is on its page, and nothing else hides', function () use ($app) {
    $book = withLines($app);
    $names = dash($app, 'GET', '/admin/names')->body;
    $intentions = dash($app, 'GET', '/admin/intentions')->body;
    $count = [0, 0];
    foreach (Wadhakkir\LineBook::bundled() as $item) {
        $no = $item['extra']['line']['no'];
        if ($item['category'] === 'allah_names') {
            $count[0]++;
            check(strpos($names, 'href="/admin/lines/' . $no . '"') !== false && strpos($names, $item['title']) !== false, 'missing name ' . $item['title']);
        } elseif (in_array($item['category'], Wadhakkir\LineBook::INTENTION_CATEGORIES, true)) {
            $count[1]++;
            check(strpos($intentions, 'href="/admin/lines/' . $no . '"') !== false && strpos($intentions, htmlspecialchars($item['extra']['line']['text'])) !== false, 'missing intention ' . $no);
        }
    }
    same([99, 69], $count);
    same([99, 69], [count($book->names()), count($book->intentions())]);
    $page = dash($app, 'GET', '/admin/lines/21')->body;
    foreach (['معنى الاسم', 'آية الاسم', 'سطره في الصلاة', 'سطره في الحياة اليومية', 'كلام العلماء عنه', $book->byNumber(21)['work']['extra']['line']['name']['ayah']] as $part) {
        check(strpos($page, $part) !== false, "the form of a name has «{$part}»");
    }
});

test('lines: the texts of the two old pages come into the new ones and none is lost', function () use ($app) {
    $book = withLines($app);
    $app->editorial->importBundled(bundled());
    $before = (int) $app->pdo->query("SELECT COUNT(*) FROM editorial_items WHERE kind IN ('name', 'intention')")->fetchColumn();
    $book->adoptOldPages(null);
    same([], $book->adoptOldPages(null), 'once');
    same($before, (int) $app->pdo->query("SELECT COUNT(*) FROM editorial_items WHERE kind IN ('name', 'intention')")->fetchColumn(), 'the old rows stay');
    $page = dash($app, 'GET', '/admin/intentions')->body;
    foreach (bundled() as $old) {
        if ($old['kind'] === 'intention') {
            check(strpos($page, htmlspecialchars($old['data']['text'])) !== false, 'lost: ' . $old['data']['text']);
        } elseif ($old['kind'] === 'name') {
            check((int) $app->pdo->query("SELECT COUNT(*) FROM editorial_items WHERE item_id LIKE 'name\\_%' AND kind = 'worship' AND data LIKE " . $app->pdo->quote('%' . $old['data']['meaning'] . '%'))->fetchColumn() === 1, 'lost meaning of ' . $old['data']['name']);
        }
    }
    $sent = phoneLines($app);
    same([[], [], []], [$sent['items'], $sent['off'], $sent['on']], 'the phones see no change');
});

test('lines: a form saved without a change changes nothing, for every type of line', function () use ($app) {
    withLines($app);
    foreach (['int_prayer_shukr', 'pb_001_river', 'pa_001_istighfar_salam', 'name_razzaq', 'name_asma_079', 'name_asma_098', 'db_farah', 'sp_003_fajr_world', 'np_012_quran_night', 'pm_015_malik', 'am_morning_mulk'] as $id) {
        $no = lineOf($app, $id)['no'];
        same(303, dash($app, 'POST', "/admin/lines/$no", ['action' => 'draft'] + lineForm($app, $no))->status, $id);
        $l = lineOf($app, $id);
        foreach ($l['live'] as $k => $v) {
            same($v, $l['work'][$k], "$id $k");
        }
    }
    $sent = phoneLines($app);
    same([[], [], []], [$sent['items'], $sent['off'], $sent['on']]);
});

test('lines: an edit, a line switched off and a new order reach the phones; the app reads the same answer', function () use ($app) {
    withLines($app);
    $no = lineOf($app, 'int_prayer_shukr')['no'];
    $r = dash($app, 'POST', "/admin/lines/$no", ['text' => 'انوِ بصلاتك شكر الله على نعمة واحدة تذكرها الآن.', 'action' => 'draft'] + lineForm($app, $no));
    check(strpos($r->headers['Location'], 'saved=draft') !== false);
    same([], phoneLines($app)['items'], 'a draft stays here');
    $r = dash($app, 'POST', "/admin/lines/$no", ['action' => 'publish'] + lineForm($app, $no));
    check(strpos($r->headers['Location'], 'saved=published') !== false, 'the owner publishes an intention himself');
    $river = lineOf($app, 'pb_001_river')['no'];
    same(303, dash($app, 'POST', "/admin/lines/$river/off", ['m' => 'at', 'p' => 'fajr'])->status);
    same(303, dash($app, 'POST', '/admin/lines/order', ['scope' => 'after:isha', 'sections' => ['name', 'niyyah', 'faidah', 'qawl', 'moment'], 'open' => ['name', 'niyyah', 'faidah', 'moment']])->status);
    $sent = phoneLines($app);
    same(['int_prayer_shukr'], array_column($sent['items'], 'id'));
    same('انوِ بصلاتك شكر الله على نعمة واحدة تذكرها الآن.', $sent['items'][0]['extra']['line']['text']);
    same($no, $sent['items'][0]['extra']['line']['no'], 'the number stays');
    same(['pb_001_river'], $sent['off']);
    same(['after:isha' => ['name', 'niyyah', 'faidah', 'moment']], $sent['layout']);
    $file = __DIR__ . '/fixtures/lines_payload.json';
    if (getenv('WADHAKKIR_WRITE_FIXTURES')) {
        file_put_contents($file, json_encode($sent, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_PRETTY_PRINT) . "\n");
    }
    same(json_decode((string) file_get_contents($file), true), $sent, 'the answer that the app\'s own test reads');
    $etag = api($app, 'GET', '/api/v1/lines')->headers['ETag'];
    same(304, api($app, 'GET', '/api/v1/lines', [], ['if-none-match' => $etag])->status);
    same(303, dash($app, 'POST', "/admin/lines/$river/on")->status);
    same([], phoneLines($app)['off'], 'and back on');
    $history = $app->editorial->history('pb_001_river');
    same(['on', 'off', 'import'], array_map(function ($v) { return $v['action']; }, array_merge(array_slice($history, 0, 2), [['action' => 'import']])));
    same('محرر', $history[0]['editor'], 'who did it');
    check(strpos(dash($app, 'GET', "/admin/lines/$river")->body, 'إيقاف السطر') !== false, 'and it is written on the page');
});

test('lines: any line can be switched off at once, also an ayah and a hadith, and only by the admin', function () use ($app) {
    withLines($app);
    foreach (['name_rahman', 'pa_001_istighfar_salam', 'db_farah', 'int_daily_sleep', 'sp_006_dhuhr_four'] as $id) {
        same(303, dash($app, 'POST', '/admin/lines/' . lineOf($app, $id)['no'] . '/off')->status);
        check(in_array($id, phoneLines($app)['off'], true), $id);
        foreach (['before', 'at', 'after', 'morning', 'evening'] as $m) {
            check(!in_array($id, array_column(array_merge(...array_map(function ($s) use ($app, $m) { return $app->lines->candidates($s, $m, in_array($m, ['morning', 'evening'], true) ? '' : 'dhuhr'); }, array_keys(Wadhakkir\LineBook::SECTIONS))), 'id'), true), "$id is offered nowhere");
        }
    }
    same(422, dash($app, 'POST', '/admin/lines/' . lineOf($app, 'name_asma_085')['no'] . '/on')->status, 'a name without its ayah cannot be switched on');
    signIn($app, 'editor', 'writer@example.org');
    same(403, dash($app, 'POST', '/admin/lines/12/off')->status);
    same(403, dash($app, 'POST', '/admin/lines/12', ['action' => 'publish'])->status);
    same(403, dash($app, 'POST', '/admin/lines/order', ['scope' => 'all'])->status);
    same(200, dash($app, 'GET', '/admin/lines')->status, 'an editor may look and save drafts');
});

test('lines: a hadith, an ayah or a scholar\'s words wait for a named review; their times do not', function () use ($app) {
    withLines($app);
    $no = lineOf($app, 'pb_003_best_deed')['no'];
    $edit = ['text' => 'أحب الأعمال إلى الله الصلاة في أول وقتها.', 'action' => 'publish'];
    $r = dash($app, 'POST', "/admin/lines/$no", $edit + lineForm($app, $no));
    check(strpos($r->headers['Location'], 'saved=draft') !== false, 'saved, not published');
    same([], phoneLines($app)['items']);
    check(strpos(dash($app, 'GET', "/admin/lines/$no")->body, 'لا تُنشر قبل مراجعة شرعية') !== false, 'and the page says why');
    same('', $app->editorial->row('pb_003_best_deed')['data']['reviewer'], 'no reviewer is ever filled in');
    dash($app, 'POST', "/admin/lines/$no", ['reviewer' => 'اسم مكتوب باليد', 'reviewed_at' => '2026-12-25', 'action' => 'publish'] + lineForm($app, $no));
    same([], phoneLines($app)['items'], 'a name typed into a form is not a review');
    approveAs($app, 'scholar', 'line', 'pb_003_best_deed');
    same(['pb_003_best_deed'], array_column(phoneLines($app)['items'], 'id'), 'with the approval of the reviewer it goes out');
    dash($app, 'POST', "/admin/lines/$no", ['text' => 'نص آخر بعد المراجعة.', 'action' => 'publish'] + lineForm($app, $no));
    same('أحب الأعمال إلى الله الصلاة في أول وقتها.', phoneLines($app)['items'][0]['extra']['line']['text'], 'a review does not cover a later text');
    // Only the prayers of a hadith line change: its text is the one the phones already have.
    $no = lineOf($app, 'pb_012_sujud')['no'];
    dash($app, 'POST', "/admin/lines/$no", ['prayers' => ['asr'], 'action' => 'publish'] + lineForm($app, $no));
    $sent = array_column(phoneLines($app)['items'], null, 'id');
    same(['asr'], $sent['pb_012_sujud']['extra']['line']['prayers']);
    check(!in_array('pb_012_sujud', array_column(decode(api($app, 'GET', '/api/v1/catalog/worship'))['items'], 'id'), true), 'phones on 1.0.1 still get reviewed texts only');
    // Words that look like an ayah or a quotation are not plain advice, whatever the form says.
    $no = lineOf($app, 'int_work_halal')['no'];
    dash($app, 'POST', "/admin/lines/$no", ['text' => 'قال رسول الله: اعملوا', 'action' => 'publish'] + lineForm($app, $no));
    check(!isset(array_column(phoneLines($app)['items'], null, 'id')['int_work_halal']), 'a narration cannot go out as an intention');
});

test('lines: an ayah is chosen by surah and number and never typed; a name keeps its ayah', function () use ($app) {
    withLines($app);
    $no = lineOf($app, 'name_asma_094')['no'];
    same(422, dash($app, 'POST', "/admin/lines/$no", ['prayer' => '﴿مَلِكِ﴾'] + lineForm($app, $no))->status, 'a typed ayah is refused');
    dash($app, 'POST', "/admin/lines/$no", ['surah' => '114', 'ayah' => '٢', 'from' => '0', 'to' => '0', 'action' => 'draft'] + lineForm($app, $no));
    $l = lineOf($app, 'name_asma_094');
    same('﴿' . Wadhakkir\QuranText::ayah(114, 2) . '﴾ [الناس: ٢]', $l['work']['extra']['line']['name']['ayah'], 'letter for letter the text of the app');
    check(strpos(Wadhakkir\LineBook::text($l['work']['extra']['line']), $l['work']['extra']['line']['text'] . "\n﴿") === 0, 'the name, then its ayah');
    same(422, dash($app, 'POST', "/admin/lines/$no", ['surah' => '114', 'ayah' => '9', 'from' => '0', 'to' => '0'] + lineForm($app, $no))->status);
    same(['parts', 'end'], array_keys(decode(dash($app, 'GET', '/admin/lines/ayah', [], ['surah' => '2', 'ayah' => '255']))));
});

test('lines: a new quote needs its speaker, book, page, subject and link; a new hadith its book and number', function () use ($app) {
    withLines($app);
    $quote = ['type' => 'qawl', 'quote' => 'قول للاختبار', 'by' => 'ابن القيم', 'about' => 'الصبر', 'book' => '', 'page' => '', 'moments' => ['after'], 'links' => [], 'action' => 'publish'];
    $r = dash($app, 'POST', '/admin/lines/new', $quote);
    check((bool) preg_match('#/admin/lines/(1001)\?.*saved=draft&wait=1#', $r->headers['Location'], $m), 'numbers of new lines start at 1001');
    $page = dash($app, 'GET', '/admin/lines/1001')->body;
    foreach (['اكتب اسم الكتاب.', 'اكتب رقم الصفحة.', 'اختر ما يرتبط به القول'] as $need) {
        check(strpos($page, $need) !== false, $need);
    }
    dash($app, 'POST', '/admin/lines/1001', ['book' => 'كتاب', 'page' => '5', 'links' => ['name_razzaq'], 'action' => 'publish'] + lineForm($app, 1001));
    same([], phoneLines($app)['items'], 'the words of a scholar wait for the reviewer');
    approveAs($app, 'scholar', 'line', array_column($app->lines->all(), 'id', 'no')[1001]);
    $sent = phoneLines($app)['items'][0]['extra']['line'];
    same('قال ابن القيم عن الصبر: «قول للاختبار»', $sent['text']);
    same(['by' => 'ابن القيم', 'book' => 'كتاب', 'page' => '5', 'about' => 'الصبر', 'links' => ['name_razzaq']], $sent['quote']);
    $r = dash($app, 'POST', '/admin/lines/new', ['type' => 'faidah', 'origin' => 'hadith', 'text' => 'فائدة من حديث', 'moments' => ['at'], 'reviewer' => 'مراجع', 'reviewed_at' => '2026-12-25', 'action' => 'publish']);
    check(strpos($r->headers['Location'], '/1002?') !== false && strpos($r->headers['Location'], 'saved=draft') !== false);
    check(strpos(dash($app, 'GET', '/admin/lines/1002')->body, 'اكتب كتاب الحديث ورقمه.') !== false);
    $r = dash($app, 'POST', '/admin/lines/new', ['type' => 'niyyah', 'origin' => 'own', 'text' => 'انوِ الخير في كل عمل.', 'moments' => ['morning'], 'action' => 'publish']);
    check(strpos($r->headers['Location'], 'saved=published') !== false, 'a new intention goes out');
    check(in_array(1003, array_map(function ($i) { return $i['extra']['line']['no']; }, phoneLines($app)['items']), true));
    $long = dash($app, 'POST', '/admin/lines/new', ['type' => 'niyyah', 'origin' => 'own', 'text' => 'انوِ ' . str_repeat('الخير ', 32), 'moments' => ['morning'], 'action' => 'publish']);
    check(strpos($long->headers['Location'], 'saved=draft') !== false, 'a line too long is not published');
});

test('lines: going back to an earlier text, with who changed it and when; nothing is deleted', function () use ($app) {
    withLines($app);
    $id = 'int_prayer_heart';
    $old = lineOf($app, $id);
    $no = $old['no'];
    dash($app, 'POST', "/admin/lines/$no", ['text' => 'انوِ نصًا آخر.', 'action' => 'publish'] + lineForm($app, $no));
    same(1, count(phoneLines($app)['items']));
    $history = $app->editorial->history($id);
    $first = (int) end($history)['id'];
    $page = dash($app, 'GET', "/admin/lines/$no")->body;
    check(strpos($page, 'رجوع إلى هذا النص') !== false && strpos($page, 'محرر') !== false && strpos($page, htmlspecialchars($old['live']['extra']['line']['text'])) !== false, 'the page lists the earlier text');
    $r = dash($app, 'POST', "/admin/lines/$no/back", ['version_id' => $first]);
    check(strpos($r->headers['Location'], 'saved=back') !== false);
    same([], phoneLines($app)['items'], 'the phones are back to their own text');
    check(count($app->editorial->history($id)) > count($history), 'every step is kept');
    $body = dash($app, 'GET', "/admin/lines/$no")->body;
    check(strpos($body, '/delete') === false && strpos($body, 'لا يُحذف شيء من هنا أبدًا') !== false, 'no delete button on a line');
});

test('lines: a few words find the line, with or without marks and hamza, and so does its number', function () use ($app) {
    $book = withLines($app);
    $first = function (string $q) use ($book): int { return $book->search($q)[0]['no'] ?? 0; };
    $sunnah = lineOf($app, 'sp_003_fajr_world')['no'];
    foreach (['ركعتا الفجر خير', 'رَكْعَتَا الفَجْر خَيْرٌ', 'خير من الدنيا', "سطر $sunnah", 'سطر ' . Wadhakkir\TemplateRenderer::digits($sunnah), (string) $sunnah] as $q) {
        same($sunnah, $first($q), $q);
    }
    same(lineOf($app, 'name_asma_076')['no'], $first('انظر في مال او علم تملكه'), 'the daily line of a name');
    same(lineOf($app, 'name_razzaq')['no'], $first('الرزاق ذو القوة المتين'), 'an ayah typed in ordinary letters');
    same([], $book->search('كلمات لا توجد في أي سطر أبدا'));
    $page = dash($app, 'GET', '/admin/lines/search', [], ['q' => 'ركعتا الفجر'])->body;
    check(strpos($page, 'الفجر · قبل الصلاة، عند الأذان') !== false, 'where and when it appears');
});

test('lines: the page of problems finds each kind by itself', function () use ($app) {
    $book = withLines($app);
    $kinds = function () use ($app): array {
        lineOf($app, 'pb_001_river');
        return array_map(function ($g) { return array_map(function ($i) { return $i['line']['id'] ?? ''; }, $g['items']); }, $app->lines->problems());
    };
    $clean = $kinds();
    same([[], [], [], [], []], [$clean['prayer'], $clean['long'], $clean['quote'], $clean['hadith'], $clean['empty']], 'the shipped lines are clean');
    check(in_array('name_asma_092', $clean['ayah'], true) === false && in_array('name_asma_082', $clean['ayah'], true), 'an ayah without the name');
    $break = function (string $id, callable $change) use ($app): void {
        $row = $app->editorial->row($id);
        $app->editorial->save($id, $change($row['data']), null, (int) $row['version']);
        $app->editorial->publishLine($id, null);
    };
    $break('sp_006_dhuhr_four', function ($d) { $d['extra']['line']['prayers'] = ['maghrib']; return $d; });
    $break('int_prayer_huda', function ($d) { $d['extra']['line']['text'] = str_repeat('كلمة طويلة ', 20); return $d; });
    $break('int_prayer_dua', function ($d) { $d['extra']['line']['text'] = 'انوِ بصلاتك ذكرَ الله؛ فقد شُرعت الصلاةُ لذكره'; return $d; });
    $break('db_farah', function ($d) { $d['extra']['line']['quote']['links'] = []; return $d; });
    $break('pb_002_kaffara', function ($d) { $d['sources'] = []; return $d; });
    $now = $kinds();
    foreach (['prayer' => 'sp_006_dhuhr_four', 'long' => 'int_prayer_huda', 'twice' => 'int_prayer_dhikr', 'quote' => 'db_farah', 'hadith' => 'pb_002_kaffara'] as $kind => $id) {
        check(in_array($id, $now[$kind], true) || ($kind === 'twice' && in_array('int_prayer_dua', $now[$kind], true)), "$kind should name $id");
    }
    $page = dash($app, 'GET', '/admin/lines/check')->body;
    check(strpos($page, 'سطر يذكر صلاة غير صلاته') !== false && strpos($page, 'سطور موقوفة تنتظر قرارك') !== false);
});

test('lines: the preview follows the rules of the app at every prayer', function () use ($app) {
    $book = withLines($app);
    $order = array_flip(array_keys(Wadhakkir\LineBook::SECTIONS));
    foreach (['fajr', 'dhuhr', 'asr', 'maghrib', 'isha', ''] as $prayer) {
        foreach ($prayer === '' ? ['morning', 'evening'] : ['before', 'at', 'after'] as $moment) {
            for ($turn = 0; $turn < 25; $turn++) {
                $view = $book->preview($moment, $prayer, $turn);
                $s = $view['sections'];
                check(count($s) >= 3 && count($s) <= 5 && count(array_filter(array_column($s, 'shown'))) >= 3, "$moment $prayer $turn: three to five sections");
                $places = array_map(function ($x) use ($order) { return $order[$x['section']]; }, $s);
                $sorted = $places;
                sort($sorted);
                same($sorted, $places, 'the fixed order');
                $size = 0.0;
                $ids = array_column($s, 'id');
                foreach ($s as $x) {
                    $size += $x['shown'] ? Wadhakkir\LineBook::rows($x['text']) + 0.8 : 0;
                    $line = $x['post']['extra']['line'];
                    if ($x['part'] === 'text') {
                        check(Wadhakkir\LineBook::fits($line, $moment, $prayer), "سطر {$x['no']} at $moment $prayer");
                    }
                    if ($x['section'] === 'name') {
                        check(strpos($x['text'], $line['name']['ayah']) !== false && $line['name']['ayah'] !== '', 'a name with its ayah');
                    }
                    if ($x['section'] === 'qawl') {
                        check(array_intersect($line['quote']['links'], $ids) || (in_array('dhikr', $line['quote']['links'], true) && in_array('الذكر وفائدته', array_column($s, 'label'), true)), 'a quote is linked');
                    }
                }
                check($size <= 10.4501, "$moment $prayer $turn fits: $size");
            }
        }
    }
    $page = dash($app, 'GET', '/admin/lines', [], ['p' => 'maghrib', 'm' => 'after'])->body;
    check(strpos($page, 'بعد صلاة المغرب') !== false && strpos($page, 'النافذة') === false && strpos($page, 'المنشور كاملًا') !== false && strpos($page, 'عرض المنشور') !== false, 'the two pictures');
    check(preg_match('#<a class="nsec" href="/admin/lines/\d+\?m=after&amp;p=maghrib"#', $page) === 1, 'a tap on a line opens it');
});

test('lines: the short form has three rows at every moment, each on one row, and takes the lines of the full form when it can', function () use ($app) {
    $book = withLines($app);
    $same = 0;
    foreach (['fajr', 'dhuhr', 'asr', 'maghrib', 'isha', ''] as $prayer) {
        foreach ($prayer === '' ? ['morning', 'evening'] : ['before', 'at', 'after'] as $moment) {
            foreach ($book->shortCounts($moment, $prayer) as $label => $n) {
                check($n >= 2, "$moment $prayer: $label has $n short texts");
            }
            for ($turn = 0; $turn < 25; $turn++) {
                $full = $book->preview($moment, $prayer, $turn);
                $view = $book->preview($moment, $prayer, $turn, null, true);
                same(['النية', 'الاسم', ['morning' => 'اليوم', 'evening' => 'الليلة'][$moment] ?? 'الصلاة'], array_column($view['short'], 'label'), "$moment $prayer $turn");
                foreach ($view['short'] as $r) {
                    check(Wadhakkir\LineBook::letters($r['label'] . ': ' . $r['text']) <= 46 && strpos($r['text'], '﴿') === false && strpos($r['text'], '…') === false, $r['text']);
                    check(in_array($r['no'], array_column($view['sections'], 'no'), true), 'a row is one of the sections');
                }
                if (count($full['short']) === 3) {
                    $same++;
                    same($full, $view, 'the same lines');
                }
            }
        }
    }
    check($same > 100, "the same lines $same times");
    $page = dash($app, 'GET', '/admin/lines', [], ['p' => 'asr', 'm' => 'at'])->body;
    check(strpos($page, 'data-form="short"') !== false && strpos($page, 'data-formview="short"') !== false && strpos($page, '>النية:</b>') !== false, 'the switch and both pictures');
});

test('lines: the short text is edited beside its line, follows its publishing rule, and an older stored line gets the one of the app', function () use ($app) {
    withLines($app);
    $no = lineOf($app, 'int_prayer_asr')['no'];
    $page = dash($app, 'GET', "/admin/lines/$no")->body;
    check(strpos($page, 'النص المختصر') !== false && strpos($page, 'data-left') !== false && strpos($page, 'data-live-short') !== false, 'the field, the count and the picture');
    dash($app, 'POST', "/admin/lines/$no", ['short' => 'انوِ صلاة العصر في وقتها', 'action' => 'publish'] + lineForm($app, $no));
    same('انوِ صلاة العصر في وقتها', phoneLines($app)['items'][0]['extra']['line']['short'], 'the owner publishes the short text of an intention');
    dash($app, 'POST', "/admin/lines/$no", ['short' => str_repeat('كلمة ', 12), 'action' => 'publish'] + lineForm($app, $no));
    same('انوِ صلاة العصر في وقتها', phoneLines($app)['items'][0]['extra']['line']['short'], 'a text longer than its row stays a draft');
    // A hadith: its short text waits for a named review like the hadith itself.
    $h = lineOf($app, 'pb_001_river')['no'];
    dash($app, 'POST', "/admin/lines/$h", ['short' => 'نص مختصر جديد', 'action' => 'publish'] + lineForm($app, $h));
    check(!in_array('pb_001_river', array_column(phoneLines($app)['items'], 'id'), true), 'not published without a review');
    // An ayah is never typed, and a name keeps its name.
    $n = lineOf($app, 'name_razzaq')['no'];
    dash($app, 'POST', "/admin/lines/$n", ['short' => 'كثير الرزق', 'action' => 'draft'] + lineForm($app, $n));
    same('الرزاق، كثير الرزق', lineOf($app, 'name_razzaq')['work']['extra']['line']['short'], 'refused without the name');
    // Rows stored before the short form existed.
    $row = $app->editorial->row('int_prayer_huda');
    $old = $row['data'];
    unset($old['extra']['line']['short']);
    $app->editorial->save('int_prayer_huda', $old, null, (int) $row['version']);
    $l = lineOf($app, 'int_prayer_huda');
    same($l['live'], $l['work'], 'the same as in the app');
    check($l['dirty'] === false, 'and not taken for an edit');
    $short = array_map(function ($i) { return $i['line']['id']; }, $app->lines->problems()['short']['items']);
    check(in_array('ap_istighfar', $short, true) && !in_array('int_prayer_huda', $short, true) && !in_array('db_farah', $short, true), 'the lines without a short text are listed, never a scholar\'s words');
    check(strpos(dash($app, 'GET', '/admin/lines/check')->body, 'سطر بلا نص مختصر') !== false);
});

test('lines: the order of the sections, for one prayer or for all, never below three', function () use ($app) {
    withLines($app);
    $all = array_keys(Wadhakkir\LineBook::SECTIONS);
    $save = function (string $scope, array $open) use ($app, $all) { return dash($app, 'POST', '/admin/lines/order', ['scope' => $scope, 'sections' => $all, 'open' => $open])->status; };
    same(303, $save('after:fajr', ['niyyah', 'faidah', 'name']));
    same(422, $save('after', ['niyyah', 'name']));
    same(422, $save('after', ['niyyah', 'name', 'qawl']), 'a quote does not always appear');
    same(422, $save('somewhere', $all));
    same(303, $save('after', ['niyyah', 'faidah', 'name', 'moment']));
    same(['niyyah', 'faidah', 'name', 'moment'], phoneLines($app)['layout']['after:fajr'], 'for all prayers means all of them');
    same(303, dash($app, 'POST', '/admin/lines/order', ['scope' => 'all', 'usual' => '1'])->status);
    foreach (phoneLines($app)['layout'] as $sections) {
        same($all, $sections);
    }
});

test('lines: a later content import leaves a line that a person edited alone', function () use ($app) {
    withLines($app);
    $no = lineOf($app, 'int_prayer_obey')['no'];
    dash($app, 'POST', "/admin/lines/$no", ['text' => 'نص المالك.', 'action' => 'draft'] + lineForm($app, $no));
    $pkg = worshipPackage();
    foreach ($pkg['records'] as $i => $r) {
        if (in_array($r['id'], ['int_prayer_obey', 'int_prayer_near'], true)) {
            $pkg['records'][$i]['practical_action'] = 'جديد في الحزمة';
        }
    }
    $res = $app->editorial->importWorship($pkg, false, null);
    same([['int_prayer_near'], ['int_prayer_obey']], [$res['update'], $res['kept']]);
    same('نص المالك.', lineOf($app, 'int_prayer_obey')['work']['extra']['line']['text']);
});

test('lines: linked posts are ticked by title and appear in the window only with their line', function () use ($app) {
    withLines($app);
    seedTopic($app->content);
    $pid = newPublished($app->content, ['title' => 'منشور عن الشكر', 'body' => 'نص منشور الشكر']);
    $no = lineOf($app, 'int_prayer_shukr')['no'];
    $page = dash($app, 'GET', "/admin/lines/$no")->body;
    check(strpos($page, 'منشور عن الشكر') !== false && strpos($page, 'نص منشور الشكر') === false, 'offered, not shown');
    dash($app, 'POST', "/admin/lines/$no", ['posts' => [$pid], 'action' => 'publish'] + lineForm($app, $no));
    same([$pid], phoneLines($app)['items'][0]['extra']['line']['posts']);
    check(strpos(dash($app, 'GET', "/admin/lines/$no")->body, 'نص منشور الشكر') !== false, 'in the window of its line');
    $app->content->archivePost($pid, null);
    check(strpos(dash($app, 'GET', "/admin/lines/$no")->body, 'نص منشور الشكر') === false, 'a hidden post is not shown');
});

test('a post is put in «الاستعداد لرمضان» by one choice, and out of it again', function () use ($app) {
    seedTopic($app->content);
    signIn($app);
    check(strpos(dash($app, 'GET', '/admin/posts/new')->body, 'الاستعداد لرمضان') !== false, 'the choice is on the form');
    $r = dash($app, 'POST', '/admin/posts', ['section_choice' => 'ramadan', 'topic_id' => 'death_hereafter', 'title' => 'كيف تستعد', 'body' => 'نص', 'action' => 'publish']);
    check((bool) preg_match('#/admin/posts/([0-9a-f-]{36})#', $r->headers['Location'], $m));
    same('ramadan_prep', $app->content->postRow($m[1])['topic_id']);
    $changes = $app->content->changesSince(0, 100)['changes'];
    $topic = array_values(array_filter($changes, function ($c) { return $c['entityType'] === 'topic' && $c['entityId'] === 'ramadan_prep'; }));
    same('الاستعداد لرمضان', $topic[0]['payload']['title'], 'the phones receive the section');
    dash($app, 'POST', '/admin/posts/' . $m[1], ['section_choice' => 'posts', 'topic_id' => 'death_hereafter', 'title' => 'كيف تستعد', 'body' => 'نص', 'action' => 'publish']);
    same('death_hereafter', $app->content->postRow($m[1])['topic_id']);
    same(422, dash($app, 'POST', '/admin/posts', ['section_choice' => 'posts', 'topic_id' => '', 'title' => 'بلا موضوع', 'body' => 'نص', 'action' => 'draft'])->status);
});

// ---- the simple dashboard: read, check, approve (research/dashboard) ------------------------------------------------

const ALL_CHECKS = ['read', 'source', 'wording'];

/** The text as the dashboard has it now. */
function textOf(App $app, string $type, string $id): array
{
    $app->texts->forget();
    $t = $app->texts->get($type, $id);
    check($t !== null, "$type:$id is in the list");
    return $t;
}

/** Every public answer that a phone can ask for, byte for byte. The time inside «updatedAt» is stored, so it is compared too. */
function publicAnswers(App $app): array
{
    $out = [];
    foreach (['manifest', 'worship', 'catalog', 'catalog/worship', 'lines', 'ramadan'] as $p) {
        $r = api($app, 'GET', "/api/v1/$p");
        $out[$p] = [$r->status, $r->body, $r->headers['ETag'] ?? ''];
    }
    $r = api($app, 'GET', '/api/v1/changes', ['since' => '0', 'limit' => '500']);
    return $out + ['changes' => [$r->status, $r->body, $r->headers['ETag'] ?? '']];
}

/** One stored line, so that a test need not import the whole library. */
function ownLine(App $app, string $text = 'انوِ أن تبدأ يومك بخير.', array $over = []): string
{
    $app->lines->refresh();
    return $app->lines->save(null, $over + ['type' => 'niyyah', 'origin' => 'own', 'text' => $text, 'moments' => ['morning'], 'prayers' => [], 'full_post' => 'منشور هذا السطر.'], null);
}

/** Answers of hdith.com with its trap: a search for 6021 also finds the hadith that the site itself counts as 6021. */
function hadithSite(array &$asked = []): callable
{
    return function (string $url) use (&$asked): array {
        $asked[] = $url;
        $book = ['id' => 1];
        if (strpos($url, '/hadiths/search') !== false) {
            return strpos($url, 'q=777') !== false ? [503, ''] : [200, json_encode(['data' => [['id' => 11], ['id' => 12]]])];
        }
        return [200, json_encode(['data' => substr($url, -3) === '/11'
            ? ['id' => 11, 'number' => 6021, 'book' => $book, 'text' => 'باب 6021 6300 - نص آخر للاختبار', 'chains' => []]
            : ['id' => 12, 'number' => 5798, 'book' => $book, 'text' => 'باب للاختبار 5798 6021 - نص مصنوع للاختبار ، من الموقع .', 'chains' => [['narrators' => [['name' => 'راوٍ للاختبار']]]]]])];
    };
}

test('texts: every text that people can read is in the one list, once', function () use ($app) {
    withLines($app);
    seedTopic($app->content);
    $pid = newPublished($app->content, ['title' => 'منشور ظاهر']);
    $app->content->createPost(postInput(['title' => 'منشور لم يظهر']), null);
    $hid = $app->content->saveHadith(null, ['collection' => 'صحيح مسلم', 'number_text' => '482', 'text' => 'نص للاختبار', 'grade' => 'صحيح'], null);
    $app->content->publishHadith($hid, null);
    $own = ownLine($app);
    $app->texts->forget();
    $all = $app->texts->all();
    $keys = array_map(function ($t) { return $t['type'] . ':' . $t['id']; }, $all);
    same(count($keys), count(array_unique($keys)), 'no text stands twice');
    $need = ["line:$own"];
    foreach (json_decode((string) file_get_contents(__DIR__ . '/../data/lines_bundled.json'), true)['items'] as $i) {
        $need[] = 'line:' . $i['id'];
    }
    foreach (decode(api($app, 'GET', '/api/v1/catalog/worship'))['items'] as $i) {
        $need[] = 'line:' . $i['id'];
    }
    foreach ($app->content->changesSince(0, 500)['changes'] as $c) {
        if (in_array($c['entityType'], ['post', 'hadith'], true) && $c['operation'] === 'upsert') {
            $need[] = $c['entityType'] . ':' . $c['entityId'];
        }
    }
    check(in_array("post:$pid", $need, true) && in_array("hadith:$hid", $need, true));
    foreach (json_decode((string) file_get_contents(__DIR__ . '/../data/hadith_80.json'), true) as $i => $h) {
        $need[] = 'hadith:' . Wadhakkir\Uuid::fromName('hadith-80:' . ($i + 1));
    }
    $assets = __DIR__ . '/../../app/src/main/assets';
    foreach (json_decode((string) file_get_contents("$assets/adhkar/hisn_full.json"), true) as $c) {
        $need[] = 'dhikr:' . $c['id'];
    }
    same([], array_values(array_diff($need, $keys)), 'missing');
    $counts = $app->texts->counts();
    same([69 + 1, 99, 73, 81, 149], array_map(function ($g) use ($counts) { return $counts['group'][$g]['count']; }, ['niyyah', 'names', 'quotes', 'hadith', 'app']));
    same(count($all), array_sum(array_map(function ($g) use ($counts) { return $counts['group'][$g]['count']; }, array_keys(Wadhakkir\TextBook::GROUPS))), 'every text belongs to one group');
    foreach ($all as $t) {
        check($t['parts'] !== [] && trim($t['title']) !== '' && strlen($t['fingerprint']) === 64, "{$t['type']}:{$t['id']} has its words");
        same('new', $t['state'], 'nothing is approved by itself');
    }
});

test('texts: all the words of the app\'s own files are in the list, and the copies are the files of the app', function () use ($app) {
    $assets = __DIR__ . '/../../app/src/main/assets';
    $files = ['adhkar/hisn_full.json', 'adhkar/adhkar.json', 'adhkar/benefits.json', 'adhkar/meanings.json', 'fasting/guide.json', 'fasting/sources.json', 'hadith/types.json', 'prayer_learning/lessons.json'];
    foreach ($files as $f) {
        same(hash_file('sha256', "$assets/$f"), hash_file('sha256', __DIR__ . '/../data/app/' . str_replace('/', '_', $f)), "$f: run bin/copy-app-texts.php");
    }
    $have = '';
    foreach (Wadhakkir\AppTexts::all() as $list) {
        foreach ($list as $x) {
            foreach ($x['parts'] as $p) {
                $have .= "\n" . $p['text'];
            }
        }
    }
    $read = function (string $f) use ($assets): array { return json_decode((string) file_get_contents("$assets/$f"), true); };
    $words = [];
    foreach ($read('adhkar/hisn_full.json') as $c) {
        $words = array_merge($words, [$c['occasionAr'] ?? '', $c['meaningAr'] ?? ''], array_column($c['items'], 'text'));
    }
    foreach ($read('adhkar/adhkar.json') as $s) {
        $words = array_merge($words, array_column($s['items'], 'text'));
    }
    $words = array_merge($words, array_column($read('adhkar/benefits.json'), 'benefitAr'), array_column($read('adhkar/meanings.json')['items'], 'meaningAr'));
    $guide = $read('fasting/guide.json');
    foreach (array_merge($guide['secrets'], $guide['rules']) as $l) {
        array_push($words, $l['textAr'], $l['evidence']['textAr']);
    }
    same([8, 9, 132], [count($guide['secrets']), count($guide['rules']), count($read('adhkar/hisn_full.json'))]);
    foreach (array_filter($words) as $w) {
        check(strpos($have, (string) $w) !== false, 'missing: ' . mb_substr((string) $w, 0, 60));
    }
});

test('texts: the count of every filter is the number of its results, alone and together', function () use ($app) {
    $id = ownLine($app);
    approveAs($app, 'scholar', 'line', $id);
    $app->approvals->mistake('line', 'name_razzaq', 'words', '', false, makeEditor($app, 'a@example.org', 'correct horse battery', 'admin'));
    $app->texts->forget();
    foreach ([[], ['group' => 'niyyah'], ['state' => 'new', 'shown' => 'yes'], ['q' => 'الرزق', 'moment' => 'after'], ['source' => 'hadith', 'prayer' => 'fajr', 'shown' => 'yes']] as $f) {
        $counts = $app->texts->counts($f);
        same(count($app->texts->all($f)), $counts['total'], json_encode($f));
        foreach (['group', 'state', 'shown', 'moment', 'prayer', 'source'] as $q) {
            foreach ($counts[$q] as $answer => $c) {
                $with = $answer === '' ? array_diff_key($f, [$q => 1]) : [$q => (string) $answer] + $f;
                same(count($app->texts->all($with)), $c['count'], "$q = $answer with " . json_encode($f));
            }
        }
    }
    same(1, $app->texts->counts()['state']['approved']['count']);
    same(1, $app->texts->counts()['state']['mistake']['count']);
});

test('texts: the search forgives marks, hamza, ة and ه, ى and ي, and «ال»', function () use ($app) {
    $id = ownLine($app, 'انوِ الرَّحمة بأهلِ القُرى.');
    $app->texts->forget();
    $finds = function (string $q) use ($app, $id): bool { return in_array($id, array_column($app->texts->all(['q' => $q]), 'id'), true); };
    foreach (['الرحمة', 'رحمه', 'القري', 'باهل', 'بأهل القرى', 'رح'] as $q) {
        check($finds($q), "«{$q}» finds it");
    }
    check(!$finds('سيارة'), 'another word does not');
    same([], Wadhakkir\TextBook::clean(['q' => 'ر', 'group' => 'nothing', 'state' => ['x']]), 'one letter, and answers that do not exist, are no choice');
    check(count($app->texts->all(['q' => '٥٢٨'])) >= 1 && $app->texts->all(['q' => '٥٢٨']) === $app->texts->all(['q' => '528']), 'a number in both kinds of digits');
});

test('approval: not without the three checks, not without the right, and not for a text that changed', function () use ($app, $pdo) {
    $id = ownLine($app);
    $t = textOf($app, 'line', $id);
    $admin = makeEditor($app, 'a@example.org', 'correct horse battery', 'admin');
    $editor = makeEditor($app, 'e@example.org');
    foreach ([[], ['read'], ['read', 'source'], ['read' => 1, 'source' => 1, 'wording' => 0], ['x', 'y', 'z']] as $checks) {
        throws(ValidationError::class, function () use ($app, $t, $checks, $admin) { $app->approvals->approve('line', $t['id'], $t['fingerprint'], $checks, $admin); }, json_encode($checks));
    }
    throws(ValidationError::class, function () use ($app, $t, $editor) { $app->approvals->approve('line', $t['id'], $t['fingerprint'], ALL_CHECKS, $editor); }, '«محرر»');
    $pdo->exec("UPDATE editor_accounts SET active = 0 WHERE id = $admin");
    throws(ValidationError::class, function () use ($app, $t, $admin) { $app->approvals->approve('line', $t['id'], $t['fingerprint'], ALL_CHECKS, $admin); }, 'a stopped account');
    $pdo->exec("UPDATE editor_accounts SET active = 1 WHERE id = $admin");
    same('changed', $app->approvals->approve('line', $id, str_repeat('0', 64), ALL_CHECKS, $admin)['result']);
    same(0, (int) $pdo->query('SELECT COUNT(*) FROM text_approvals')->fetchColumn(), 'nothing was written');
    same('new', textOf($app, 'line', $id)['state']);
    // The same through the page itself.
    signIn($app);
    $post = ['t' => "line:$id", 'one' => '1', 'fingerprint' => $t['fingerprint'], 'do' => 'approve'];
    dash($app, 'POST', '/admin/read', $post + ['checks' => ['read' => '1', 'source' => '1']]);
    same('new', textOf($app, 'line', $id)['state'], 'two checks are not three');
    same(403, dash($app, 'POST', '/admin/read', ['_csrf' => 'x'] + $post + ['checks' => array_fill_keys(ALL_CHECKS, '1')])->status, 'nor from another site');
    dash($app, 'POST', '/admin/read', $post + ['checks' => array_fill_keys(ALL_CHECKS, '1')]);
    $now = textOf($app, 'line', $id);
    same(['approved', 'محرر'], [$now['state'], $now['by']], 'with the name of the account');
    check($now['at'] !== '');
    $audit = dash($app, 'GET', '/admin/audit')->body;
    check(strpos($audit, 'موافقة: سطر') !== false && strpos($audit, htmlspecialchars($t['title'])) !== false, 'and the log of changes names the text');
});

test('approval: any change of the words ends it, also one by an import; times and prayers do not', function () use ($app) {
    $id = ownLine($app);
    approveAs($app, 'admin', 'line', $id);
    $uid = makeEditor($app, 'w@example.org');
    $app->textEditor->save('line', $id, ['moments' => ['evening'], 'prayers' => ['asr']], $uid);
    same('approved', textOf($app, 'line', $id)['state'], 'only the time changed');
    $app->textEditor->save('line', $id, ['text' => 'انوِ أن تختم يومك بخير.'], $uid);
    $t = textOf($app, 'line', $id);
    same(['new', true], [$t['state'], $t['changed']]);
    approveAs($app, 'admin', 'line', $id);
    $row = $app->editorial->row($id);
    $app->editorial->save($id, ['full_post' => 'كلام وصل من ملف.'] + $row['data'], null, (int) $row['version']);
    same(['new', true], [textOf($app, 'line', $id)['state'], textOf($app, 'line', $id)['changed']], 'an import has no account');
    seedTopic($app->content);
    $pid = newPublished($app->content);
    approveAs($app, 'scholar', 'post', $pid);
    same('approved', textOf($app, 'post', $pid)['state']);
    $app->textEditor->save('post', $pid, ['body' => 'نص آخر.'], $uid);
    same('new', textOf($app, 'post', $pid)['state']);
    same('نص تجريبي للمنشور.', $app->content->postRow($pid)['body'], 'people keep the text they had');
    approveAs($app, 'admin', 'post', $pid);
    same('نص آخر.', $app->content->postRow($pid)['body'], 'the same press makes the correction public');
});

test('approval: it never switches a hidden text on, and switching never needs one, except for a new text', function () use ($app) {
    $admin = makeEditor($app, 'a@example.org', 'correct horse battery', 'admin');
    seedTopic($app->content);
    $pid = newPublished($app->content);
    $id = ownLine($app);
    throws(ValidationError::class, function () use ($app, $id, $admin) { $app->approvals->show('line', $id, true, $admin); }, 'a new text');
    check(!in_array($id, array_column(phoneLines($app)['items'], 'id'), true), 'people do not have a new text');
    approveAs($app, 'admin', 'line', $id);
    check(textOf($app, 'line', $id)['shown'] && in_array($id, array_column(phoneLines($app)['items'], 'id'), true), 'its first approval gives it to people');
    foreach ([['line', $id], ['post', $pid]] as [$type, $x]) {
        $app->approvals->show($type, $x, false, $admin);
        $app->textEditor->save($type, $x, $type === 'line' ? ['text' => 'انوِ خيرًا آخر.'] : ['body' => 'نص بعد الإيقاف.'], $admin);
        approveAs($app, 'admin', $type, $x);
        $t = textOf($app, $type, $x);
        same(['approved', false], [$t['state'], $t['shown']], "$type stays hidden");
        $app->approvals->show($type, $x, true, $admin);
        check(textOf($app, $type, $x)['shown'], "$type is shown again without a new approval");
    }
    $new = $app->textEditor->add('niyyah', ['text' => 'انوِ أن تنفع غيرك.', 'moments' => ['evening'], 'shown' => false], $admin);
    approveAs($app, 'admin', 'line', $new['id']);
    check(!textOf($app, 'line', $new['id'])['shown'], 'a new text that was asked to stay hidden');
});

test('approval: «تراجع» and «فيه خطأ» add rows and delete none; the owner has the mistakes in one list', function () use ($app, $pdo) {
    $id = ownLine($app);
    approveAs($app, 'admin', 'line', $id);
    $scholar = makeEditor($app, 's@example.org', 'correct horse battery', 'scholar');
    $admin = makeEditor($app, 'a@example.org', 'correct horse battery', 'admin');
    $editor = makeEditor($app, 'e@example.org');
    same(0, $app->approvals->today($scholar));
    $app->approvals->undo('line', $id, $scholar);
    same('new', textOf($app, 'line', $id)['state']);
    throws(ValidationError::class, function () use ($app, $id, $scholar) { $app->approvals->mistake('line', $id, 'nothing', '', false, $scholar); });
    same(false, $app->approvals->mistake('line', $id, 'source', 'ملاحظة للاختبار', false, $scholar)['hidden']);
    check(textOf($app, 'line', $id)['shown'], 'it goes on, unless he asks to stop it');
    same(true, $app->approvals->mistake('line', $id, 'words', '', true, $scholar)['hidden']);
    same(['mistake', false], [textOf($app, 'line', $id)['state'], textOf($app, 'line', $id)['shown']]);
    throws(ValidationError::class, function () use ($app, $id, $scholar) { $app->approvals->fixed('line', $id, $scholar); }, '«تم إصلاحه» belongs to the owner');
    same(1, count($app->approvals->mistakes()));
    $app->approvals->fixed('line', $id, $admin);
    same([], $app->approvals->mistakes());
    same(['approved', 'undone', 'mistake', 'mistake', 'fixed'], $pdo->query('SELECT state FROM text_approvals ORDER BY id')->fetchAll(PDO::FETCH_COLUMN));
    throws(ValidationError::class, function () use ($app, $id, $editor) { $app->approvals->show('line', $id, true, $editor); }, '«محرر» does not switch');
    $t = textOf($app, 'dhikr', (string) array_keys(Wadhakkir\AppTexts::all()['dhikr'])[0]);
    same(false, $app->approvals->mistake('dhikr', $t['id'], 'words', '', true, $scholar)['hidden'], 'the server cannot stop what is inside the app, and says so');
    throws(ValidationError::class, function () use ($app, $t, $admin) { $app->approvals->show('dhikr', $t['id'], false, $admin); });
});

test('approval: a new source of a hidden post waits for «مراجع شرعي» too', function () use ($app) {
    seedTopic($app->content);
    $admin = makeEditor($app, 'a@example.org', 'correct horse battery', 'admin');
    $pid = newPublished($app->content, ['source' => 'كتاب للاختبار']);
    $app->approvals->show('post', $pid, false, $admin);
    same(false, textOf($app, 'post', $pid)['pending']);
    $app->textEditor->save('post', $pid, ['source' => 'كتاب آخر'], $admin);
    same(true, textOf($app, 'post', $pid)['pending']);
    same('needs_scholar', approveAs($app, 'admin', 'post', $pid)['result']);
    throws(ValidationError::class, function () use ($app, $pid, $admin) { $app->approvals->show('post', $pid, true, $admin); }, 'not shown while it waits');
    same('ok', approveAs($app, 'scholar', 'post', $pid)['result']);
    $app->approvals->show('post', $pid, true, $admin);
    same('كتاب آخر', $app->content->publicPost($pid)['payload']['source']);
});

test('approval: a changed hadith goes out only after «مراجع شرعي», under the name on his account', function () use ($app, $pdo) {
    withLines($app);
    $id = 'pb_003_best_deed';
    $writer = makeEditor($app, 'w@example.org');
    $app->texts->forget();
    $app->textEditor->save('line', $id, ['text' => 'نص للاختبار في الصلاة.', 'reviewer' => 'اسم مكتوب', 'review_state' => 'scholar_reviewed'], $writer);
    same('unreviewed', $app->editorial->row($id)['data']['review_state'], 'nobody types a review');
    $r = approveAs($app, 'admin', 'line', $id);
    same(['needs_scholar', Wadhakkir\Approvals::NEEDS_SCHOLAR], [$r['result'], $r['message']]);
    $t = textOf($app, 'line', $id);
    same([true, 'new'], [$t['waiting'], $t['state']]);
    same([], phoneLines($app)['items'], 'people keep the text they had');
    same('editor_checked', $app->editorial->row($id)['data']['review_state']);
    $scholar = $app->auth->createEditor('real@example.org', 'اسم المراجع في حسابه', 'correct horse battery', 'scholar');
    same('ok', $app->approvals->approve('line', $id, textOf($app, 'line', $id)['fingerprint'], ALL_CHECKS, $scholar)['result']);
    $d = $app->editorial->row($id)['data'];
    same(['scholar_reviewed', 'اسم المراجع في حسابه', gmdate('Y-m-d')], [$d['review_state'], $d['reviewer'], $d['reviewed_at']]);
    same([$id], array_column(phoneLines($app)['items'], 'id'));
    same('approved', textOf($app, 'line', $id)['state']);
});

test('approval: two people on the same text: the second one reads the new words first', function () use ($app) {
    $id = ownLine($app);
    $a = makeEditor($app, 'a@example.org', 'correct horse battery', 'admin');
    $s = makeEditor($app, 's@example.org', 'correct horse battery', 'scholar');
    $seen = textOf($app, 'line', $id)['fingerprint'];
    $version = $app->textEditor->fields('line', $id)['version'];
    $app->textEditor->save('line', $id, ['text' => 'انوِ ما كتبه الأول.', '_version' => $version], $a);
    same('changed', $app->approvals->approve('line', $id, $seen, ALL_CHECKS, $s)['result'], 'he had the old words on his page');
    same('new', textOf($app, 'line', $id)['state']);
    throws(ValidationError::class, function () use ($app, $id, $version, $s) { $app->textEditor->save('line', $id, ['text' => 'انوِ ما كتبه الثاني.', '_version' => $version], $s); }, 'and does not write over the first');
    same('انوِ ما كتبه الأول.', $app->textEditor->fields('line', $id)['values']['text']);
    // Both approve the same words: two rows, one state.
    foreach ([$a, $s] as $who) {
        same('ok', $app->approvals->approve('line', $id, textOf($app, 'line', $id)['fingerprint'], ALL_CHECKS, $who)['result']);
    }
    same(2, count($app->approvals->history('line', $id)));
});

test('approved only: off, the public answers are the same byte for byte; on, it hides and stores nothing', function () use ($app, $pdo) {
    withLines($app);
    seedTopic($app->content);
    newPublished($app->content);
    $owner = (int) $pdo->query("SELECT id FROM editor_accounts WHERE role = 'admin'")->fetchColumn();
    $before = publicAnswers($app);
    same(false, $app->approvals->onlyApproved(), 'off at the start');
    $see = $app->approvals->onlyApprovedPreview();
    check($see['refused'] !== [] && $see['gone']['niyyah']['count'] > 0, 'nothing is approved, so it would empty every notification');
    throws(ValidationError::class, function () use ($app, $owner) { $app->approvals->setOnlyApproved(true, $owner); }, 'refused');
    throws(ValidationError::class, function () use ($app) { $app->approvals->setOnlyApproved(false, makeEditor($app, 's@example.org', 'correct horse battery', 'scholar')); }, 'the owner only');
    // Only in this throwaway database: decisions of a made-up account, so that the switch has something to show.
    $add = $pdo->prepare("INSERT INTO text_approvals (text_type, text_id, state, fingerprint, account_name, created_at) VALUES ('line', ?, 'approved', ?, 'اختبار', UTC_TIMESTAMP())");
    foreach ($app->lines->all() as $lid => $l) {
        if ($l['live'] !== null && $l['on'] && $lid !== 'int_prayer_obey') {
            $add->execute([$lid, Wadhakkir\TextBook::lineFingerprint($l['live'])]);
        }
    }
    $rows = $pdo->query('SELECT * FROM editorial_items ORDER BY item_id')->fetchAll();
    $app->texts->forget();
    same(1, $app->approvals->onlyApprovedPreview()['gone']['niyyah']['count']);
    $app->approvals->setOnlyApproved(true, $owner);
    same(['int_prayer_obey'], phoneLines($app)['off'], 'the one that is not approved');
    $app->approvals->undo('line', 'int_prayer_near', $owner);
    $off = phoneLines($app)['off'];
    sort($off);
    same(['int_prayer_near', 'int_prayer_obey'], $off, 'the next answer already knows');
    $during = publicAnswers($app);
    foreach (['changes', 'manifest', 'worship', 'catalog/worship'] as $p) {
        same($before[$p][1] === $during[$p][1], true, "$p is not touched");
    }
    $app->approvals->setOnlyApproved(false, $owner);
    same($before, publicAnswers($app), 'off again: every answer has the same bytes');
    same($rows, $pdo->query('SELECT * FROM editorial_items ORDER BY item_id')->fetchAll(), 'no stored state changed');
});

test('approval: the public answers are the same before and after the migration, and after reading every page', function () use ($app, $pdo) {
    withLines($app);
    seedTopic($app->content);
    $pid = newPublished($app->content);
    $app->content->publishHadith($app->content->saveHadith(null, ['collection' => 'صحيح مسلم', 'number_text' => '482', 'text' => 'نص للاختبار'], null), null);
    $sql = (string) preg_replace('/^\s*--.*$/m', '', (string) file_get_contents(__DIR__ . '/../migrations/011_text_approvals.sql'));
    $steps = array_filter(array_map('trim', preg_split('/;\s*(?:\r?\n|$)/', $sql)));
    foreach ($steps as $s) {
        same(0, strpos($s, 'CREATE TABLE IF NOT EXISTS '), 'the migration only adds tables');
    }
    $after = publicAnswers($app);
    // The database as it was before the migration, read as the server read it before: without the switch.
    $before = null;
    try {
        $pdo->exec('DROP TABLE text_approvals, text_versions, dashboard_state');
        $old = clone $app;
        $old->approvals = null;
        $before = publicAnswers($old);
    } finally {
        array_map([$pdo, 'exec'], $steps);
    }
    same($before, $after);
    foreach (['start', 'find', 'phone', 'explain', 'practice', 'add', 'add/niyyah', 'add/benefit', 'add/post', 'add/hadith', 'add/scholar', 'mistakes', 'proposals', 'advanced', 'only-approved'] as $p) {
        same(200, dash($app, 'GET', "/admin/$p")->status, $p);
    }
    foreach (['line:int_prayer_obey', 'line:name_razzaq', "post:$pid", 'dhikr:' . array_keys(Wadhakkir\AppTexts::all()['dhikr'])[0], 'fasting:rule_1'] as $t) {
        foreach (['read', 'wrong', 'change', 'older'] as $p) {
            same(200, dash($app, 'GET', "/admin/$p", [], ['t' => $t, 'one' => '1'])->status, "$p $t");
        }
    }
    same($before, publicAnswers($app), 'reading changes nothing');
    same([0, 0], [(int) $pdo->query('SELECT COUNT(*) FROM text_approvals')->fetchColumn(), (int) $pdo->query('SELECT COUNT(*) FROM text_versions')->fetchColumn()]);
});

test('roles: «مراجع شرعي» is refused on every address but his own pages, also when he types it', function () use ($app, $pdo) {
    seedTopic($app->content);
    $pid = newPublished($app->content);
    $hid = $app->content->saveHadith(null, ['collection' => 'صحيح مسلم', 'number_text' => '482', 'text' => 'نص للاختبار'], null);
    $id = ownLine($app);
    $no = array_column($app->lines->all(), 'no', 'id')[$id];
    signIn($app, 'scholar', 's@example.org');
    foreach (['start', 'find', 'phone', 'explain', 'practice', 'add', 'add/niyyah', 'add/hadith', 'read', 'quran-words', 'similar'] as $p) {
        same(200, dash($app, 'GET', "/admin/$p")->status, "his page $p");
    }
    same('/admin/start', dash($app, 'GET', '/admin')->headers['Location'], 'the dashboard begins with his page');
    $get = ['home', 'more', 'users', 'worship-import', 'lines', 'lines/new', "lines/$no", 'lines/search', 'lines/check', 'lines/ayah', 'names', 'intentions', 'slots', 'bulk', 'tasks', 'topics', 'topics/new', 'topics/death_hereafter',
        'topics/death_hereafter/edit', 'topics/death_hereafter/delete', 'posts', 'posts/new', "posts/$pid", "posts/$pid/preview", "posts/$pid/history", "posts/$pid/delete", 'archived', 'deleted', 'hadith', 'hadith/new', "hadith/$hid", 'media', "media/$pid/delete",
        'audit', 'app', 'quran', 'e/worship', 'e/worship/new', "e/worship/$id", "e/worship/$id/history", 'e/template', 'e/combo', 'e/pool', 'e/name', 'e/intention', 'e/benefit', 'mistakes', 'proposals', 'advanced', 'only-approved', 'nothing-here', 'startx', 'start.php'];
    foreach ($get as $p) {
        same(403, dash($app, 'GET', "/admin/$p")->status, "GET $p");
    }
    same(403, dash($app, 'GET', '/admin', [], ['status' => 'DRAFT'])->status, 'the old list of posts');
    $post = ['users', 'users/1/toggle', 'users/1/role', 'users/1/password', 'worship-import', 'lines/new', "lines/$no", "lines/$no/on", "lines/$no/off", "lines/$no/back", 'lines/order', 'slots', 'bulk', 'topics', 'topics/death_hereafter',
        'topics/death_hereafter/publish', 'topics/death_hereafter/archive', 'topics/death_hereafter/restore', 'topics/death_hereafter/delete', 'posts', "posts/$pid", "posts/$pid/publish", "posts/$pid/unpublish", "posts/$pid/archive", "posts/$pid/restore", "posts/$pid/repost",
        "posts/$pid/schedule", "posts/$pid/unschedule", "posts/$pid/delete", "posts/$pid/attachments", 'hadith', "hadith/$hid", "hadith/$hid/publish", "hadith/$hid/archive", 'media', "media/$pid/delete", 'app/8/notes', 'app/8/test', 'app/8/all', 'app/8/stop', 'quran',
        'e/worship', "e/worship/$id", "e/worship/$id/publish", "e/worship/$id/archive", "e/worship/$id/delete", 'mistakes', 'only-approved', 'admin'];
    $count = function () use ($pdo): array { return array_map(function ($t) use ($pdo) { return (int) $pdo->query("SELECT COUNT(*) FROM $t")->fetchColumn(); }, ['posts', 'topics', 'hadith', 'editorial_items', 'editorial_versions', 'editor_accounts', 'content_changes', 'audit_logs']); };
    $was = $count();
    foreach ($post as $p) {
        same(403, dash($app, 'POST', "/admin/$p", ['understand' => '1', 'role' => 'admin', 'password' => 'another long password'])->status, "POST $p");
    }
    $csrf = ['x-csrf-token' => $app->auth->csrfToken()];
    foreach ([['GET', 'posts'], ['GET', 'topics'], ['POST', 'posts'], ['POST', "posts/$pid/archive"], ['POST', 'topics/death_hereafter/archive'], ['POST', 'media']] as [$method, $p]) {
        same(403, api($app, $method, "/api/v1/admin/$p", [], $csrf, $method === 'POST' ? [] : null)->status, "$method api/$p");
    }
    same($was, $count(), 'and nothing changed');
    check(strpos(dash($app, 'GET', '/admin/start')->body, '/admin/advanced') === false, 'nor is he shown the way');
    signIn($app, 'editor', 'e@example.org');
    foreach (['mistakes', 'proposals', 'advanced', 'only-approved', 'users', 'app'] as $p) {
        same(403, dash($app, 'GET', "/admin/$p")->status, "«محرر» $p");
    }
    check(strpos(dash($app, 'GET', '/admin/read', [], ['t' => "line:$id", 'one' => '1'])->body, 'value="approve"') === false, '«محرر» sees no «أوافق»');
    same(200, dash($app, 'GET', '/admin/posts')->status, 'and keeps his own pages');
});

test('roles: a new password ends the old one and every open session, for the owner only, and is written nowhere', function () use ($app, $pdo) {
    $owner = signIn($app);
    $page = dash($app, 'GET', '/admin/users')->body;
    foreach (['مراجع شرعي', 'اسمه الحقيقي'] as $w) {
        check(strpos($page, $w) !== false, $w);
    }
    $secret = 'a new long password';
    same(200, dash($app, 'POST', '/admin/users', ['email' => 'r@example.org', 'name' => 'اسم للاختبار', 'password' => 'correct horse battery', 'role' => 'scholar'])->status);
    $id = (int) $pdo->query("SELECT id FROM editor_accounts WHERE email = 'r@example.org'")->fetchColumn();
    $mine = $_SESSION;
    // The other person signs in on another device.
    $app->auth->logout();
    same(200, api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'r@example.org', 'password' => 'correct horse battery'])->status);
    $his = $_SESSION;
    $be = function (array $session) use ($app): void { $app->auth->logout(); session_start(); $_SESSION = $session; };
    $be($mine);
    check(strpos(dash($app, 'GET', '/admin/users')->body, "/admin/users/$id/password") !== false, 'beside each account');
    same(422, dash($app, 'POST', "/admin/users/$id/password", ['password' => 'short'])->status);
    $r = dash($app, 'POST', "/admin/users/$id/password", ['password' => $secret]);
    same([303, false], [$r->status, strpos(json_encode($r->headers) . $r->body, $secret)]);
    $be($his);
    same('/admin/login', dash($app, 'GET', '/admin/start')->headers['Location'] ?? '', 'signed out everywhere');
    foreach (['correct horse battery' => 401, $secret => 200] as $pw => $status) {
        same($status, api($app, 'POST', '/api/v1/admin/login', [], [], ['email' => 'r@example.org', 'password' => $pw])->status);
    }
    throws(ValidationError::class, function () use ($app, $owner) { $app->auth->setPassword($owner, 'taking the account over'); }, 'he is not the owner');
    foreach (['audit_logs', 'editor_accounts', 'dashboard_state'] as $t) {
        check(strpos((string) json_encode($pdo->query("SELECT * FROM $t")->fetchAll()), $secret) === false, "not in $t");
    }
});

test('correcting: an earlier text comes back as a new version, and people get it after an approval', function () use ($app) {
    $uid = makeEditor($app, 'w@example.org');
    $line = ownLine($app);
    seedTopic($app->content);
    $post = newPublished($app->content);
    foreach ([['line', $line, 'text', 'انوِ أن تبدأ يومك بخير.', 'انوِ نصًا ثانيًا.'], ['post', $post, 'body', 'نص تجريبي للمنشور.', 'نص ثانٍ.']] as [$type, $id, $field, $old, $new]) {
        approveAs($app, 'admin', $type, $id);
        $app->texts->forget();
        $app->textEditor->save($type, $id, [$field => $new], $uid);
        approveAs($app, 'admin', $type, $id);
        $app->texts->forget();
        $list = $app->textEditor->versions($type, $id);
        check(count($list) >= 2 && $list[0]['current'] && in_array($new, array_column($list[0]['parts'], 'text'), true), "$type: the newest first");
        $first = end($list); // the oldest
        $app->textEditor->restore($type, $id, $first['version'], $uid);
        same($old, $app->textEditor->fields($type, $id)['values'][$field], "$type is back");
        $t = textOf($app, $type, $id);
        same(['new', true], [$t['state'], $t['pending']], 'and waits for an approval');
        approveAs($app, 'admin', $type, $id);
        same(false, textOf($app, $type, $id)['pending']);
        same($old, $type === 'line' ? array_column(phoneLines($app)['items'], null, 'id')[$id]['extra']['line']['text'] : $app->content->postRow($id)['body']);
        throws(ValidationError::class, function () use ($app, $type, $id, $uid) { $app->textEditor->restore($type, $id, 999999, $uid); }, 'a version that is not his');
    }
});

test('correcting: an ayah is never typed, and a hadith comes from its site under its well-known number', function () use ($app) {
    $uid = makeEditor($app, 'w@example.org');
    $id = ownLine($app);
    $app->texts->forget();
    $typed = ['full_post' => 'قال تعالى: ﴿كلام ليس بآية﴾'];
    throws(ValidationError::class, function () use ($app, $id, $typed, $uid) { $app->textEditor->save('line', $id, $typed, $uid); }, 'typed');
    $app->textEditor->save('line', $id, ['full_post' => '﴿' . Wadhakkir\QuranText::ayah(114, 2) . '﴾'], $uid);
    $asked = [];
    $ed = new Wadhakkir\TextEditor($app->pdo, $app->texts, $app->lines, $app->editorial, $app->content, hadithSite($asked));
    $h = $ed->hadith('صحيح البخاري', '٦٠٢١');
    same([true, '6021', 'نص مصنوع للاختبار، من الموقع.', 'راوٍ للاختبار', 'https://hdith.com/encyclopedia/book/b-1/h/12'], [$h['ok'], $h['number'], $h['text'], $h['narrator'], $h['link']], 'not the one the site itself counts as 6021');
    same(false, $ed->hadith('صحيح البخاري', '777')['ok'], 'the site is silent');
    same(false, $ed->hadith('كتاب آخر', '5')['ok']);
    foreach ($asked as $url) {
        same(0, strpos($url, 'https://hdith.com/'), 'no other site is asked');
    }
    throws(ValidationError::class, function () use ($ed, $uid) { $ed->add('hadith', ['book' => 'صحيح البخاري', 'number' => '777'], $uid); }, 'nothing is added without the text of the site');
    $new = $ed->add('hadith', ['book' => 'صحيح البخاري', 'number' => '6021', 'text' => 'كلام كتبه أحد', 'explanation' => 'شرح للاختبار'], $uid);
    $row = $app->content->hadithRow($new['id']);
    same(['نص مصنوع للاختبار، من الموقع.', 'شرح للاختبار', 'DRAFT'], [$row['text'], $row['explanation'], $row['status']], 'typed words are not taken, and people do not see it yet');
    same($h['link'], textOf($app, 'hadith', $new['id'])['sources'][0]['link']);
    throws(ValidationError::class, function () use ($ed, $uid) { $ed->add('hadith', ['book' => 'صحيح البخاري', 'number' => '6021'], $uid); }, 'twice');
    same('needs_scholar', approveAs($app, 'admin', 'hadith', $new['id'])['result']);
    same('DRAFT', $app->content->hadithRow($new['id'])['status']);
    same('ok', approveAs($app, 'scholar', 'hadith', $new['id'])['result']);
    same('PUBLISHED', $app->content->hadithRow($new['id'])['status']);
});

test('correcting: a text inside the app keeps a proposal for its next version, and its hadith cannot be rewritten', function () use ($app) {
    $uid = makeEditor($app, 's@example.org', 'correct horse battery', 'scholar');
    $public = publicAnswers($app);
    $f = $app->textEditor->fields('fasting', 'rule_1');
    same(['text'], array_column($f['fields'], 'name'), 'only our own words');
    approveAs($app, 'admin', 'fasting', 'rule_1');
    $app->textEditor->save('fasting', 'rule_1', ['text' => 'كلام مقترح للاختبار.', 'evidence' => 'حديث مكتوب باليد'], $uid);
    $t = textOf($app, 'fasting', 'rule_1');
    same([true, true, 'new'], [$t['nextVersionOnly'], $t['pending'], $t['state']]);
    $p = $app->textEditor->proposals();
    same([1, ['كلام مقترح للاختبار.']], [count($p), array_column($p[0]['changes'], 'text')]);
    same($public, publicAnswers($app), 'nothing goes to the phones');
});

test('adding: a post takes a picture, and a text that is almost the same is shown', function () use ($app) {
    seedTopic($app->content);
    $uid = makeEditor($app, 'w@example.org');
    $png = pngFile();
    $new = $app->textEditor->add('post', ['title' => 'منشور بصورة', 'body' => 'نص طويل عن الشكر في كل يوم.', 'file' => ['error' => UPLOAD_ERR_OK, 'tmp_name' => $png, 'name' => 'a.png']], $uid);
    same(1, (int) $app->pdo->query("SELECT COUNT(*) FROM post_attachments WHERE post_id = '{$new['id']}' AND kind = 'IMAGE'")->fetchColumn());
    same('DRAFT', $app->content->postRow($new['id'])['status']);
    same(true, textOf($app, 'post', $new['id'])['isNew']);
    same([$new['id']], array_column($app->textEditor->similar('نص طويل عن الشكر في كل يوم'), 'id'));
    same([], $app->textEditor->similar('كلام لا يشبه شيئًا إطلاقًا هنا مطلقًا سيارات'));
    foreach (['niyyah', 'faidah', 'qawl'] as $kind) {
        $x = $app->textEditor->add($kind, ['text' => "انوِ خيرًا $kind", 'quote' => 'قول للاختبار', 'by' => 'فلان', 'book' => 'كتاب', 'page' => '٥', 'about' => 'الصبر', 'moments' => ['morning']], $uid);
        same([false, 'new'], [textOf($app, 'line', $x['id'])['shown'], textOf($app, 'line', $x['id'])['state']], $kind);
    }
    same(['fits' => true, 'words' => 0, 'message' => 'الطول مناسب للإشعار'], $app->textEditor->length('انوِ الخير'));
    check(!$app->textEditor->length(str_repeat('كلمة ', 30))['fits']);
});

test('the simple dashboard: its letters come from this site, scripts need the nonce, and the old addresses still open', function () use ($app) {
    foreach (['ibm_plex_sans_arabic_regular.ttf', 'ibm_plex_sans_arabic_medium.ttf', 'hafs_20.ttf', 'wazaker_naskh.ttf', 'reader.css'] as $f) {
        same(200, dash($app, 'GET', "/admin/assets/$f")->status, $f);
    }
    check(dash($app, 'GET', '/admin/assets/../.env')->status !== 200 && dash($app, 'GET', '/admin/assets/reader.js.map')->status !== 200);
    $app->auth->logout(); // the account of an earlier test
    same('/admin/login', dash($app, 'GET', '/admin/start')->headers['Location'], 'signed out');
    signIn($app);
    $r = dash($app, 'GET', '/admin/start');
    $csp = $r->headers['Content-Security-Policy'];
    check(strpos($csp, "default-src 'none'") === 0 && strpos($csp, "font-src 'self'") !== false && strpos($csp, "frame-ancestors 'none'") !== false && strpos($csp, 'http') === false, $csp);
    same(substr_count($r->body, '<script'), substr_count($r->body, '<script nonce="'), 'no script without it');
    same('/admin/start', dash($app, 'GET', '/admin')->headers['Location']);
    $old = ['home', 'more', 'lines', 'lines/check', 'names', 'intentions', 'slots', 'bulk', 'tasks', 'topics', 'posts', 'archived', 'deleted', 'hadith', 'media', 'audit', 'users', 'app', 'quran', 'worship-import', 'e/worship', 'e/template', 'e/combo', 'e/pool', 'e/benefit'];
    $advanced = dash($app, 'GET', '/admin/advanced')->body . dash($app, 'GET', '/admin/more')->body;
    foreach ($old as $p) {
        same(200, dash($app, 'GET', "/admin/$p")->status, $p);
        check($p === 'e/pool' || $p === 'e/benefit' || strpos($advanced, "href=\"/admin/$p\"") !== false, "$p can be found from «صفحات متقدمة»");
    }
});

test('the simple dashboard: «مراجع شرعي» adds, corrects, approves, reports and goes back, with the pages alone', function () use ($app) {
    signIn($app, 'scholar', 's@example.org');
    $to = function (Wadhakkir\Response $r): array {
        same(303, $r->status, strip_tags($r->body));
        parse_str((string) parse_url($r->headers['Location'], PHP_URL_QUERY), $q);
        return $q;
    };
    $q = $to(dash($app, 'POST', '/admin/add/niyyah', ['text' => 'انوِ أن تبدأ يومك بخير.', 'moments' => ['morning'], 'asked' => '1', 'origin' => 'own']));
    $key = $q['t'];
    [, $id] = explode(':', $key);
    $press = function () use ($app, $key, $id, $to): array {
        $page = dash($app, 'GET', '/admin/read', [], ['t' => $key, 'one' => '1'])->body;
        check((bool) preg_match('/name="fingerprint" value="([0-9a-f]{64})"/', $page, $m), 'the page carries the fingerprint');
        check(strpos($page, ' checked') === false, 'the checks start empty');
        return $to(dash($app, 'POST', '/admin/read', ['t' => $key, 'one' => '1', 'fingerprint' => $m[1], 'do' => 'approve', 'checks' => array_fill_keys(ALL_CHECKS, '1')]));
    };
    $phone = function () use ($app, $id): ?string { return array_column(phoneLines($app)['items'], null, 'id')[$id]['extra']['line']['text'] ?? null; };
    same(null, $phone());
    same('approved', $press()['what']);
    same('انوِ أن تبدأ يومك بخير.', $phone());
    $to(dash($app, 'POST', '/admin/change', ['t' => $key, 'one' => '1', 'text' => 'انوِ أن تختم يومك بخير.', 'shown' => '1']));
    same(['انوِ أن تبدأ يومك بخير.', 'new'], [$phone(), textOf($app, 'line', $id)['state']], 'people keep the old words until he approves');
    $press();
    same('انوِ أن تختم يومك بخير.', $phone());
    preg_match_all('/name="version" value="(\d+)"/', dash($app, 'GET', '/admin/older', [], ['t' => $key])->body, $m);
    $to(dash($app, 'POST', '/admin/older', ['t' => $key, 'one' => '1', 'version' => end($m[1])]));
    $press();
    same('انوِ أن تبدأ يومك بخير.', $phone(), 'back to the old words');
    $to(dash($app, 'POST', '/admin/wrong', ['t' => $key, 'one' => '1', 'wrong' => 'words', 'note' => 'ملاحظة للاختبار']));
    same('mistake', textOf($app, 'line', $id)['state']);
    signIn($app);
    check(strpos(dash($app, 'GET', '/admin/start')->body, '/admin/mistakes') !== false && strpos(dash($app, 'GET', '/admin/mistakes')->body, 'ملاحظة للاختبار') !== false, 'the owner sees it');
    $to(dash($app, 'POST', '/admin/mistakes', ['t' => $key]));
    same([], $app->approvals->mistakes());
});

test('correcting: another ayah takes the place of the old one, among the sources and in the post, and no other word moves', function () use ($app) {
    withLines($app);
    $uid = makeEditor($app, 'w@example.org');
    $raw = function (string $id) use ($app): array { return $app->editorial->row($id)['data']; };
    $ayah = Wadhakkir\QuranText::ayah(2, 163);
    // A line that is an ayah, and one in our own words that stands on an ayah.
    foreach (['np_005_sahar_istighfar', 'ap_istighfar'] as $id) {
        $app->texts->forget();
        $was = $raw($id);
        check(in_array('ayah', array_column($app->textEditor->fields('line', $id)['fields'], 'type'), true), "$id offers its ayah");
        preg_match('/^(\d+):(\d+)/', $was['sources'][0]['ref'], $ref);
        $app->textEditor->save('line', $id, ['surah' => $ref[1], 'ayah' => $ref[2], 'title' => $was['title']], $uid);
        same([$was['sources'], $was['full_post']], [$raw($id)['sources'], $raw($id)['full_post']], "$id: the form sends the ayah that is already there");
        $r = $app->textEditor->save('line', $id, ['surah' => '2', 'ayah' => '١٦٣'], $uid);
        same('', $r['notice']);
        $now = $raw($id);
        same([count($was['sources']), '2:163', $ayah . ' ﴿163﴾'], [count($now['sources']), $now['sources'][0]['ref'], $now['sources'][0]['text']], $id);
        same(str_replace('﴿' . $was['sources'][0]['text'] . '﴾ [' . $was['sources'][0]['citation'] . ']', "﴿$ayah ﴿163﴾﴾ [سورة البقرة، الآية 163]", $was['full_post']), $now['full_post'], "$id: the post");
        check($now['full_post'] !== $was['full_post']);
        same($was['extra']['line']['text'], $now['extra']['line']['text']);
        same('needs_scholar', approveAs($app, 'admin', 'line', $id)['result'], "$id: also a line in our own words waits, for its ayah changed");
        $app->textEditor->save('line', $id, ['surah' => '4', 'ayah' => '103', 'from' => '1', 'to' => '1'], $uid);
        $part = Wadhakkir\QuranText::parts(4, 103)[1];
        check(strpos($raw($id)['full_post'], "﴿{$part}﴾ [سورة النساء، الآية 103]") !== false && strpos($raw($id)['full_post'], $ayah) === false, "$id: from this word to that one");
    }
    // The old quotation is not in the post in its own words: the post stays, and the person is told.
    $id = 'int_prayer_obey';
    $row = $app->editorial->row($id);
    $app->editorial->save($id, ['full_post' => 'منشور بلا اقتباس.'] + $row['data'], null, (int) $row['version']);
    $app->texts->forget();
    $r = $app->textEditor->save('line', $id, ['surah' => '2', 'ayah' => '163'], $uid);
    check($r['notice'] !== '' && strpos($r['notice'], 'المنشور') !== false);
    same(['منشور بلا اقتباس.', '2:163', 1], [$raw($id)['full_post'], $raw($id)['sources'][0]['ref'], count($raw($id)['sources'])]);
    throws(ValidationError::class, function () use ($app, $id, $uid) { $app->textEditor->save('line', $id, ['surah' => '2', 'ayah' => '999'], $uid); }, 'no such ayah');
});

test('correcting: a line keeps the words, the narrator and the address of the hadith that was fetched', function () use ($app) {
    withLines($app);
    $uid = makeEditor($app, 'w@example.org');
    $lines = new Wadhakkir\LineBook($app->pdo, $app->editorial, $app->content);
    $book = new Wadhakkir\TextBook($app->pdo, $lines, $app->editorial, $app->content);
    $ed = new Wadhakkir\TextEditor($app->pdo, $book, $lines, $app->editorial, $app->content, hadithSite());
    $chosen = ['book' => 'صحيح البخاري', 'number' => '6021', 'text' => null];
    foreach (['pb_003_best_deed', null] as $id) {
        if ($id === null) { // a line in our own words that stands on a hadith
            foreach ($lines->all() as $l) {
                if (Wadhakkir\LineBook::origin($l['work']) === 'own' && ($app->editorial->row($l['id'])['data']['sources'][0]['type'] ?? '') === 'hadith') {
                    $id = $l['id'];
                    break;
                }
            }
        }
        check(in_array('hadith', array_column($ed->fields('line', $id)['fields'], 'type'), true), "$id offers its hadith");
        $was = $app->editorial->row($id)['data'];
        $r = $ed->save('line', $id, ['book' => 'صحيح البخاري', 'number' => '٦٠٢١'], $uid);
        $now = $app->editorial->row($id)['data'];
        $s = $now['sources'][0];
        same([count($was['sources']), 'صحيح البخاري (6021)', 'نص مصنوع للاختبار، من الموقع.', 'راوٍ للاختبار', 'https://hdith.com/encyclopedia/book/b-1/h/12'], [count($now['sources']), $s['citation'], $s['text'], $s['narrator'], $s['url']], $id);
        check(!isset($s['second_source']) && !isset($s['grader']) && strpos(json_encode($s), 'dorar') === false, 'nothing of the old hadith, and no gradings from elsewhere');
        same($was['full_post'], $now['full_post'], 'a quotation inside a sentence is not touched');
        check($r['notice'] !== '', 'and the person is told');
        same($s['url'], $book->get('line', $id)['sources'][0]['link'], '«افتح المصدر»');
        same('needs_scholar', approveAs($app, 'admin', 'line', $id)['result']);
    }
    $new = $ed->add('niyyah', ['text' => 'انوِ خيرًا.', 'origin' => 'hadith', 'moments' => ['morning'], 'full_post' => "انوِ خيرًا.\n\n«نص مصنوع للاختبار، من الموقع.» [صحيح البخاري (6021)]"] + $chosen, $uid);
    same('https://hdith.com/encyclopedia/book/b-1/h/12', $book->get('line', $new['id'])['sources'][0]['link']);
});

test('the simple dashboard: what the reader is told has plain words, and the first and the failed pages have large letters', function () use ($app) {
    $uid = signIn($app);
    $bad = '/مسودة|انشر|[يت]ُنشر|أرشف|قالب|تركيبة|مزامنة|معر[ّ]?ف|سطر رقم|[A-Za-z]/u';
    $long = ownLine($app, 'انوِ ' . str_repeat('الخير ', 32));
    $short = ownLine($app, 'انوِ خيرًا.', ['short' => str_repeat('خير ', 20)]);
    $said = [];
    foreach ([$long, $short] as $id) {
        try {
            $app->approvals->approve('line', $id, textOf($app, 'line', $id)['fingerprint'], ALL_CHECKS, $uid);
        } catch (ValidationError $e) {
            $said[] = $e->getMessage();
        }
        same('new', textOf($app, 'line', $id)['state'], 'nothing is half done');
    }
    same(2, count($said));
    check(strpos($said[0], 'أطول من مساحة الإشعار') !== false, $said[0]);
    foreach ([['switchLine', $long, true], ['publish', 'nothing_here', null]] as [$do, $id, $on]) {
        try {
            $on === null ? $app->lines->publish($id, $uid) : $app->lines->switchLine($id, true, $uid);
        } catch (ValidationError $e) {
            $said[] = $e->getMessage();
        }
    }
    $empty = ['extra' => ['line' => ['type' => 'qawl', 'moments' => []]], 'contentType' => 'scholarly_explanation', 'sources' => []];
    $said = array_merge($said, Wadhakkir\LineBook::missing($empty), Wadhakkir\LineBook::missing(['contentType' => 'hadith', 'extra' => ['line' => ['type' => 'faidah', 'moments' => ['at']]]] + $empty),
        Wadhakkir\LineBook::missing(['extra' => ['line' => ['type' => 'name', 'moments' => ['at']]]] + $empty));
    foreach ($said as $s) {
        same(0, preg_match($bad, $s), $s);
    }
    $failed = dash($app, 'POST', '/admin/read', ['_csrf' => 'x']);
    $app->auth->logout();
    foreach ([$failed, dash($app, 'GET', '/admin/login')] as $r) {
        check(strpos($r->body, '<body class="plain">') !== false && strpos($r->body, 'body.plain,.plain *{font-size:1.125rem}') !== false, 'letters of 18 px or more');
        same(0, preg_match('/font-weight:([6-9]00|bold)(?! 900)/', (string) preg_replace('/@font-face\{[^}]*\}/', '', $r->body)), 'no weight above 500');
    }
});

fwrite(STDOUT, "\n{$GLOBALS['passes']} passed, {$GLOBALS['failures']} failed\n");
exit($GLOBALS['failures'] === 0 ? 0 : 1);
