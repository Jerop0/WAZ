<?php
declare(strict_types=1);

// READ-ONLY duplicate audit of the content database. Changes nothing; prints a report.
// A "duplicate" here is a candidate for review only: two posts with the same text may be intentionally
// separate (e.g. the same hadith used in two topics) and are NEVER merged automatically.
// Usage: WADHAKKIR_ENV=/srv/wadhakkir/.env php bin/audit-duplicates.php
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\Db;
use Wadhakkir\Env;

$pdo = Db::connect(Env::load());
$out = static function (string $s): void { fwrite(STDOUT, $s . "\n"); };
$norm = static function (string $s): string {
    $s = preg_replace('/[\x{064B}-\x{0652}\x{0670}\x{0640}]/u', '', $s) ?? $s;
    $s = strtr($s, ['أ' => 'ا', 'إ' => 'ا', 'آ' => 'ا', 'ة' => 'ه', 'ى' => 'ي']);
    return trim(preg_replace('/[\s\p{P}]+/u', ' ', strip_tags($s)) ?? $s);
};

$posts = $pdo->query("SELECT post_id, topic_id, section, status, title, body, legacy_local_id, created_at FROM posts ORDER BY created_at, post_id")->fetchAll();
$out('posts: ' . count($posts) . ' (' . count(array_filter($posts, static fn ($p) => $p['status'] === 'PUBLISHED')) . ' published)');

// 1. Identity: one row per post id and per legacy id (schema keys; checked anyway).
$ids = array_count_values(array_column($posts, 'post_id'));
$legacy = array_count_values(array_filter(array_map(static fn ($p) => $p['legacy_local_id'], $posts), static fn ($v) => $v !== null));
$out('posts adopting a bundled app row (legacy_local_id): ' . count($legacy));
$out('duplicate post_id: ' . count(array_filter($ids, static fn ($n) => $n > 1)) . '; duplicate legacy_local_id: ' . count(array_filter($legacy, static fn ($n) => $n > 1)));

// 2. Same title among live posts (candidates only).
$groups = [];
foreach ($posts as $p) {
    if ($p['status'] === 'DELETED') {
        continue;
    }
    $groups['title:' . $norm((string) $p['title'])][] = $p;
    $groups['body:' . md5($norm((string) $p['body']))][] = $p;
}
$n = 0;
foreach ($groups as $key => $g) {
    if (count($g) < 2 || ($key === 'body:' . md5(''))) {
        continue;
    }
    $n++;
    $out('');
    $out('candidate (' . (strpos($key, 'title:') === 0 ? 'same title' : 'same body') . '):');
    foreach ($g as $p) {
        $out(sprintf('  %s  %-9s %-9s topic=%s legacy=%s created=%s  «%s»', $p['post_id'], $p['section'], $p['status'],
            $p['topic_id'], $p['legacy_local_id'] ?? '-', $p['created_at'], mb_substr((string) $p['title'], 0, 50)));
    }
}
$out('');
$out('candidate groups: ' . $n);

// 3. Change feed: one row per revision (pagination is keyed on it).
$dupRev = (int) $pdo->query('SELECT COUNT(*) FROM (SELECT revision FROM content_changes GROUP BY revision HAVING COUNT(*) > 1) d')->fetchColumn();
$out('duplicate change revisions: ' . $dupRev);
$dupEvt = (int) $pdo->query('SELECT COUNT(*) FROM (SELECT event_id FROM repost_events GROUP BY event_id HAVING COUNT(*) > 1) d')->fetchColumn();
$out('duplicate repost event ids: ' . $dupEvt);
