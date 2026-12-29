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
    /** @var EditorialForms */
    private $forms;
    /** @var (callable():string)|null the card «نسخة التطبيق» of the first page */
    private $appCard;

    /** Kinds the app never downloads: it reads /worship and /catalog/worship, not /catalog. */
    private const UNREAD_KINDS = ['template', 'intention', 'name', 'benefit'];

    public function __construct(Editorial $ed, ContentService $content, Auth $auth, \PDO $pdo, callable $page, callable $csrf, ?callable $appCard = null)
    {
        $this->appCard = $appCard;
        $this->ed = $ed;
        $this->forms = new EditorialForms($ed);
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
        return $this->page('غير مسموح', '<p class="err">النشر متاح للمدير فقط. احفظ العنصر ثم اطلب من المدير نشره.</p>', 403);
    }

    /** @return Response|null null when the path is not one of these pages */
    public function route(Request $req, string $path, int $uid): ?Response
    {
        $m = [];
        if ($path === '/admin/home' && $req->method === 'GET') {
            return $this->home();
        }
        if ($path === '/admin/more' && $req->method === 'GET') {
            return $this->more();
        }
        if ($path === '/admin/users') {
            return $this->auth->can('admin') ? $this->users($req, $uid) : $this->forbidden();
        }
        if (preg_match('#^/admin/users/(\d+)/(toggle|role|password)$#', $path, $m) && $req->method === 'POST') {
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
            $newId = $this->ed->create($kind, self::withoutReview($this->forms->fromForm($kind, $req->post, null), null), $uid);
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
                $this->ed->save($id, self::withoutReview($this->forms->fromForm($kind, $req->post, $row['data']), $row['data']), $uid, (int) ($req->post['_version'] ?? 0));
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

    /** A review is written by the approval of a signed-in person. A form can neither set it nor keep it over changed words. */
    private static function withoutReview(array $in, ?array $old): array
    {
        $review = ['review_state' => 'unreviewed', 'reviewer' => '', 'reviewed_at' => ''];
        if ($old !== null) {
            $words = function (array $d): array { return array_map(function ($k) use ($d) { return is_string($d[$k] ?? null) ? TextNormalizer::normalize($d[$k]) : ($d[$k] ?? null); }, ['title', 'notification_short', 'full_post', 'practical_action', 'arabic_text', 'meaning', 'text', 'name', 'reference', 'sources', 'extra']); };
            $review = $words($in) === $words($old) ? array_intersect_key($old, $review) + $review : $review;
        }
        return $review + $in;
    }

    // ---- home -----------------------------------------------------------------------------------

    private function home(): Response
    {
        $n = function (string $sql): int { return (int) $this->pdo->query($sql)->fetchColumn(); };
        $admin = $this->auth->can('admin');
        $published = $n("SELECT COUNT(*) FROM posts WHERE status = 'PUBLISHED'");
        $failedUploads = $n("SELECT COUNT(*) FROM upload_sessions WHERE status = 'failed'");
        $card = function (string $label, int $value, string $href = ''): string {
            $inner = '<span class="klabel">' . self::h($label) . '</span><b class="kval">' . TemplateRenderer::digits($value) . '</b>';
            return $href !== '' ? '<a class="kpi" href="' . self::h($href) . '">' . $inner . '</a>' : '<div class="kpi">' . $inner . '</div>';
        };
        $out = '<div class="bigactions"><a class="btn" href="/admin/posts/new">اكتب منشورًا جديدًا</a>'
            . '<a class="btn ghost" href="/admin/lines">عدّل سطور الإشعارات</a>' . ($admin ? '<a class="btn ghost" href="/admin/slots">اختر منشور الصباح والمساء</a>' : '') . '</div>';
        if ($admin && $this->appCard !== null) {
            $out .= ($this->appCard)();
        }
        $out .= '<h3>ماذا يصل للناس اليوم؟</h3><ul class="card today">'
            . '<li><b>قبل كل صلاة</b><span>النية والتهيؤ. <a href="/admin/lines?m=before&amp;p=fajr">شاهده وعدّل سطوره</a></span></li>'
            . '<li><b>عند كل صلاة</b><span>دخول الوقت. <a href="/admin/lines?m=at&amp;p=fajr">شاهده وعدّل سطوره</a></span></li>'
            . '<li><b>بعد كل صلاة</b><span>الأذكار وفوائدها. <a href="/admin/lines?m=after&amp;p=fajr">شاهده وعدّل سطوره</a></span></li>'
            . '<li><b>٧ صباحًا</b><span>' . $this->slotToday('07:00', $published) . '</span></li>'
            . '<li><b>٩ مساءً</b><span>' . $this->slotToday('21:00', $published) . '</span></li></ul>'
            . '<p class="hint">يصل كل تنبيه لمن فعّله في هاتفه. من جديد: قبل الصلاة وعند وقتها فقط، والباقي لمن يختاره.</p>';
        $out .= '<h3>المحتوى الآن</h3><div class="kpis">'
            . $card('منشورات ظاهرة', $published, '/admin/posts?status=PUBLISHED')
            . $card('مسودات', $n("SELECT COUNT(*) FROM posts WHERE status = 'DRAFT'"), '/admin/posts?status=DRAFT')
            . $card('تنتظر موعدها', $n("SELECT COUNT(DISTINCT post_id) FROM scheduled_publications WHERE status = 'pending'"))
            . $card('أحاديث ظاهرة', $n("SELECT COUNT(*) FROM hadith WHERE status = 'PUBLISHED'"), '/admin/hadith')
            . '</div><p class="sub">آخر تحديث: ' . self::h(CairoTime::show($this->content->manifest()['updatedAt'])) . '</p>';
        if ($failedUploads) {
            $out .= '<p class="note">لم يكتمل رفع ' . TemplateRenderer::digits($failedUploads) . ' من ملفات الفيديو. افتح المنشور وارفع الفيديو مرة أخرى.</p>';
        }
        $broken = $this->ed->brokenPublished();
        if ($broken) {
            $out .= '<h3>روابط تحتاج إصلاحًا</h3><div class="card danger-card"><p class="sub">هذه العناصر مرتبطة بمحتوى لم يعد منشورًا. افتح كل عنصر واختر محتوى آخر.</p><ul>';
            foreach ($broken as $b) {
                $out .= '<li><a href="/admin/e/' . self::h($b['kind']) . '/' . self::h($b['item_id']) . '">' . self::h($this->forms->title($b)) . '</a>: ' . self::h(implode(' ', $b['problems'])) . '</li>';
            }
            $out .= '</ul></div>';
        }
        return $this->page('الرئيسية', $out);
    }

    /** What the app shows at one of the two daily post times. */
    private function slotToday(string $time, int $published): string
    {
        $titles = $this->content->worship()->slotTitles($time);
        if ($titles) {
            return count($titles) === 1 ? 'منشور «' . self::h(reset($titles)) . '».' : 'منشور من ' . TemplateRenderer::digits(count($titles)) . ' منشورات اخترتها، تتبدّل بينها الأيام.';
        }
        return $published ? 'لم تختر شيئًا، فيختار التطبيق منشورًا بنفسه.' : 'لا توجد منشورات ظاهرة الآن، فيصل إشعار من سطور هذا الوقت.';
    }

    /** Everything that is not daily work: one card per page, each with a line that says what it is for. */
    private function more(): Response
    {
        $card = function (string $title, string $text, array $links): string {
            $o = '<div class="card morecard"><h3>' . $title . '</h3><p class="sub">' . $text . '</p><div class="actbar">';
            foreach ($links as $href => $label) {
                $o .= '<a class="btn ghost" href="' . $href . '">' . $label . '</a>';
            }
            return $o . '</div></div>';
        };
        $admin = $this->auth->can('admin');
        $out = '<div class="topics">'
            . $card('المواضيع', 'أقسام المنشورات، مثل «التوبة». كل منشور يتبع موضوعًا.', ['/admin/topics' => 'فتح المواضيع'])
            . $card('الصور والفيديو', 'كل ما رفعته من صور وفيديو، وأين يُستخدم.', ['/admin/media' => 'فتح الملفات'])
            . $card('المؤرشف', 'ما أخفيته عن الناس. يمكنك إعادته في أي وقت.', ['/admin/archived' => 'فتح المؤرشف'])
            . $card('مكتبة العبادة (للمراجع الشرعي)', 'نصوص تنتظر المراجعة الشرعية قبل نشرها.', ['/admin/e/worship' => 'فتح المكتبة'])
            . ($admin ? $card('المستخدمون', 'من يدخل هذه اللوحة، وماذا يستطيع أن يفعل.', ['/admin/users' => 'فتح المستخدمين'])
                . $card('سجل التعديلات', 'من عدّل، وماذا عدّل، ومتى.', ['/admin/audit' => 'فتح السجل']) : '')
            . '</div>';
        if ($admin) {
            $out .= '<details class="card"><summary>خيارات أخرى</summary><div class="actbar"><a class="btn ghost" href="/admin/bulk">أرشفة عدة عناصر معًا</a>'
                . '<a class="btn ghost" href="/admin/deleted">ما حُذف نهائيًا</a><a class="btn ghost" href="/admin/tasks">قائمة ما قبل إصدار التطبيق</a></div></details>';
        }
        return $this->page('المزيد', $out);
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
        $out .= $this->kindNote($kind);
        if ($kind === 'worship') {
            $out .= '<details class="card"><summary>خيارات أخرى</summary><p class="sub">هذه الصفحات تغيّر نصوص الإشعارات نفسها. لا تنشر منها شيئًا قبل المراجعة.</p><div class="actbar">'
                . '<a class="btn ghost" href="/admin/e/combo">تركيبات الإشعارات</a><a class="btn ghost" href="/admin/e/pool">مجموعات التدوير</a>'
                . ($this->auth->can('admin') ? '<a class="btn ghost" href="/admin/worship-import">إضافة محتوى من ملف</a>' : '') . '</div></details>';
        }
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
                $sub = (EditorialSchema::COMBO_OCCASIONS[$d['occasion']] ?? '') . ' · ' . ($d['prayers'] ? implode('، ', array_map(function ($p) { return EditorialSchema::PRAYERS[$p]; }, $d['prayers'])) : 'الكل') . ' — ' . EditorialForms::show($kind, $d, $d['body']);
            } else {
            $sub = $kind === 'template'
                ? (EditorialSchema::OCCASIONS[$d['occasion']] ?? '') . ' · ' . ($d['prayers'] ? implode('، ', array_map(function ($p) { return EditorialSchema::PRAYERS[$p]; }, $d['prayers'])) : 'كل الصلوات') . ' — ' . EditorialForms::show($kind, $d, $d['body'])
                : ($kind === 'name' ? $d['meaning'] : implode('، ', array_map(function ($c) { return EditorialSchema::CONTEXTS[$c] ?? $c; }, (array) ($d['contexts'] ?? []))));
            }
            $out .= '<li><label class="check"><input type="checkbox" name="ids[]" value="' . self::h($r['item_id']) . '" aria-label="تحديد"></label>'
                . '<a href="/admin/e/' . $kind . '/' . self::h($r['item_id']) . '"><div class="ptitle">' . self::h($this->forms->title($r)) . '</div><div class="psnip">' . self::h($sub) . '</div></a>'
                . '<div class="pmeta">' . $this->statusPill($r) . '<span>' . self::h(CairoTime::show($r['updated_at'])) . '</span></div></li>';
        }
        $scope = '';
        foreach ($filters as $k => $v) {
            $scope .= '<input type="hidden" name="f_' . $k . '" value="' . self::h($v) . '">';
        }
        $out .= '</ul><details class="card bulkbar"><summary>خيارات أخرى للعناصر المحددة</summary><div class="actbar">'
            . '<label class="check"><input type="checkbox" name="scope" value="all"> كل النتائج المطابقة (' . (int) $res['total'] . ')</label>' . $scope
            . '<button class="secondary" name="bulk" value="review">إرسال للمراجعة</button>'
            . ($this->auth->can('admin') ? '<button class="secondary" name="bulk" value="publish">نشر</button><button class="secondary" name="bulk" value="unpublish">إلغاء النشر</button>' : '')
            . '<button class="danger" name="bulk" value="archive">أرشفة</button></div></details></form>';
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
                $list .= '<li>' . self::h($this->forms->title($r)) . ' — ' . $this->statusPill($r) . '</li>';
                $hidden .= '<input type="hidden" name="ids[]" value="' . self::h($id) . '">';
            }
            $body = '<div class="card"><p>سيتم ' . $labels[$action] . ' هذه العناصر (' . count($ids) . '):</p><ul>' . $list . '</ul>'
                . ($action === 'archive' ? '<p class="note">تختفي العناصر من التطبيق خلال ربع ساعة تقريبًا، ويمكنك استعادتها في أي وقت.</p>' : '')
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
                $body .= '<li>' . self::h($row !== null ? $this->forms->title($row) : 'عنصر لم يعد موجودًا') . ': ' . self::h($msg) . '</li>';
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
            'published' => in_array($kind, self::UNREAD_KINDS, true) ? 'نُشر هنا، لكن التطبيق لا يقرأ هذه الصفحة.' : 'نُشر. سيظهر في التطبيق خلال ربع ساعة تقريبًا.', 'unpublished' => 'أُلغي النشر. سيختفي من التطبيق خلال ربع ساعة تقريبًا.',
            'archived' => 'أُرشف العنصر.', 'restored' => 'استُعيد العنصر كمسودة.', 'duplicated' => 'هذه نسخة جديدة (مسودة) من العنصر.',
            'rolledback' => 'استُعيدت النسخة السابقة. انشرها لتصل إلى التطبيق.',
        ];
        $saved = (string) ($req->query['saved'] ?? '');
        $out = '<p class="crumbs"><a href="/admin/e/' . $kind . '">' . self::h($meta['plural']) . '</a> ›</p>';
        $out .= isset($savedMsgs[$saved]) ? '<p class="ok">' . $savedMsgs[$saved] . '</p>' : '';
        $out .= '<div class="pagehead"><div><h2>' . self::h($row === null ? 'إضافة ' . $meta['label'] : $this->forms->title($row)) . '</h2>'
            . ($row !== null ? '<p class="sub">' . $this->statusPill($row) . ' · آخر تعديل: ' . self::h(CairoTime::show($row['updated_at'])) . '</p>' : '') . '</div>'
            . ($row !== null ? '<div class="actbar"><a class="btn small ghost" href="/admin/e/' . $kind . '/' . self::h($id) . '/history">التعديلات السابقة</a>'
                . '<form method="post" action="/admin/e/' . $kind . '/' . self::h($id) . '/duplicate">' . $this->csrf() . '<button class="secondary btn small">نسخ</button></form></div>' : '')
            . '</div>';
        $out .= $this->kindNote($kind);
        if ($row !== null) {
            $warn = [];
            foreach ($this->ed->duplicates($kind, $data, $id) as $d) {
                $warn[] = 'نص مطابق في «<a href="/admin/e/' . $kind . '/' . self::h($d['item_id']) . '">' . self::h($this->forms->title($d)) . '</a>».';
            }
            foreach ($this->ed->missingReferences($kind, $data) as $msg) {
                $warn[] = self::h($msg);
            }
            if ($warn) {
                $out .= '<div class="note"><b>تنبيهات</b><ul><li>' . implode('</li><li>', $warn) . '</li></ul></div>';
            }
            if ($row['pending']) {
                $out .= '<p class="note">في هذا العنصر تعديلات محفوظة لم تُنشر بعد. التطبيق ما زال يعرض النص القديم حتى تنشرها.</p>';
            }
        }
        $fields = '';
        foreach (EditorialSchema::fields($kind) as $key => $f) {
            $fields .= $this->field($kind, $key, $f, $data[$key] ?? ($f['default'] ?? ($f['type'] === 'multi' ? [] : '')), $data);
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
        return $this->page($row === null ? 'إضافة ' . $meta['label'] : $this->forms->title($row), $out . '<div class="editor"><div>' . $form . '</div><aside>' . $side . '</aside></div>');
    }

    /** @param mixed $value */
    private function field(string $kind, string $key, array $f, $value, array $data): string
    {
        $label = self::h($f['label']) . (!empty($f['required']) ? ' <span class="req">*</span>' : '');
        $hint = isset($f['hint']) ? '<span class="hint">' . self::h($f['hint']) . '</span>' : '';
        $name = self::h($key);
        switch ($f['type']) {
            case 'textarea':
                $slots = !empty($f['slots']);
                $text = $slots ? EditorialForms::show($kind, $data, (string) $value) : (string) $value;
                // No maxlength with placeholders: their Arabic names are longer than what is stored. The server checks the length.
                return '<label>' . $label . '<textarea name="' . $name . '" rows="' . (int) ($f['rows'] ?? 4) . '"' . ($slots ? '' : ' maxlength="' . (int) $f['max'] . '"') . (!empty($f['required']) ? ' required' : '') . '>' . "\n" . self::h($text) . '</textarea>' . $hint . '</label>'
                    . ($slots ? EditorialForms::insertButtons($kind, $data) : '');
            case 'text':
            case 'url':
                if ($kind === 'combo' && $key === 'label' && EditorialForms::isCode((string) $value)) {
                    return '<label>اسم تعرفه أنت (اختياري)<input type="text" name="label" value="" maxlength="' . (int) $f['max'] . '"></label>';
                }
                $slots = !empty($f['slots']);
                $text = $slots ? EditorialForms::show($kind, $data, (string) $value) : (string) $value;
                return '<label>' . $label . '<input type="' . ($f['type'] === 'url' ? 'url' : 'text') . '" name="' . $name . '" value="' . self::h($text) . '"' . ($slots ? '' : ' maxlength="' . (int) $f['max'] . '"') . (!empty($f['required']) ? ' required' : '') . '>' . $hint . '</label>'
                    . ($slots ? EditorialForms::insertButtons($kind, $data) : '');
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
            case 'json':
                return $this->forms->field($kind, $key, $f, $value, $data);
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
            . ($p['opens'] ? '<p class="sub">عند النقر يفتح: ' . self::h(implode('، ', array_map([$this, 'titleOf'], $p['opens']))) . '</p>' : '') . '</div>';
    }

    /** Upload content/ar/import_package.json; a dry run lists what would change before anything is written. */
    private function worshipImport(Request $req, int $uid): Response
    {
        $form = '<div class="card"><h3>إضافة محتوى من ملف</h3><p class="sub">اختر ملف المحتوى الذي وصلك من المطوّر. كل ما يُضاف يدخل كمسودة، ولا يُنشر شيء وحده، ولا تتغيّر قرارات المراجع.</p>'
            . '<form method="post" action="/admin/worship-import" enctype="multipart/form-data">' . $this->csrf()
            . '<input type="file" name="package" accept="application/json" required>'
            . '<div class="actions"><button name="mode" value="dry" class="secondary">تجربة دون حفظ</button><button name="mode" value="apply">إضافة كمسودات</button></div></form></div>';
        if ($req->method !== 'POST') {
            return $this->page('إضافة محتوى من ملف', $form);
        }
        $file = $req->files['package'] ?? null;
        $raw = is_array($file) && ($file['error'] ?? 1) === 0 && ($file['size'] ?? 0) <= 8 * 1024 * 1024 ? (string) file_get_contents((string) $file['tmp_name']) : '';
        $package = json_decode($raw, true);
        if (!is_array($package)) {
            throw new ValidationError('تعذّرت قراءة الملف. اختر ملف المحتوى نفسه كما وصلك، بحجم أقل من ٨ ميغابايت.');
        }
        $dry = ($req->post['mode'] ?? 'dry') !== 'apply';
        $r = $this->ed->importWorship($package, $dry, $uid);
        $body = '<div class="card"><h3>' . ($dry ? 'نتيجة التجربة (لم يُحفظ شيء)' : 'تمت الإضافة كمسودات') . '</h3><ul>'
            . '<li>جديد: ' . count($r['create']) . '</li><li>سيُحدَّث: ' . count($r['update']) . '</li><li>دون تغيير: ' . count($r['unchanged']) . '</li><li>أخطاء: ' . count($r['errors']) . '</li></ul>';
        if ($r['errors']) {
            $body .= '<div class="err"><ul><li>' . implode('</li><li>', array_map([self::class, 'h'], $r['errors'])) . '</li></ul></div>';
        }
        $body .= '<p><a href="/admin/e/worship">مكتبة العبادة</a> · <a href="/admin/e/combo">تركيبات الإشعارات</a> · <a href="/admin/e/pool">مجموعات التدوير</a></p></div>';
        return $this->page('إضافة محتوى من ملف', $body . $form);
    }

    /** Says plainly what publishing on this page does, or does not do. */
    private function kindNote(string $kind): string
    {
        if (in_array($kind, self::UNREAD_KINDS, true)) {
            return '<p class="note">التطبيق لا يقرأ هذه الصفحة. ما تعدّله هنا يُحفظ، لكنه لا يغيّر شيئًا على الهواتف.</p>';
        }
        if ($kind === 'combo' || $kind === 'pool') {
            return '<p class="note">انتبه: ما يُنشر من هنا يحلّ محل نص الإشعار الموجود داخل التطبيق.</p>';
        }
        return '';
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
            $o .= '<li><a href="/admin/e/' . self::h($r['kind']) . '/' . self::h($r['item_id']) . '">' . self::h($this->forms->title($r)) . '</a> ' . $this->statusPill($r) . '</li>';
        }
        return $o . '</ul></div>';
    }

    /** Screen name of an item, '' when it no longer exists. */
    public function titleOf(string $id): string
    {
        $row = $this->ed->row($id);
        return $row === null ? '' : $this->forms->title($row);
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
            $o .= '<li><a href="/admin/e/' . self::h($r['kind']) . '/' . self::h($r['item_id']) . '">' . self::h($this->forms->title($r)) . '</a> ' . $this->statusPill($r) . '</li>';
        }
        return $o . '</ul><p class="hint">إذا أُرشف المنشور تبقى هذه العناصر تعمل في التطبيق دون زر المنشور.</p></div>';
    }

    private function historyPage(array $row): Response
    {
        $kind = $row['kind'];
        $id = self::h($row['item_id']);
        $fields = EditorialSchema::fields($kind);
        $o = '<p class="crumbs"><a href="/admin/e/' . $kind . '">' . self::h(EditorialSchema::KINDS[$kind]['plural']) . '</a> › <a href="/admin/e/' . $kind . '/' . $id . '">' . self::h($this->forms->title($row)) . '</a> ›</p>';
        $o .= '<div class="table-wrap"><table><tr><th>الوقت</th><th>ماذا تم؟</th><th>من؟</th><th>ما الذي تغيّر؟</th><th></th></tr>';
        $history = $this->ed->history($row['item_id']);
        $actions = ['create' => 'إنشاء', 'import' => 'إضافة من ملف', 'save' => 'حفظ', 'review' => 'إرسال للمراجعة', 'publish' => 'نشر', 'unpublish' => 'إلغاء النشر', 'archive' => 'أرشفة', 'restore' => 'استعادة', 'rollback' => 'استعادة نسخة سابقة'];
        foreach ($history as $i => $v) {
            $older = $history[$i + 1]['data'] ?? [];
            $diff = [];
            foreach ($fields as $k => $f) {
                $a = $older[$k] ?? null;
                $b = $v['data'][$k] ?? null;
                if ($a !== $b && isset($history[$i + 1])) {
                    $diff[] = '<b>' . self::h($f['label']) . ':</b> ' . self::h($this->forms->describe($kind, $k, $f, $b, $v['data']));
                }
            }
            $canRollback = in_array($v['action'], ['save', 'create', 'import', 'rollback', 'publish'], true) && $row['status'] !== 'ARCHIVED' && $v['data'] !== $row['data'];
            $o .= '<tr><td>' . self::h(CairoTime::show($v['created_at'])) . '</td><td>' . self::h($actions[$v['action']] ?? 'تعديل')
                . '</td><td>' . self::h($v['editor'] ?? 'النظام') . '</td><td>' . ($diff ? implode('<br>', $diff) : '—') . '</td><td>'
                . ($canRollback ? '<form method="post" action="/admin/e/' . $kind . '/' . $id . '/rollback">' . $this->csrf() . '<input type="hidden" name="version_id" value="' . (int) $v['id'] . '"><button class="mini">استعادة هذه النسخة</button></form>' : '')
                . '</td></tr>';
        }
        return $this->page('التعديلات السابقة: ' . $this->forms->title($row), $o . '</table></div><p class="hint">الاستعادة لا تحذف شيئًا. بعدها انشر العنصر ليصل إلى التطبيق.</p>');
    }

    // ---- accounts -------------------------------------------------------------------------------

    private function users(Request $req, int $uid): Response
    {
        $msg = ($req->query['saved'] ?? '') === 'password' ? '<p class="ok">تغيّرت كلمة السر، وخرج هذا الحساب من كل الأجهزة.</p>' : '';
        if ($req->method === 'POST') {
            $this->auth->createEditor((string) ($req->post['email'] ?? ''), (string) ($req->post['name'] ?? ''), (string) ($req->post['password'] ?? ''), (string) ($req->post['role'] ?? 'editor'));
            $this->content->audit($uid, 'account.create', 'account', strtolower(trim((string) ($req->post['email'] ?? ''))), null);
            $msg = '<p class="ok">أُنشئ الحساب.</p>';
        }
        $roles = array_map(function ($r) { return $r[0]; }, Auth::ROLES);
        $explain = '';
        foreach (Auth::ROLES as [$label, $can]) {
            $explain .= '<li><b>' . self::h($label) . ':</b> ' . self::h($can) . '</li>';
        }
        $o = $msg . '<ul class="roles">' . $explain . '</ul><ul class="posts">';
        foreach ($this->pdo->query('SELECT id, email, display_name, role, active, last_login_at FROM editor_accounts ORDER BY id')->fetchAll() as $r) {
            $id = (int) $r['id'];
            $o .= '<li><div class="ptitle">' . self::h($r['display_name']) . '</div><div class="psnip">' . self::h($r['email']) . '</div><div class="pmeta"><span>' . self::h($roles[$r['role']] ?? $r['role']) . '</span><span>'
                . ((int) $r['active'] ? 'فعّال' : 'موقوف') . '</span><span>آخر دخول: ' . self::h(CairoTime::show($r['last_login_at'])) . '</span></div>';
            if ($id !== $uid) {
                $o .= '<form method="post" action="/admin/users/' . $id . '/role" class="rowform">' . $this->csrf() . $this->selectHtml('role', $roles, (string) $r['role']) . '<button class="mini">غيّر الدور</button></form>'
                    . '<form method="post" action="/admin/users/' . $id . '/password" class="rowform">' . $this->csrf()
                    . '<label>كلمة سر جديدة<input type="password" name="password" required minlength="12" autocomplete="new-password"><span class="hint">١٢ حرفًا على الأقل. تتوقف القديمة، ويخرج الحساب من كل الأجهزة.</span></label><button class="mini">احفظ كلمة السر</button></form>'
                    . '<form method="post" action="/admin/users/' . $id . '/toggle" class="rowform">' . $this->csrf() . '<button class="mini' . ((int) $r['active'] ? ' danger' : '') . '">' . ((int) $r['active'] ? 'إيقاف' : 'تفعيل') . '</button></form>';
            }
            $o .= '</li>';
        }
        $o .= '</ul><form method="post" action="/admin/users" class="card"><h3>حساب جديد</h3>' . $this->csrf()
            . '<label>الاسم<input name="name" required maxlength="120"><span class="hint">للمراجع الشرعي: اسمه الحقيقي، لأنه يُكتب مع كل نص يوافق عليه.</span></label><label>البريد الإلكتروني<input type="email" name="email" required></label>'
            . '<label>كلمة مرور أولية<input type="password" name="password" required minlength="12" autocomplete="new-password"><span class="hint">١٢ حرفًا على الأقل.</span></label>'
            . '<label>الدور' . $this->selectHtml('role', $roles, 'scholar') . '</label>'
            . '<button>إنشاء الحساب</button></form>';
        return $this->page('المستخدمون والصلاحيات', $o);
    }

    private function userAction(int $id, string $action, Request $req, int $uid): Response
    {
        if ($id === $uid) {
            throw new ValidationError('لا يمكنك تغيير حسابك أنت من هنا.');
        }
        if ($action === 'password') {
            $this->auth->setPassword($id, (string) ($req->post['password'] ?? ''));
            $this->content->audit($uid, 'account.password', 'account', (string) $id, null);
            return Response::redirect('/admin/users?saved=password');
        }
        if ($action === 'toggle') {
            $this->pdo->prepare('UPDATE editor_accounts SET active = 1 - active WHERE id = ?')->execute([$id]);
            $this->content->audit($uid, 'account.toggle', 'account', (string) $id, null);
        } else {
            $role = Validation::oneOf((string) ($req->post['role'] ?? ''), array_keys(Auth::ROLES), 'الدور');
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
