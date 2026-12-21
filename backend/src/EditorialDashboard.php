<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * Dashboard pages of the editorial catalog (home, templates, intentions, names, benefits, history,
 * bulk actions, preview) and of editor accounts. Rendered inside Dashboard's layout; Dashboard has
 * already verified the session and the CSRF token of every POST before any route here runs.
 * Publishing, unpublishing, archiving a published item and account management require the admin role.
 */
final class EditorialDashboard
{
    /** @var Editorial */
    private $ed;
    /** @var ContentService */
    private $content;
    /** @var Auth */
    private $auth;
    /** @var callable(string,string,int):Response */
    private $page;
    /** @var callable():string */
    private $csrf;
    /** @var \PDO */
    private $pdo;

    public function __construct(Editorial $ed, ContentService $content, Auth $auth, \PDO $pdo, callable $page, callable $csrf)
    {
        $this->ed = $ed;
        $this->content = $content;
        $this->auth = $auth;
        $this->pdo = $pdo;
        $this->page = $page;
        $this->csrf = $csrf;
    }

    private static function h($v): string
    {
        return htmlspecialchars((string) $v, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
    }

    private function page(string $title, string $body, int $status = 200): Response
    {
        return ($this->page)($title, $body, $status);
    }

    private function csrf(): string
    {
        return ($this->csrf)();
    }

    private function forbidden(): Response
    {
        return $this->page('غير مسموح', '<p class="err">هذا الإجراء يحتاج صلاحية المراجع (مدير). اطلب من مدير اللوحة نشره.</p>', 403);
    }

    /** @return Response|null null when the path is not one of these pages */
    public function route(Request $req, string $path, int $uid): ?Response
    {
        $m = [];
        if ($path === '/admin/home' && $req->method === 'GET') {
            return $this->home();
        }
        if ($path === '/admin/users') {
            return $this->auth->can('admin') ? $this->users($req, $uid) : $this->forbidden();
        }
        if (preg_match('#^/admin/users/(\d+)/(toggle|role)$#', $path, $m) && $req->method === 'POST') {
            return $this->auth->can('admin') ? $this->userAction((int) $m[1], $m[2], $req, $uid) : $this->forbidden();
        }
        if ($path === '/admin/worship-import') {
            return $this->auth->can('admin') ? $this->worshipImport($req, $uid) : $this->forbidden();
        }
        if (!preg_match('#^/admin/e/([a-z]+)(?:/([a-z0-9_]{3,64}))?(?:/([a-z]+))?$#', $path, $m) || !EditorialSchema::isKind($m[1])) {
            return null;
        }
        $kind = $m[1];
        $id = $m[2] ?? '';
        $action = $m[3] ?? '';
        if ($id === '' && $req->method === 'GET') {
            return $this->listPage($kind, $req);
        }
        if ($id === 'new' && $req->method === 'GET') {
            return $this->form($kind, null, $req);
        }
        if ($id === 'bulk' && $req->method === 'POST') {
            return $this->bulk($kind, $req, $uid);
        }
        if ($id === '' && $req->method === 'POST') {
            $want = (string) ($req->post['action'] ?? 'draft');
            if ($want === 'publish' && !$this->auth->can('admin')) {
                return $this->forbidden();
            }
            $newId = $this->ed->create($kind, $req->post, $uid);
            $saved = 'draft';
            if ($want === 'review') {
                $this->ed->submitForReview($newId, $uid);
                $saved = 'review';
            } elseif ($want === 'publish') {
                $this->ed->publish($newId, $uid);
                $saved = 'published';
            }
            return Response::redirect('/admin/e/' . $kind . '/' . $newId . '?saved=' . $saved);
        }
        $row = $this->ed->row($id);
        if ($row === null || $row['kind'] !== $kind) {
            return $this->page('غير موجود', '<p class="err">العنصر غير موجود.</p>', 404);
        }
        if ($action === '' && $req->method === 'GET') {
            return $this->form($kind, $row, $req);
        }
        if ($action === 'history' && $req->method === 'GET') {
            return $this->historyPage($row);
        }
        if ($req->method !== 'POST') {
            return null;
        }
        $admin = $this->auth->can('admin');
        $base = '/admin/e/' . $kind . '/' . $id;
        switch ($action) {
            case '':
                $want = (string) ($req->post['action'] ?? 'save');
                if ($want === 'publish' && !$admin) {
                    return $this->forbidden();
                }
                $this->ed->save($id, $req->post, $uid, (int) ($req->post['_version'] ?? 0));
                if ($want === 'review' && $this->ed->row($id)['status'] === 'DRAFT') {
                    $this->ed->submitForReview($id, $uid);
                    return Response::redirect($base . '?saved=review');
                }
                if ($want === 'publish') {
                    $this->ed->publish($id, $uid);
                    return Response::redirect($base . '?saved=published');
                }
                return Response::redirect($base . '?saved=draft');
            case 'publish':
                if (!$admin) {
                    return $this->forbidden();
                }
                $this->ed->publish($id, $uid);
                return Response::redirect($base . '?saved=published');
            case 'unpublish':
                if (!$admin) {
                    return $this->forbidden();
                }
                $this->ed->unpublish($id, $uid);
                return Response::redirect($base . '?saved=unpublished');
            case 'review':
                $this->ed->submitForReview($id, $uid);
                return Response::redirect($base . '?saved=review');
            case 'archive':
                if ($row['status'] === 'PUBLISHED' && !$admin) {
                    return $this->forbidden();
                }
                $this->ed->archive($id, $uid);
                return Response::redirect($base . '?saved=archived');
            case 'restore':
                $this->ed->restore($id, $uid);
                return Response::redirect($base . '?saved=restored');
            case 'duplicate':
                $copy = $this->ed->duplicate($id, $uid);
                return Response::redirect('/admin/e/' . $kind . '/' . $copy . '?saved=duplicated');
            case 'rollback':
                $this->ed->rollback($id, (int) ($req->post['version_id'] ?? 0), $uid);
                return Response::redirect($base . '?saved=rolledback');
        }
        return null;
    }

    // ---- home -----------------------------------------------------------------------------------

    private function home(): Response
    {
        $posts = ['PUBLISHED' => 0, 'DRAFT' => 0, 'ARCHIVED' => 0];
        foreach ($this->pdo->query('SELECT status, COUNT(*) n FROM posts GROUP BY status')->fetchAll() as $r) {
            $posts[$r['status']] = (int) $r['n'];
        }
        $scheduled = (int) $this->pdo->query("SELECT COUNT(*) FROM scheduled_publications WHERE status = 'pending'")->fetchColumn();
        $failedUploads = (int) $this->pdo->query("SELECT COUNT(*) FROM upload_sessions WHERE status = 'failed'")->fetchColumn();
        $manifest = $this->content->manifest();
        $catalogRow = $this->pdo->query('SELECT revision, updated_at FROM catalog_state WHERE id = 1')->fetch();
        $counts = $this->ed->counts();
        $broken = $this->ed->brokenPublished();

        $card = function (string $label, $value, string $href = '', string $sub = ''): string {
            $inner = '<span class="klabel">' . self::h($label) . '</span><b class="kval">' . self::h($value) . '</b>' . ($sub !== '' ? '<span class="ksub">' . self::h($sub) . '</span>' : '');
            return $href !== '' ? '<a class="kpi" href="' . self::h($href) . '">' . $inner . '</a>' : '<div class="kpi">' . $inner . '</div>';
        };
        $out = '<div class="pagehead"><div><h2>الرئيسية</h2><p class="sub">أرقام فعلية من قاعدة بيانات المحتوى.</p></div>'
            . '<div class="actbar"><a class="btn" href="/admin/e/template/new">قالب إشعار جديد</a><a class="btn ghost" href="/admin/posts/new">منشور جديد</a></div></div>';
        $out .= '<h3>المنشورات</h3><div class="kpis">'
            . $card('منشورة', $posts['PUBLISHED'], '/admin?status=PUBLISHED')
            . $card('مسودات', $posts['DRAFT'], '/admin?status=DRAFT')
            . $card('مؤرشفة', $posts['ARCHIVED'], '/admin/archived')
            . $card('مجدولة للنشر', $scheduled)
            . $card('رفع فشل', $failedUploads, '', $failedUploads ? 'أعد رفع الملف من المنشور' : '')
            . '</div>';
        $out .= '<h3>المحتوى التحريري</h3><div class="table-wrap"><table><tr><th>القسم</th><th>منشور</th><th>تعديلات لم تُنشر</th><th>بانتظار المراجعة</th><th>مسودة</th><th>مؤرشف</th></tr>';
        foreach (EditorialSchema::KINDS as $k => $meta) {
            $c = $counts[$k];
            $u = '/admin/e/' . $k;
            $out .= '<tr><td><a href="' . $u . '">' . self::h($meta['plural']) . '</a></td><td>' . $c['PUBLISHED'] . '</td><td>' . $c['pending']
                . '</td><td><a href="' . $u . '?status=REVIEW">' . $c['REVIEW'] . '</a></td><td><a href="' . $u . '?status=DRAFT">' . $c['DRAFT']
                . '</a></td><td><a href="' . $u . '?status=ARCHIVED">' . $c['ARCHIVED'] . '</a></td></tr>';
        }
        $out .= '</table></div>';
        $out .= '<h3>المزامنة</h3><div class="kpis">'
            . $card('إصدار المنشورات', $manifest['revision'], '', 'آخر تغيير ' . substr((string) $manifest['updatedAt'], 0, 16))
            . $card('إصدار المحتوى التحريري', (int) $catalogRow['revision'], '', 'آخر نشر ' . substr((string) $catalogRow['updated_at'], 0, 16) . ' UTC')
            . '</div><p class="hint">يصل كل ما يُنشر إلى التطبيق في أول مزامنة ناجحة (كل ١٥ دقيقة تقريبًا مع اتصال). لا يرى الخادم أجهزة المستخدمين، لذلك لا تُعرض أرقام عنها.</p>';
        if ($broken) {
            $out .= '<h3>روابط تحتاج انتباهًا</h3><div class="card danger-card"><p class="sub">عناصر منشورة ترتبط بمحتوى لم يعد منشورًا. التطبيق يتجاهل الرابط المكسور ويعرض التذكير دونه.</p><ul>';
            foreach ($broken as $b) {
                $out .= '<li><a href="/admin/e/' . self::h($b['kind']) . '/' . self::h($b['item_id']) . '">' . self::h($b['title']) . '</a>: ' . self::h(implode(' ', $b['problems'])) . '</li>';
            }
            $out .= '</ul></div>';
        }
        return $this->page('الرئيسية', $out);
    }

    // ---- list -----------------------------------------------------------------------------------

    private function listPage(string $kind, Request $req): Response
    {
        $meta = EditorialSchema::KINDS[$kind];
        $status = (string) ($req->query['status'] ?? '');
        $q = trim((string) ($req->query['q'] ?? ''));
        $occasion = (string) ($req->query['occasion'] ?? '');
        $context = (string) ($req->query['context'] ?? '');
        $category = (string) ($req->query['category'] ?? '');
        $page = max(1, (int) ($req->query['page'] ?? 1));
        $filters = ['q' => $q, 'status' => $status, 'occasion' => $occasion, 'context' => $context, 'category' => $category];
        $res = $this->ed->search($kind, $filters, $page, 25);
        $qs = function (array $over) use ($kind, $status, $q, $occasion, $context, $category, $page): string {
            $p = array_merge(['status' => $status, 'q' => $q, 'occasion' => $occasion, 'context' => $context, 'category' => $category, 'page' => $page], $over);
            $p = array_filter($p, function ($v) { return $v !== '' && $v !== 1; });
            return '/admin/e/' . $kind . ($p ? '?' . http_build_query($p) : '');
        };
        $out = '<div class="pagehead"><div><h2>' . self::h($meta['plural']) . '</h2><p class="sub">' . $res['total'] . ' عنصر</p></div>'
            . '<a class="btn" href="/admin/e/' . $kind . '/new">إضافة ' . self::h($meta['label']) . '</a></div>';
        $out .= '<div class="toolbar"><div class="tabs">';
        foreach (['' => 'الكل', 'PUBLISHED' => 'منشور', 'REVIEW' => 'بانتظار المراجعة', 'DRAFT' => 'مسودة', 'ARCHIVED' => 'مؤرشف'] as $s => $label) {
            $out .= '<a class="tab' . ($status === $s ? ' on' : '') . '" href="' . self::h($qs(['status' => $s, 'page' => 1])) . '">' . $label . '</a>';
        }
        $out .= '</div><form class="search inline" method="get" action="/admin/e/' . $kind . '">'
            . '<input type="search" name="q" value="' . self::h($q) . '" placeholder="ابحث في النصوص">';
        if ($kind === 'template') {
            $out .= $this->selectHtml('occasion', ['' => 'كل المناسبات'] + EditorialSchema::OCCASIONS, $occasion);
        } elseif ($kind === 'combo') {
            $out .= $this->selectHtml('occasion', ['' => 'كل المناسبات'] + EditorialSchema::COMBO_OCCASIONS, $occasion);
        } elseif ($kind === 'worship') {
            $out .= $this->selectHtml('category', ['' => 'كل الأقسام'] + EditorialSchema::WORSHIP_CATEGORIES, $category);
        } elseif ($kind === 'pool') {
            // no extra filter
        } else {
            $out .= $this->selectHtml('context', ['' => 'كل السياقات'] + EditorialSchema::CONTEXTS, $context);
        }
        $out .= ($status !== '' ? '<input type="hidden" name="status" value="' . self::h($status) . '">' : '') . '<button class="secondary">بحث</button></form></div>';
        if (!$res['rows']) {
            $out .= '<div class="empty">لا توجد عناصر مطابقة.' . ($q !== '' || $occasion !== '' || $context !== '' || $category !== '' ? ' <a href="/admin/e/' . $kind . '">إلغاء التصفية</a>' : '') . '</div>';
            return $this->page($meta['plural'], $out);
        }
        $out .= '<form method="post" action="/admin/e/' . $kind . '/bulk">' . $this->csrf()
            . '<ul class="posts">';
        foreach ($res['rows'] as $r) {
            $d = $r['data'];
            if ($kind === 'worship') {
                $sub = (EditorialSchema::WORSHIP_CATEGORIES[$d['category']] ?? '') . ' · ' . (EditorialSchema::CONTENT_TYPES[$d['content_type']] ?? '')
                    . ' · ' . (EditorialSchema::REVIEW_STATES[$d['review_state']] ?? '') . ' — ' . $d['notification_short'];
            } elseif ($kind === 'pool') {
                $sub = count((array) $d['members']) . ' عنصر';
            } elseif ($kind === 'combo') {
                $sub = (EditorialSchema::COMBO_OCCASIONS[$d['occasion']] ?? '') . ' · ' . ($d['prayers'] ? implode('، ', array_map(function ($p) { return EditorialSchema::PRAYERS[$p]; }, $d['prayers'])) : 'الكل') . ' — ' . $d['body'];
            } else {
            $sub = $kind === 'template'
                ? (EditorialSchema::OCCASIONS[$d['occasion']] ?? '') . ' · ' . ($d['prayers'] ? implode('، ', array_map(function ($p) { return EditorialSchema::PRAYERS[$p]; }, $d['prayers'])) : 'كل الصلوات') . ' — ' . $d['body']
                : ($kind === 'name' ? $d['meaning'] : implode('، ', array_map(function ($c) { return EditorialSchema::CONTEXTS[$c] ?? $c; }, (array) ($d['contexts'] ?? []))));
            }
            $out .= '<li><label class="check"><input type="checkbox" name="ids[]" value="' . self::h($r['item_id']) . '" aria-label="تحديد"></label>'
                . '<a href="/admin/e/' . $kind . '/' . self::h($r['item_id']) . '"><div class="ptitle">' . self::h($r['title']) . '</div><div class="psnip">' . self::h($sub) . '</div></a>'
                . '<div class="pmeta">' . $this->statusPill($r) . '<span>' . self::h(substr((string) $r['updated_at'], 0, 10)) . '</span></div></li>';
        }
        $scope = '';
        foreach ($filters as $k => $v) {
            $scope .= '<input type="hidden" name="f_' . $k . '" value="' . self::h($v) . '">';
        }
        $out .= '</ul><div class="actbar bulkbar"><span class="sub">على المحدد:</span>'
            . '<label class="check"><input type="checkbox" name="scope" value="all"> كل النتائج المطابقة (' . (int) $res['total'] . ')</label>' . $scope
            . '<button class="secondary" name="bulk" value="review">إرسال للمراجعة</button>'
            . ($this->auth->can('admin') ? '<button class="secondary" name="bulk" value="publish">نشر (تفعيل)</button><button class="secondary" name="bulk" value="unpublish">إلغاء النشر (تعطيل)</button>' : '')
            . '<button class="danger" name="bulk" value="archive">أرشفة</button></div></form>';
        $pages = (int) ceil($res['total'] / 25);
        if ($pages > 1) {
            $out .= '<div class="pager">' . ($page > 1 ? '<a class="btn small ghost" href="' . self::h($qs(['page' => $page - 1])) . '">السابق</a>' : '')
                . '<span>صفحة ' . $page . ' من ' . $pages . '</span>'
                . ($page < $pages ? '<a class="btn small ghost" href="' . self::h($qs(['page' => $page + 1])) . '">التالي</a>' : '') . '</div>';
        }
        return $this->page($meta['plural'], $out);
    }

    private function bulk(string $kind, Request $req, int $uid): Response
    {
        $ids = array_values(array_filter(array_map('strval', (array) ($req->post['ids'] ?? [])), function ($v) { return (bool) preg_match('/^[a-z0-9_]{3,64}$/', $v); }));
        $action = (string) ($req->post['bulk'] ?? '');
        $labels = ['publish' => 'نشر', 'archive' => 'أرشفة', 'review' => 'إرسال للمراجعة', 'unpublish' => 'إلغاء نشر'];
        if (!isset($labels[$action])) {
            throw new ValidationError('اختر إجراءً.');
        }
        if (($req->post['scope'] ?? '') === 'all') {
            $f = [];
            foreach (['q', 'status', 'occasion', 'context', 'category'] as $k) {
                $f[$k] = (string) ($req->post['f_' . $k] ?? '');
            }
            $ids = $this->ed->allIds($kind, $f);
        }
        if (!$ids) {
            throw new ValidationError('لم تحدد أي عنصر.');
        }
        if ($action === 'unpublish' && !$this->auth->can('admin')) {
            return $this->forbidden();
        }
        if ($action !== 'review' && !$this->auth->can('admin')) {
            $published = array_filter($ids, function ($id) { $r = $this->ed->row($id); return $r !== null && $r['status'] === 'PUBLISHED'; });
            if ($action === 'publish' || $published) {
                return $this->forbidden();
            }
        }
        if (($req->post['confirmed'] ?? '') !== '1') {
            $list = '';
            $hidden = '';
            foreach ($ids as $id) {
                $r = $this->ed->row($id);
                if ($r === null || $r['kind'] !== $kind) {
                    continue;
                }
                $list .= '<li>' . self::h($r['title']) . ' — ' . $this->statusPill($r) . '</li>';
                $hidden .= '<input type="hidden" name="ids[]" value="' . self::h($id) . '">';
            }
            $body = '<div class="card"><p>سيتم ' . $labels[$action] . ' هذه العناصر (' . count($ids) . '):</p><ul>' . $list . '</ul>'
                . ($action === 'archive' ? '<p class="note">الأرشفة تُخفي العنصر من التطبيق في المزامنة التالية. يمكن استعادته لاحقًا.</p>' : '')
                . '<form method="post" action="/admin/e/' . $kind . '/bulk" class="actbar">' . $this->csrf() . $hidden
                . '<input type="hidden" name="bulk" value="' . self::h($action) . '"><input type="hidden" name="confirmed" value="1">'
                . '<button class="' . ($action === 'archive' ? 'dangerfill' : '') . '">تأكيد ' . $labels[$action] . '</button><a class="btn ghost" href="/admin/e/' . $kind . '">إلغاء</a></form></div>';
            return $this->page('تأكيد الإجراء الجماعي', $body);
        }
        $r = $this->ed->bulk($action, $ids, $uid);
        $body = '<p class="ok">تم ' . $labels[$action] . ' ' . count($r['done']) . ' عنصر.</p>';
        if ($r['failed']) {
            $body .= '<div class="err"><p>تعذّر تنفيذ الإجراء على:</p><ul>';
            foreach ($r['failed'] as $id => $msg) {
                $row = $this->ed->row($id);
                $body .= '<li>' . self::h($row['title'] ?? $id) . ': ' . self::h($msg) . '</li>';
            }
            $body .= '</ul></div>';
        }
        return $this->page('نتيجة الإجراء الجماعي', $body . '<p><a href="/admin/e/' . $kind . '">العودة إلى القائمة</a></p>');
    }

    // ---- editor ---------------------------------------------------------------------------------

    /** @param array<string,mixed>|null $row */
    private function form(string $kind, ?array $row, Request $req): Response
    {
        $meta = EditorialSchema::KINDS[$kind];
        $data = $row['data'] ?? [];
        $admin = $this->auth->can('admin');
        $id = (string) ($row['item_id'] ?? '');
        $action = $row === null ? '/admin/e/' . $kind : '/admin/e/' . $kind . '/' . $id;
        $savedMsgs = [
            'draft' => 'حُفظت المسودة. لن يراها المستخدمون حتى تُنشر.', 'review' => 'أُرسل العنصر إلى المراجعة.',
            'published' => 'نُشر. يصل إلى التطبيق في المزامنة التالية.', 'unpublished' => 'أُلغي النشر. يختفي من التطبيق في المزامنة التالية.',
            'archived' => 'أُرشف العنصر.', 'restored' => 'استُعيد العنصر كمسودة.', 'duplicated' => 'هذه نسخة جديدة (مسودة) من العنصر.',
            'rolledback' => 'استُعيد إصدار سابق كإصدار جديد. انشره ليصل إلى التطبيق.',
        ];
        $saved = (string) ($req->query['saved'] ?? '');
        $out = '<p class="crumbs"><a href="/admin/e/' . $kind . '">' . self::h($meta['plural']) . '</a> ›</p>';
        $out .= isset($savedMsgs[$saved]) ? '<p class="ok">' . $savedMsgs[$saved] . '</p>' : '';
        $out .= '<div class="pagehead"><div><h2>' . self::h($row === null ? 'إضافة ' . $meta['label'] : $row['title']) . '</h2>'
            . ($row !== null ? '<p class="sub">' . $this->statusPill($row) . ' · الإصدار ' . (int) $row['version'] . ($row['published_version'] ? ' · المنشور: ' . (int) $row['published_version'] : '') . '</p>' : '') . '</div>'
            . ($row !== null ? '<div class="actbar"><a class="btn small ghost" href="/admin/e/' . $kind . '/' . self::h($id) . '/history">السجل والإصدارات</a>'
                . '<form method="post" action="/admin/e/' . $kind . '/' . self::h($id) . '/duplicate">' . $this->csrf() . '<button class="secondary btn small">نسخ</button></form></div>' : '')
            . '</div>';
        if ($row !== null) {
            $warn = [];
            foreach ($this->ed->duplicates($kind, $data, $id) as $d) {
                $warn[] = 'نص مطابق في «<a href="/admin/e/' . $kind . '/' . self::h($d['item_id']) . '">' . self::h($d['title']) . '</a>».';
            }
            foreach ($this->ed->missingReferences($kind, $data) as $msg) {
                $warn[] = self::h($msg);
            }
            if ($warn) {
                $out .= '<div class="note"><b>تنبيهات</b><ul><li>' . implode('</li><li>', $warn) . '</li></ul></div>';
            }
            if ($row['pending']) {
                $out .= '<p class="note">في هذا العنصر تعديلات محفوظة لم تُنشر بعد. التطبيق ما زال يعرض الإصدار ' . (int) $row['published_version'] . '.</p>';
            }
        }
        $fields = '';
        foreach (EditorialSchema::fields($kind) as $key => $f) {
            $fields .= $this->field($kind, $key, $f, $data[$key] ?? ($f['default'] ?? ($f['type'] === 'multi' ? [] : '')));
        }
        $buttons = '';
        if ($row === null || $row['status'] !== 'ARCHIVED') {
            $buttons = '<button name="action" value="' . ($row === null ? 'draft' : 'save') . '" class="secondary">حفظ كمسودة</button>';
            if ($row === null || $row['status'] === 'DRAFT') {
                $buttons .= '<button name="action" value="review" class="secondary">حفظ وإرسال للمراجعة</button>';
            }
            if ($admin) {
                $buttons .= '<button name="action" value="publish">حفظ ونشر</button>';
            }
        }
        $form = '<form method="post" action="' . self::h($action) . '" class="card ed">' . $this->csrf()
            . ($row !== null ? '<input type="hidden" name="_version" value="' . (int) $row['version'] . '">' : '')
            . $fields . '<div class="actions">' . $buttons . '</div></form>';
        $side = '';
        if ($kind === 'template') {
            $side .= $this->previewCard($row === null ? null : $data, $req, $id);
        } elseif ($kind === 'worship' && $row !== null) {
            $side .= $this->worshipPreview($data);
        } elseif ($kind === 'combo' && $row !== null) {
            $side .= $this->comboPreview($data, $req, $id);
        }
        if ($row !== null) {
            $side .= $this->lifecycleCard($kind, $row, $admin);
            $side .= $this->usageCard($id);
            $post = (string) ($data['post_id'] ?? '');
            if ($post !== '' && ($p = $this->content->postRow($post)) !== null) {
                $side .= '<div class="card"><h3>المنشور المرتبط</h3><p><b>' . self::h($p['title']) . '</b> <span class="pill ' . strtolower(self::h($p['status'])) . '">' . self::h(Editorial::STATUSES[$p['status']] ?? $p['status']) . '</span></p>'
                    . '<p class="psnip">' . self::h(mb_substr((string) $p['body'], 0, 160, 'UTF-8')) . '</p><a class="quiet" href="/admin/posts/' . self::h($post) . '">فتح المنشور</a></div>';
            }
        }
        return $this->page($row === null ? 'إضافة ' . $meta['label'] : (string) $row['title'], $out . '<div class="editor"><div>' . $form . '</div><aside>' . $side . '</aside></div>');
    }

    /** @param mixed $value */
    private function field(string $kind, string $key, array $f, $value): string
    {
        $label = self::h($f['label']) . (!empty($f['required']) ? ' <span class="req">*</span>' : '');
        $hint = isset($f['hint']) ? '<span class="hint">' . self::h($f['hint']) . '</span>' : '';
        $name = self::h($key);
        switch ($f['type']) {
            case 'textarea':
                $slots = !empty($f['slots']) ? $this->slotHint() : '';
                return '<label>' . $label . '<textarea name="' . $name . '" rows="' . (int) ($f['rows'] ?? 4) . '" maxlength="' . (int) $f['max'] . '"' . (!empty($f['required']) ? ' required' : '') . '>' . self::h($value) . '</textarea>' . $hint . $slots . '</label>';
            case 'text':
            case 'url':
                return '<label>' . $label . '<input type="' . ($f['type'] === 'url' ? 'url' : 'text') . '" name="' . $name . '" value="' . self::h($value) . '" maxlength="' . (int) $f['max'] . '"' . (!empty($f['required']) ? ' required' : '') . '>' . $hint . (!empty($f['slots']) ? $this->slotHint() : '') . '</label>';
            case 'int':
                return '<label>' . $label . '<input type="number" name="' . $name . '" value="' . (int) $value . '" min="' . (int) $f['min'] . '" max="' . (int) $f['max'] . '"></label>';
            case 'date':
                return '<label>' . $label . '<input type="date" name="' . $name . '" value="' . self::h($value) . '"></label>';
            case 'enum':
                return '<label>' . $label . $this->selectHtml($key, (empty($f['required']) ? ['' => '—'] : []) + $f['options'], (string) $value) . $hint . '</label>';
            case 'multi':
                $o = '<fieldset class="choice"><legend>' . $label . '</legend><div class="chips">';
                foreach ($f['options'] as $k => $l) {
                    $o .= '<label class="check chip"><input type="checkbox" name="' . $name . '[]" value="' . self::h($k) . '"' . (in_array($k, (array) $value, true) ? ' checked' : '') . '>' . self::h($l) . '</label>';
                }
                return $o . '</div></fieldset>';
            case 'item':
                $opts = ['' => '— بدون —'];
                foreach ($this->ed->options((string) $f['ref']) as $o) {
                    $opts[$o['item_id']] = $o['title'] . ($o['status'] !== 'PUBLISHED' ? ' (' . Editorial::STATUSES[$o['status']] . ')' : '');
                }
                return '<label>' . $label . $this->selectHtml($key, $opts, (string) $value) . '<span class="hint"><a href="/admin/e/' . self::h($f['ref']) . '/new">إضافة جديد</a></span></label>';
            case 'items':
                $titles = [];
                foreach ((array) $value as $rid) {
                    $t = $this->ed->row((string) $rid);
                    $titles[] = self::h((string) $rid) . ($t !== null ? ' — ' . self::h($t['title']) . ($t['status'] !== 'PUBLISHED' ? ' (' . self::h(Editorial::STATUSES[$t['status']]) . ')' : '') : ' — <span class="err">غير موجود</span>');
                }
                return '<label>' . $label . '<textarea name="' . $name . '" rows="3" dir="ltr">' . self::h(implode("\n", (array) $value)) . '</textarea>'
                    . '<span class="hint">معرّف واحد في كل سطر. ' . ($titles ? '</span><details><summary>' . count($titles) . ' عنصر مرتبط</summary><ul><li>' . implode('</li><li>', $titles) . '</li></ul></details>' : '</span>') . '</label>';
            case 'json':
                $txt = $value === [] || $value === '' ? '' : (string) json_encode($value, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_PRETTY_PRINT);
                return '<label>' . $label . '<textarea name="' . $name . '" rows="' . (int) ($f['rows'] ?? 6) . '" dir="ltr" class="mono"' . (!empty($f['required']) ? ' required' : '') . '>' . self::h($txt) . '</textarea>' . $hint . '</label>';
            case 'post':
                $opts = ['' => '— بدون —'];
                foreach ($this->content->posts(null, null) as $p) {
                    if ($p['status'] === 'ARCHIVED' && $p['post_id'] !== $value) {
                        continue;
                    }
                    $opts[$p['post_id']] = $p['title'] . ($p['status'] !== 'PUBLISHED' ? ' (' . (Editorial::STATUSES[$p['status']] ?? $p['status']) . ')' : '') . (!empty($p['video_media_id']) || !empty($p['video_url']) ? ' · فيديو' : '');
                }
                return '<label>' . $label . $this->selectHtml($key, $opts, (string) $value) . '<span class="hint">زر «اقرأ المنشور» يظهر في التطبيق فقط ما دام المنشور منشورًا.</span></label>';
            case 'hadith':
                $opts = ['' => '— بدون —'];
                foreach ($this->content->hadithList(null) as $h) {
                    if ($h['status'] !== 'PUBLISHED' && $h['hadith_id'] !== $value) {
                        continue;
                    }
                    $opts[$h['hadith_id']] = $h['collection'] . ' ' . $h['number_text'] . ' — ' . mb_substr((string) $h['text'], 0, 70, 'UTF-8');
                }
                return '<label>' . $label . $this->selectHtml($key, $opts, (string) $value) . '<span class="hint">الأحاديث المنشورة فقط، بمصدرها ودرجتها كما في قسم الأحاديث.</span></label>';
        }
        return '';
    }

    /** Collapsed, expanded and full-post previews of a worship item, with its sources and grades. */
    private function worshipPreview(array $d): string
    {
        $o = '<div class="card"><h3>معاينة الإشعار المختصر</h3><div class="notif"><div class="nhead"><span class="napp">وَذَكِّر</span><span>· الآن</span></div>'
            . '<b>' . self::h($d['notification_title'] !== '' ? $d['notification_title'] : $d['title']) . '</b><p class="nbody">' . self::h($d['notification_short']) . '</p></div>';
        if ($d['notification_expanded'] !== '') {
            $o .= '<h3>الإشعار الموسّع</h3><div class="notif"><b>' . self::h($d['notification_title']) . '</b><p class="nexp">' . nl2br(self::h($d['notification_expanded'])) . '</p></div>';
        }
        $o .= '</div><div class="card"><h3>المنشور الكامل</h3>' . ($d['arabic_text'] !== '' ? '<blockquote>' . nl2br(self::h($d['arabic_text'])) . '</blockquote>' : '')
            . '<div class="psnip">' . nl2br(self::h($d['full_post'])) . '</div>'
            . ($d['practical_action'] !== '' ? '<p><b>تطبيق عملي:</b> ' . self::h($d['practical_action']) . '</p>' : '') . '<h3>المصادر</h3><ul>';
        foreach ((array) $d['sources'] as $src) {
            $flags = [];
            if (($src['type'] ?? '') === 'hadith' && empty($src['number_confirmed'])) {
                $flags[] = 'رقم غير مؤكد';
            }
            if (!empty($src['single_source'])) {
                $flags[] = 'مصدر واحد';
            }
            if (!empty($src['single_copy'])) {
                $flags[] = 'نسخة تفسير واحدة';
            }
            $o .= '<li>' . self::h((string) ($src['citation'] ?? '')) . (isset($src['grade']) ? ' — <b>' . self::h((string) $src['grade']) . '</b>' : '')
                . ($flags ? ' <span class="pill review">' . self::h(implode('، ', $flags)) . '</span>' : '')
                . (!empty($src['url']) ? ' <a href="' . self::h((string) $src['url']) . '" target="_blank" rel="noopener">المصدر</a>' : '') . '</li>';
        }
        $o .= '</ul>';
        if ($d['review_state'] !== 'scholar_reviewed') {
            $o .= '<p class="note">لا يُنشر هذا المحتوى قبل مراجعة شرعية باسم المراجع وتاريخها.</p>';
        }
        return $o . '</div>';
    }

    private function comboPreview(array $data, Request $req, string $id): string
    {
        $prayer = (string) ($req->query['prayer'] ?? '');
        if (!isset(EditorialSchema::PRAYERS[$prayer])) {
            $prayer = ((array) $data['prayers'])[0] ?? 'dhuhr';
        }
        $minutes = max(0, min(180, (int) ($req->query['minutes'] ?? 10)));
        $p = $this->ed->previewCombo($data, $prayer, $minutes);
        return '<div class="card"><h3>معاينة التركيبة</h3><form method="get" action="/admin/e/combo/' . self::h($id) . '" class="inline">'
            . $this->selectHtml('prayer', EditorialSchema::PRAYERS, $prayer)
            . '<input type="number" name="minutes" value="' . $minutes . '" min="0" max="180" aria-label="الدقائق" style="width:80px"><button class="secondary btn small">تحديث</button></form>'
            . '<div class="notif"><div class="nhead"><span class="napp">وَذَكِّر</span><span>· الآن</span></div><b>' . self::h($p['title']) . '</b>'
            . '<p class="nbody">' . self::h($p['body']) . '</p>' . ($p['expanded'] !== '' ? '<p class="nexp">' . nl2br(self::h($p['expanded'])) . '</p>' : '') . '</div>'
            . '<p class="hint">تعرض المعاينة النسخ الحالية (ومنها المسودات) وأول عنصر من كل مجموعة. التطبيق يعرض المنشور فقط ويدوّر العناصر.</p>'
            . ($p['opens'] ? '<p class="sub">عند النقر يفتح: ' . self::h(implode('، ', $p['opens'])) . '</p>' : '') . '</div>';
    }

    /** Upload content/ar/import_package.json; a dry run lists what would change before anything is written. */
    private function worshipImport(Request $req, int $uid): Response
    {
        $form = '<div class="card"><h3>استيراد حزمة محتوى العبادة</h3><p class="sub">الملف: <code>content/ar/import_package.json</code>. كل ما يُستورد يدخل مسودة غير منشورة؛ لا يُنشر شيء تلقائيًا، ولا تُستبدل قرارات المراجع.</p>'
            . '<form method="post" action="/admin/worship-import" enctype="multipart/form-data">' . $this->csrf()
            . '<input type="file" name="package" accept="application/json" required>'
            . '<div class="actions"><button name="mode" value="dry" class="secondary">تجربة دون حفظ</button><button name="mode" value="apply">استيراد كمسودات</button></div></form></div>';
        if ($req->method !== 'POST') {
            return $this->page('استيراد محتوى العبادة', $form);
        }
        $file = $req->files['package'] ?? null;
        $raw = is_array($file) && ($file['error'] ?? 1) === 0 && ($file['size'] ?? 0) <= 8 * 1024 * 1024 ? (string) file_get_contents((string) $file['tmp_name']) : '';
        $package = json_decode($raw, true);
        if (!is_array($package)) {
            throw new ValidationError('ملف JSON غير صالح أو أكبر من 8 ميغابايت.');
        }
        $dry = ($req->post['mode'] ?? 'dry') !== 'apply';
        $r = $this->ed->importWorship($package, $dry, $uid);
        $body = '<div class="card"><h3>' . ($dry ? 'نتيجة التجربة (لم يُحفظ شيء)' : 'تم الاستيراد كمسودات') . '</h3><ul>'
            . '<li>جديد: ' . count($r['create']) . '</li><li>سيُحدَّث: ' . count($r['update']) . '</li><li>دون تغيير: ' . count($r['unchanged']) . '</li><li>أخطاء: ' . count($r['errors']) . '</li></ul>';
        if ($r['errors']) {
            $body .= '<div class="err"><ul><li>' . implode('</li><li>', array_map([self::class, 'h'], $r['errors'])) . '</li></ul></div>';
        }
        $body .= '<p><a href="/admin/e/worship">مكتبة العبادة</a> · <a href="/admin/e/combo">تركيبات الإشعارات</a> · <a href="/admin/e/pool">مجموعات التدوير</a></p></div>';
        return $this->page('استيراد محتوى العبادة', $body . $form);
    }

    private function slotHint(): string
    {
        $o = '<details class="slots"><summary>المتغيرات المتاحة</summary><ul>';
        foreach (EditorialSchema::SLOT_LABELS as $k => $l) {
            $o .= '<li><code>{' . self::h($k) . '}</code> ' . self::h($l) . '</li>';
        }
        return $o . '</ul><span class="hint">تتحقق اللوحة عند الحفظ من أن كل متغير متاح للمناسبة المختارة. المتغير الذي لا قيمة له يُحذف من النص.</span></details>';
    }

    /** @param array<string,mixed>|null $data */
    private function previewCard(?array $data, Request $req, string $id): string
    {
        $prayer = (string) ($req->query['prayer'] ?? '');
        $prayers = (array) ($data['prayers'] ?? []);
        if (!isset(EditorialSchema::PRAYERS[$prayer])) {
            $prayer = $prayers[0] ?? 'dhuhr';
        }
        $minutes = max(0, min(180, (int) ($req->query['minutes'] ?? 10)));
        $fday = (string) ($req->query['fday'] ?? (((array) ($data['fasting_days'] ?? []))[0] ?? 'monday'));
        if (!isset(EditorialSchema::FASTING_DAYS[$fday])) {
            $fday = 'monday';
        }
        $o = '<div class="card"><h3>معاينة الإشعار</h3>';
        if ($data === null) {
            return $o . '<p class="sub">احفظ القالب كمسودة لترى المعاينة.</p></div>';
        }
        $p = $this->ed->previewTemplate($data, $prayer, $minutes, $fday);
        $o .= '<form method="get" action="/admin/e/template/' . self::h($id) . '" class="inline">'
            . $this->selectHtml('prayer', EditorialSchema::PRAYERS, $prayer)
            . '<input type="number" name="minutes" value="' . $minutes . '" min="0" max="180" aria-label="الدقائق المتبقية" style="width:80px">'
            . (strpos((string) $data['occasion'], 'fasting') === 0 ? $this->selectHtml('fday', EditorialSchema::FASTING_DAYS, $fday) : '')
            . '<button class="secondary btn small">تحديث</button></form>';
        $ctaOk = $p['post'] !== null && $p['post']['status'] === 'PUBLISHED';
        $o .= '<div class="notif"><div class="nhead"><span class="napp">وَذَكِّر</span><span>· الآن</span></div>'
            . '<b>' . self::h($p['title'] !== '' ? $p['title'] : 'العنوان الافتراضي للتطبيق') . '</b><p class="nbody">' . self::h($p['body']) . '</p>'
            . ($p['expanded'] !== '' ? '<p class="nexp">' . self::h($p['expanded']) . '</p>' : '')
            . '<div class="nact"><span>فتح</span>' . ($ctaOk ? '<span>' . self::h($p['cta'] !== '' ? $p['cta'] : 'اقرأ المنشور') . '</span>' : '') . '</div></div>';
        $o .= '<p class="hint">تعرض المعاينة المسودة الحالية. يضيف التطبيق تحتها في الإشعار الموسّع درس الصلاة واسمًا من أسماء الله ومعناه كما هو معتاد، إلا إذا ورد الاسم في النص.</p>';
        if ($p['post'] !== null && !$ctaOk) {
            $o .= '<p class="hint err">المنشور المرتبط غير منشور، فلن يظهر زره في التطبيق.</p>';
        }
        return $o . '</div>';
    }

    private function lifecycleCard(string $kind, array $row, bool $admin): string
    {
        $id = self::h($row['item_id']);
        $btn = function (string $action, string $label, string $class = 'secondary') use ($kind, $id): string {
            return '<form method="post" action="/admin/e/' . $kind . '/' . $id . '/' . $action . '">' . $this->csrf() . '<button class="' . $class . '">' . $label . '</button></form>';
        };
        $o = '<div class="card"><h3>الحالة والنشر</h3><div class="actbar">';
        switch ($row['status']) {
            case 'DRAFT':
                $o .= $btn('review', 'إرسال للمراجعة') . ($admin ? $btn('publish', 'نشر', '') : '') . $btn('archive', 'أرشفة', 'danger');
                break;
            case 'REVIEW':
                $o .= ($admin ? $btn('publish', 'اعتماد ونشر', '') : '<span class="sub">بانتظار مراجع بصلاحية النشر.</span>') . $btn('archive', 'أرشفة', 'danger');
                break;
            case 'PUBLISHED':
                $o .= ($admin && $row['pending'] ? $btn('publish', 'نشر التعديلات', '') : '') . ($admin ? $btn('unpublish', 'إلغاء النشر') . $btn('archive', 'أرشفة', 'danger') : '<span class="sub">النشر وإلغاؤه للمراجع.</span>');
                break;
            case 'ARCHIVED':
                $o .= $btn('restore', 'استعادة كمسودة');
                break;
        }
        return $o . '</div></div>';
    }

    private function usageCard(string $id): string
    {
        $u = $this->ed->usage('item', $id);
        if (!$u) {
            return '';
        }
        $o = '<div class="card"><h3>مستخدم في</h3><ul>';
        foreach ($u as $r) {
            $o .= '<li><a href="/admin/e/' . self::h($r['kind']) . '/' . self::h($r['item_id']) . '">' . self::h($r['title']) . '</a> ' . $this->statusPill($r) . '</li>';
        }
        return $o . '</ul></div>';
    }

    /** "Used in" box for the post editor. */
    public function postUsage(string $postId): string
    {
        $u = $this->ed->usage('post', $postId);
        if (!$u) {
            return '';
        }
        $o = '<div class="card"><h3>مرتبط بالمحتوى التحريري</h3><ul>';
        foreach ($u as $r) {
            $o .= '<li><a href="/admin/e/' . self::h($r['kind']) . '/' . self::h($r['item_id']) . '">' . self::h($r['title']) . '</a> ' . $this->statusPill($r) . '</li>';
        }
        return $o . '</ul><p class="hint">إذا أُرشف المنشور تبقى هذه العناصر تعمل في التطبيق دون زر المنشور.</p></div>';
    }

    private function historyPage(array $row): Response
    {
        $kind = $row['kind'];
        $id = self::h($row['item_id']);
        $fields = EditorialSchema::fields($kind);
        $o = '<p class="crumbs"><a href="/admin/e/' . $kind . '">' . self::h(EditorialSchema::KINDS[$kind]['plural']) . '</a> › <a href="/admin/e/' . $kind . '/' . $id . '">' . self::h($row['title']) . '</a> ›</p>';
        $o .= '<div class="table-wrap"><table><tr><th>الوقت (UTC)</th><th>الإصدار</th><th>الإجراء</th><th>المحرّر</th><th>التغييرات عن الإصدار الأقدم</th><th></th></tr>';
        $history = $this->ed->history($row['item_id']);
        $actions = ['create' => 'إنشاء', 'import' => 'استيراد من التطبيق', 'save' => 'حفظ', 'review' => 'إرسال للمراجعة', 'publish' => 'نشر', 'unpublish' => 'إلغاء النشر', 'archive' => 'أرشفة', 'restore' => 'استعادة', 'rollback' => 'استعادة إصدار'];
        foreach ($history as $i => $v) {
            $older = $history[$i + 1]['data'] ?? [];
            $diff = [];
            foreach ($fields as $k => $f) {
                $a = $older[$k] ?? null;
                $b = $v['data'][$k] ?? null;
                if ($a !== $b && isset($history[$i + 1])) {
                    $diff[] = '<b>' . self::h($f['label']) . ':</b> ' . self::h(is_array($b) ? implode('، ', $b) : (string) $b);
                }
            }
            $canRollback = in_array($v['action'], ['save', 'create', 'import', 'rollback', 'publish'], true) && $row['status'] !== 'ARCHIVED' && $v['data'] !== $row['data'];
            $o .= '<tr><td>' . self::h($v['created_at']) . '</td><td>' . (int) $v['version'] . '</td><td>' . self::h($actions[$v['action']] ?? $v['action']) . ($v['note'] ? ' (' . self::h($v['note']) . ')' : '')
                . '</td><td>' . self::h($v['editor'] ?? 'النظام') . '</td><td>' . ($diff ? implode('<br>', $diff) : '—') . '</td><td>'
                . ($canRollback ? '<form method="post" action="/admin/e/' . $kind . '/' . $id . '/rollback">' . $this->csrf() . '<input type="hidden" name="version_id" value="' . (int) $v['id'] . '"><button class="mini">استعادة هذا الإصدار</button></form>' : '')
                . '</td></tr>';
        }
        return $this->page('سجل: ' . $row['title'], $o . '</table></div><p class="hint">الاستعادة تكتب الإصدار القديم كإصدار جديد ولا تحذف شيئًا من السجل. انشره بعد ذلك ليصل إلى التطبيق.</p>');
    }

    // ---- accounts -------------------------------------------------------------------------------

    private function users(Request $req, int $uid): Response
    {
        $msg = '';
        if ($req->method === 'POST') {
            $this->auth->createEditor((string) ($req->post['email'] ?? ''), (string) ($req->post['name'] ?? ''), (string) ($req->post['password'] ?? ''), (string) ($req->post['role'] ?? 'editor'));
            $this->content->audit($uid, 'account.create', 'account', strtolower(trim((string) ($req->post['email'] ?? ''))), null);
            $msg = '<p class="ok">أُنشئ الحساب.</p>';
        }
        $rows = $this->pdo->query('SELECT id, email, display_name, role, active, last_login_at FROM editor_accounts ORDER BY id')->fetchAll();
        $o = $msg . '<div class="table-wrap"><table><tr><th>الاسم</th><th>البريد</th><th>الدور</th><th>الحالة</th><th>آخر دخول (UTC)</th><th></th></tr>';
        foreach ($rows as $r) {
            $self = (int) $r['id'] === $uid;
            $o .= '<tr><td>' . self::h($r['display_name']) . '</td><td>' . self::h($r['email']) . '</td><td>'
                . ($self ? self::h($r['role'] === 'admin' ? 'مدير ومراجع' : 'محرر')
                    : '<form method="post" action="/admin/users/' . (int) $r['id'] . '/role" class="rowform">' . $this->csrf() . $this->selectHtml('role', ['editor' => 'محرر', 'admin' => 'مدير ومراجع'], (string) $r['role']) . '<button class="mini">تغيير</button></form>')
                . '</td><td>' . ((int) $r['active'] ? 'فعّال' : 'موقوف') . '</td><td>' . self::h((string) $r['last_login_at']) . '</td><td>'
                . ($self ? '' : '<form method="post" action="/admin/users/' . (int) $r['id'] . '/toggle">' . $this->csrf() . '<button class="mini' . ((int) $r['active'] ? ' danger' : '') . '">' . ((int) $r['active'] ? 'إيقاف' : 'تفعيل') . '</button></form>')
                . '</td></tr>';
        }
        $o .= '</table></div><form method="post" action="/admin/users" class="card"><h3>حساب جديد</h3>' . $this->csrf()
            . '<label>الاسم<input name="name" required maxlength="120"></label><label>البريد الإلكتروني<input type="email" name="email" required></label>'
            . '<label>كلمة مرور أولية<input type="password" name="password" required minlength="12" autocomplete="new-password"><span class="hint">١٢ حرفًا على الأقل.</span></label>'
            . '<label>الدور' . $this->selectHtml('role', ['editor' => 'محرر: يكتب ويرسل للمراجعة', 'admin' => 'مدير ومراجع: ينشر ويدير الحسابات'], 'editor') . '</label>'
            . '<button>إنشاء الحساب</button></form>';
        return $this->page('المستخدمون والصلاحيات', $o);
    }

    private function userAction(int $id, string $action, Request $req, int $uid): Response
    {
        if ($id === $uid) {
            throw new ValidationError('لا يمكنك تغيير حسابك أنت من هنا.');
        }
        if ($action === 'toggle') {
            $this->pdo->prepare('UPDATE editor_accounts SET active = 1 - active WHERE id = ?')->execute([$id]);
            $this->content->audit($uid, 'account.toggle', 'account', (string) $id, null);
        } else {
            $role = Validation::oneOf((string) ($req->post['role'] ?? ''), ['admin', 'editor'], 'الدور');
            $this->pdo->prepare('UPDATE editor_accounts SET role = ? WHERE id = ?')->execute([$role, $id]);
            $this->content->audit($uid, 'account.role', 'account', (string) $id, $role);
        }
        return Response::redirect('/admin/users');
    }

    // ---- helpers --------------------------------------------------------------------------------

    /** @param array<string,string> $options */
    private function selectHtml(string $name, array $options, string $selected): string
    {
        $o = '<select name="' . self::h($name) . '">';
        foreach ($options as $k => $l) {
            $o .= '<option value="' . self::h($k) . '"' . ((string) $k === $selected ? ' selected' : '') . '>' . self::h($l) . '</option>';
        }
        return $o . '</select>';
    }

    private function statusPill(array $r): string
    {
        $cls = ['DRAFT' => 'draft', 'REVIEW' => 'review', 'PUBLISHED' => 'published', 'ARCHIVED' => 'archived'][$r['status']] ?? '';
        $o = '<span class="pill ' . $cls . '">' . self::h(Editorial::STATUSES[$r['status']] ?? $r['status']) . '</span>';
        if (!empty($r['pending'])) {
            $o .= ' <span class="pill draft">تعديلات لم تُنشر</span>';
        }
        return $o;
    }
}
