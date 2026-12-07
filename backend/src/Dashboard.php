<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * Arabic RTL editor dashboard (server-rendered, no third-party assets). Every state-changing form carries
 * a CSRF token, every output is HTML-escaped, and every action goes through [ContentService] so the
 * dashboard and the admin API cannot diverge.
 */
final class Dashboard
{
    /** @var ContentService */
    private $content;
    /** @var Auth */
    private $auth;
    /** @var MediaService */
    private $media;
    /** @var Env */
    private $env;

    public function __construct(ContentService $content, Auth $auth, MediaService $media, Env $env)
    {
        $this->content = $content;
        $this->auth = $auth;
        $this->media = $media;
        $this->env = $env;
    }

    private static function h($v): string
    {
        return htmlspecialchars((string) $v, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
    }

    public function handle(Request $req): Response
    {
        if (!$req->https && !$this->env->isLocal()) {
            return Response::html(403, 'HTTPS مطلوب.');
        }
        $this->auth->startSession($req);
        $path = rtrim($req->path, '/');
        $path = $path === '' ? '/admin' : $path;
        $csp = "default-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:; media-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'";

        try {
            if ($path === '/admin/login') {
                $r = $this->login($req);
            } else {
                $editor = $this->auth->editor();
                if ($editor === null) {
                    return Response::redirect('/admin/login');
                }
                if ($req->method === 'POST' && !$this->auth->verifyCsrf((string) ($req->post['_csrf'] ?? ''))) {
                    return $this->page('خطأ', '<p class="err">انتهت صلاحية الجلسة أو الطلب غير صالح. أعد المحاولة.</p>', 403);
                }
                $r = $this->route($req, $path, (int) $editor['id']);
            }
        } catch (ValidationError $e) {
            $r = $this->page('تعذّر الحفظ', '<p class="err">' . self::h($e->getMessage()) . '</p><p><a href="/admin">العودة إلى لوحة المحتوى</a></p>', 422);
        } catch (\Throwable $e) {
            error_log('dashboard error: ' . get_class($e) . ' ' . $e->getMessage());
            $r = $this->page('خطأ', '<p class="err">حدث خطأ غير متوقع.</p>', 500);
        }
        $r->headers['Content-Security-Policy'] = $csp;
        $r->headers['X-Frame-Options'] = 'DENY';
        $r->headers['Cache-Control'] = 'no-store';
        return $r;
    }

    private function login(Request $req): Response
    {
        $error = '';
        if ($req->method === 'POST') {
            $res = $this->auth->login((string) ($req->post['email'] ?? ''), (string) ($req->post['password'] ?? ''), $req->ip);
            if ($res['ok']) {
                return Response::redirect('/admin');
            }
            $error = '<p class="err">' . self::h($res['error']) . '</p>';
        }
        $body = $error . '<form method="post" class="card narrow">'
            . '<label>البريد الإلكتروني<input type="email" name="email" required autocomplete="username"></label>'
            . '<label>كلمة المرور<input type="password" name="password" required autocomplete="current-password"></label>'
            . '<button>دخول</button></form>';
        return $this->page('تسجيل الدخول', $body, 200, false);
    }

    private function route(Request $req, string $path, int $uid): Response
    {
        $m = [];
        if ($path === '/admin' && $req->method === 'GET') {
            return $this->home($req);
        }
        if ($path === '/admin/logout' && $req->method === 'POST') {
            $this->auth->logout();
            return Response::redirect('/admin/login');
        }
        if ($path === '/admin/topics/new') {
            return $this->topicForm(null);
        }
        if ($path === '/admin/topics' && $req->method === 'POST') {
            $t = $this->content->saveTopic($req->post, $uid, true);
            return Response::redirect('/admin/topics/' . $t['topic_id'] . '/edit');
        }
        if (preg_match('#^/admin/topics/([a-z0-9_]{2,64})/edit$#', $path, $m)) {
            return $this->topicForm($this->content->topicRow($m[1]));
        }
        if (preg_match('#^/admin/topics/([a-z0-9_]{2,64})$#', $path, $m) && $req->method === 'GET') {
            return $this->topicPage($m[1], $req);
        }
        if (preg_match('#^/admin/topics/([a-z0-9_]{2,64})$#', $path, $m) && $req->method === 'POST') {
            $in = $req->post;
            $in['topic_id'] = $m[1];
            $this->content->saveTopic($in, $uid, false);
            return Response::redirect('/admin/topics/' . $m[1] . '/edit');
        }
        if (preg_match('#^/admin/topics/([a-z0-9_]{2,64})/(publish|archive)$#', $path, $m) && $req->method === 'POST') {
            if ($m[2] === 'publish') {
                $this->content->publishTopic($m[1], (string) ($req->post['version'] ?? ''), $uid);
            } else {
                $this->content->archiveTopic($m[1], $uid);
            }
            return Response::redirect('/admin/topics/' . $m[1] . '/edit');
        }
        if ($path === '/admin/posts/new') {
            $topic = (string) ($req->query['topic'] ?? '');
            if ($topic === '' || $this->content->topicRow($topic) === null) {
                return Response::redirect('/admin');
            }
            return $this->postForm(null, $topic);
        }
        if ($path === '/admin/posts' && $req->method === 'POST') {
            $video = $this->uploadedVideo($req, $uid);
            $in = $this->content->simplePostInput((string) ($req->post['topic_id'] ?? ''), $req->post, null, $video, false);
            $id = $this->content->createPost($in, $uid);
            if (($req->post['action'] ?? '') === 'publish') {
                $this->content->publishPost($id, $uid, 'نشر', false);
            }
            return Response::redirect('/admin/posts/' . $id . '?saved=' . (($req->post['action'] ?? '') === 'publish' ? 'published' : 'draft'));
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})$#', $path, $m)) {
            $row = $this->content->postRow($m[1]);
            if ($row === null) {
                return $this->page('غير موجود', '<p>المنشور غير موجود.</p>', 404);
            }
            if ($req->method === 'POST') {
                $video = $this->uploadedVideo($req, $uid);
                $in = $this->content->simplePostInput('', $req->post, $this->merged($row), $video, !empty($req->post['remove_video']));
                $this->content->saveDraft($m[1], $in, $uid);
                $publish = ($req->post['action'] ?? '') === 'publish';
                if ($publish) {
                    $this->content->publishPost($m[1], $uid, 'تعديل', false);
                }
                return Response::redirect('/admin/posts/' . $m[1] . '?saved=' . ($publish ? 'published' : 'draft'));
            }
            return $this->postForm($row, '', (string) ($req->query['saved'] ?? ''));
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})/preview$#', $path, $m)) {
            return $this->preview($this->content->postRow($m[1]));
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})/(publish|archive|repost|schedule)$#', $path, $m) && $req->method === 'POST') {
            switch ($m[2]) {
                case 'publish':
                    $this->content->publishPost($m[1], $uid, (string) ($req->post['summary'] ?? ''), !empty($req->post['notify']));
                    break;
                case 'archive':
                    $this->content->archivePost($m[1], $uid);
                    break;
                case 'repost':
                    $this->content->repost($m[1], $uid);
                    break;
                default:
                    $at = Validation::optionalDate((string) ($req->post['publish_at'] ?? ''), 'وقت النشر');
                    if ($at === null) {
                        throw new ValidationError('وقت النشر مطلوب.');
                    }
                    $this->content->schedule($m[1], $at, !empty($req->post['notify']), $uid);
            }
            return Response::redirect('/admin/posts/' . $m[1]);
        }
        if ($path === '/admin/hadith/new') {
            return $this->hadithForm(null);
        }
        if ($path === '/admin/hadith' && $req->method === 'POST') {
            return Response::redirect('/admin/hadith/' . $this->content->saveHadith(null, $req->post, $uid));
        }
        if ($path === '/admin/hadith') {
            return $this->hadithPage((string) ($req->query['collection'] ?? ''));
        }
        if (preg_match('#^/admin/hadith/([0-9a-f-]{36})$#', $path, $m)) {
            if ($req->method === 'POST') {
                $this->content->saveHadith($m[1], $req->post, $uid);
                return Response::redirect('/admin/hadith/' . $m[1]);
            }
            return $this->hadithForm($this->content->hadithRow($m[1]));
        }
        if (preg_match('#^/admin/hadith/([0-9a-f-]{36})/(publish|archive)$#', $path, $m) && $req->method === 'POST') {
            if ($m[2] === 'publish') {
                $this->content->publishHadith($m[1], $uid);
            } else {
                $this->content->archiveHadith($m[1], $uid);
            }
            return Response::redirect('/admin/hadith/' . $m[1]);
        }
        if ($path === '/admin/media') {
            if ($req->method === 'POST' && isset($req->files['file']) && is_array($req->files['file'])) {
                $this->media->upload($req->files['file'], $uid);
                return Response::redirect('/admin/media');
            }
            return $this->mediaPage();
        }
        if ($path === '/admin/audit') {
            return $this->auditPage();
        }
        return $this->page('غير موجود', '<p>الصفحة غير موجودة.</p>', 404);
    }

    // ---- pages ----------------------------------------------------------------------------------

    private function home(Request $req): Response
    {
        $counts = [];
        foreach ($this->content->posts(null, null) as $p) {
            $tid = (string) $p['topic_id'];
            $counts[$tid] = $counts[$tid] ?? ['PUBLISHED' => 0, 'DRAFT' => 0, 'ARCHIVED' => 0];
            $counts[$tid][(string) $p['status']] = ($counts[$tid][(string) $p['status']] ?? 0) + 1;
        }
        $out = '<div class="pagehead"><div><h2>المواضيع</h2><p class="sub">اختر موضوعًا لعرض منشوراته أو إضافة منشور جديد فيه.</p></div>'
            . '<a class="btn ghost" href="/admin/topics/new">موضوع جديد</a></div><div class="topics">';
        foreach ($this->content->topics() as $t) {
            $tid = (string) $t['topic_id'];
            $c = $counts[$tid] ?? ['PUBLISHED' => 0, 'DRAFT' => 0, 'ARCHIVED' => 0];
            $out .= '<article class="topic"><a class="topic-main" href="/admin/topics/' . self::h($tid) . '">'
                . '<h3>' . self::h($t['title']) . '</h3>'
                . ($t['description'] ? '<p>' . self::h($t['description']) . '</p>' : '')
                . '<div class="stats"><span><b>' . (int) $c['PUBLISHED'] . '</b> منشور</span><span><b>' . (int) $c['DRAFT'] . '</b> مسودة</span>'
                . ((string) $t['status'] !== 'PUBLISHED' ? '<span class="pill ' . self::h(strtolower((string) $t['status'])) . '">' . self::h($this->statusAr((string) $t['status'])) . '</span>' : '')
                . '</div></a><div class="topic-actions"><a class="btn small" href="/admin/posts/new?topic=' . self::h($tid) . '">منشور جديد</a>'
                . '<a class="quiet" href="/admin/topics/' . self::h($tid) . '/edit">إعدادات الموضوع</a></div></article>';
        }
        $out .= '</div>';
        return $this->page('لوحة المحتوى', $out, 200, true, false);
    }

    private function topicPage(string $topicId, Request $req): Response
    {
        $topic = $this->content->topicRow($topicId);
        if ($topic === null) {
            return $this->page('غير موجود', '<p>الموضوع غير موجود.</p>', 404);
        }
        $status = (string) ($req->query['status'] ?? '');
        if (!in_array($status, ['', 'PUBLISHED', 'DRAFT', 'ARCHIVED'], true)) {
            $status = '';
        }
        $q = trim((string) ($req->query['q'] ?? ''));
        $rows = $this->content->posts($topicId, $status === '' ? null : $status);
        if ($q !== '') {
            $rows = array_values(array_filter($rows, function ($p) use ($q) {
                return mb_stripos((string) $p['title'] . ' ' . (string) $p['body'], $q, 0, 'UTF-8') !== false;
            }));
        }
        $base = '/admin/topics/' . self::h($topicId);
        $out = '<p class="crumbs"><a href="/admin">المواضيع</a> ‹ ' . self::h($topic['title']) . '</p>'
            . '<div class="pagehead"><div><h2>' . self::h($topic['title']) . '</h2>'
            . ($topic['description'] ? '<p class="sub">' . self::h($topic['description']) . '</p>' : '') . '</div>'
            . '<a class="btn" href="/admin/posts/new?topic=' . self::h($topicId) . '">منشور جديد</a></div>'
            . '<div class="toolbar"><div class="tabs">';
        foreach (['' => 'الكل', 'PUBLISHED' => 'منشور', 'DRAFT' => 'مسودة', 'ARCHIVED' => 'مؤرشف'] as $k => $label) {
            $href = $base . '?status=' . $k . ($q !== '' ? '&q=' . rawurlencode($q) : '');
            $out .= '<a class="tab' . ($k === $status ? ' on' : '') . '" href="' . self::h($href) . '">' . $label . '</a>';
        }
        $out .= '</div><form method="get" class="search"><input type="hidden" name="status" value="' . self::h($status) . '">'
            . '<input type="search" name="q" value="' . self::h($q) . '" placeholder="ابحث في العناوين والنصوص" aria-label="بحث"></form></div>';
        if (!$rows) {
            $out .= '<div class="empty"><p>' . ($q !== '' ? 'لا نتائج مطابقة.' : 'لا توجد منشورات بعد في هذا الموضوع.') . '</p>'
                . '<a class="btn" href="/admin/posts/new?topic=' . self::h($topicId) . '">أضف أول منشور</a></div>';
            return $this->page($topic['title'], $out, 200, true, false);
        }
        $out .= '<ul class="posts">';
        foreach ($rows as $p) {
            $snippet = mb_substr(preg_replace('/\s+/u', ' ', (string) $p['body']), 0, 140, 'UTF-8');
            $out .= '<li><a href="/admin/posts/' . self::h($p['post_id']) . '"><div class="ptitle">' . self::h($p['title'])
                . ($p['video_media_id'] ? ' <span class="pill video">فيديو</span>' : '') . '</div>'
                . '<div class="psnip">' . self::h($snippet) . '</div></a>'
                . '<div class="pmeta"><span class="pill ' . self::h(strtolower((string) $p['status'])) . '">' . self::h($this->statusAr((string) $p['status'])) . '</span>'
                . ($p['draft_payload'] ? '<span class="pill draft">تعديل غير منشور</span>' : '')
                . '<time>' . self::h(substr((string) $p['updated_at'], 0, 10)) . '</time></div></li>';
        }
        $out .= '</ul>';
        return $this->page($topic['title'], $out, 200, true, false);
    }

    /** @param array<string,mixed>|null $t */
    private function topicForm(?array $t): Response
    {
        $isNew = $t === null;
        $t = $t ?? ['topic_id' => '', 'title' => '', 'description' => '', 'section' => 'POSTS', 'sort_order' => 0, 'current_version' => '1.0', 'status' => 'DRAFT'];
        $action = $isNew ? '/admin/topics' : '/admin/topics/' . self::h($t['topic_id']);
        $sections = ['POSTS' => 'المنشورات', 'CHARACTER' => 'حسن الخلق', 'INTENTION' => 'النية', 'PRAYER_LEARNING' => 'تعلّم الصلاة'];
        $opts = '';
        foreach ($sections as $k => $label) {
            $opts .= '<option value="' . $k . '"' . ((string) $t['section'] === $k ? ' selected' : '') . '>' . $label . '</option>';
        }
        $f = ($isNew ? '' : '<p class="crumbs"><a href="/admin">المواضيع</a> ‹ <a href="/admin/topics/' . self::h($t['topic_id']) . '">' . self::h($t['title']) . '</a> ‹ الإعدادات</p>')
            . '<form method="post" action="' . $action . '" class="card">' . $this->csrf()
            . '<label>اسم الموضوع<input name="title" value="' . self::h($t['title']) . '" required maxlength="200"></label>'
            . '<label>وصف مختصر<textarea name="description" rows="3" style="min-height:90px">' . self::h($t['description']) . '</textarea></label>'
            . '<label>يظهر في<select name="section">' . $opts . '</select></label>'
            . '<input type="hidden" name="sort_order" value="' . (int) $t['sort_order'] . '">'
            . '<div class="actions"><button>حفظ</button></div></form>';
        if (!$isNew) {
            $published = (string) $t['status'] === 'PUBLISHED';
            $f .= '<div class="card"><p>الحالة: <span class="pill ' . self::h(strtolower((string) $t['status'])) . '">' . self::h($this->statusAr((string) $t['status'])) . '</span></p>'
                . '<form method="post" action="/admin/topics/' . self::h($t['topic_id']) . '/publish" class="inline">' . $this->csrf()
                . '<input type="hidden" name="version" value="' . self::h(self::nextVersion((string) $t['current_version'], $published)) . '">'
                . '<button>' . ($published ? 'نشر التحديثات' : 'نشر الموضوع') . '</button></form>'
                . '<details><summary>إجراءات أخرى</summary><form method="post" action="/admin/topics/' . self::h($t['topic_id']) . '/archive">' . $this->csrf()
                . '<button class="danger">أرشفة الموضوع</button></form></details></div>';
        }
        return $this->page($isNew ? 'موضوع جديد' : 'إعدادات الموضوع', $f);
    }

    /** The editorial topic version is managed for the editor: a republish raises the minor number. */
    private static function nextVersion(string $current, bool $published): string
    {
        if (!preg_match('/^(\d{1,3})\.(\d{1,3})$/', $current, $m)) {
            return '1.0';
        }
        return $published ? $m[1] . '.' . min(999, (int) $m[2] + 1) : $current;
    }

    /** @param array<string,mixed>|null $p */
    private function postForm(?array $p, string $topicId, string $saved = ''): Response
    {
        $isNew = $p === null;
        $v = $isNew ? ['title' => '', 'body' => '', 'video_media_id' => '', 'thumbnail_media_id' => '', 'topic_id' => $topicId] : $this->merged($p);
        $topic = $this->content->topicRow((string) $v['topic_id']);
        $topicTitle = $topic ? (string) $topic['title'] : '';
        $action = $isNew ? '/admin/posts' : '/admin/posts/' . self::h($p['post_id']);
        $f = '<p class="crumbs"><a href="/admin">المواضيع</a> ‹ <a href="/admin/topics/' . self::h($v['topic_id']) . '">' . self::h($topicTitle) . '</a> ‹ '
            . ($isNew ? 'منشور جديد' : 'تحرير') . '</p>';
        if ($saved === 'published') {
            $f .= '<p class="ok">تم النشر. سيصل المنشور إلى التطبيقات عند مزامنتها التالية.</p>';
        } elseif ($saved === 'draft') {
            $f .= '<p class="ok">حُفظت المسودة. لن يراها المستخدمون حتى تنشرها.</p>';
        }
        if (!$isNew && $p['draft_payload']) {
            $f .= '<p class="note">لهذا المنشور تعديل محفوظ لم يُنشر بعد؛ ما زال المستخدمون يرون النسخة المنشورة.</p>';
        }
        $f .= '<div class="editor"><form method="post" action="' . $action . '" enctype="multipart/form-data" class="card">' . $this->csrf()
            . ($isNew ? '<input type="hidden" name="topic_id" value="' . self::h($topicId) . '">' : '')
            . '<label>عنوان المنشور<input name="title" value="' . self::h($v['title']) . '" required maxlength="300" placeholder="عنوان قصير وواضح"></label>'
            . '<label>نص المنشور<textarea name="body" rows="12" maxlength="20000" placeholder="اكتب نص المنشور هنا">' . self::h($v['body']) . '</textarea></label>'
            . '<div class="field"><span class="flabel">فيديو مرفق (اختياري)</span>';
        if (!empty($v['video_media_id'])) {
            $vid = self::h($v['video_media_id']);
            $poster = !empty($v['thumbnail_media_id']) ? ' poster="/api/v1/media/' . self::h($v['thumbnail_media_id']) . '"' : '';
            $f .= '<video controls preload="metadata" src="/api/v1/media/' . $vid . '"' . $poster . '></video>'
                . '<label class="check"><input type="checkbox" name="remove_video" value="1"> إزالة الفيديو</label>'
                . '<label class="file">استبدال الفيديو<input type="file" name="video" accept="video/mp4,video/webm"></label>';
        } else {
            $f .= '<label class="file">اختر ملف فيديو (MP4 أو WebM)<input type="file" name="video" accept="video/mp4,video/webm"></label>';
        }
        $f .= '<small class="hint">يُرفع الفيديو إلى خادم وَذَكِّر ويُجهَّز للتشغيل على الهواتف دون رفع دقته. لا تُقبل روابط خارجية.</small></div>'
            . '<div class="actions"><button name="action" value="publish">نشر</button><button name="action" value="draft" class="secondary">حفظ كمسودة</button></div></form>';

        $f .= '<aside><div class="card"><h3>المعاينة في التطبيق</h3>' . $this->floatingCard((string) $v['title'], (string) $v['body'], $topicTitle, !empty($v['video_media_id']))
            . '<small class="hint">تظهر هكذا في البطاقة العائمة، ويُفتح النص كاملًا والفيديو داخلها.</small></div>';
        if (!$isNew) {
            $id = self::h($p['post_id']);
            $f .= '<div class="card"><p>الحالة: <span class="pill ' . self::h(strtolower((string) $p['status'])) . '">' . self::h($this->statusAr((string) $p['status'])) . '</span></p>'
                . '<details><summary>إجراءات أخرى</summary>'
                . '<form method="post" action="/admin/posts/' . $id . '/repost">' . $this->csrf()
                . '<button class="secondary">إعادة إرسال للمستخدمين</button></form>'
                . '<form method="post" action="/admin/posts/' . $id . '/archive">' . $this->csrf()
                . '<button class="danger">أرشفة المنشور</button></form></details></div>';
        }
        $f .= '</aside></div>';
        return $this->page($isNew ? 'منشور جديد' : 'تحرير منشور', $f, 200, true, false);
    }

    /** @param array<string,mixed>|null $p */
    private function preview(?array $p): Response
    {
        if ($p === null) {
            return $this->page('غير موجود', '<p>المنشور غير موجود.</p>', 404);
        }
        $v = $this->merged($p);
        $topic = $this->content->topicRow((string) $v['topic_id']);
        return $this->page('معاينة', '<div class="card">' . $this->floatingCard((string) $v['title'], (string) $v['body'], $topic ? (string) $topic['title'] : '', !empty($v['video_media_id'])) . '</div>');
    }

    private function floatingCard(string $title, string $body, string $label, bool $hasVideo): string
    {
        $preview = mb_strlen($body, 'UTF-8') > 180 ? mb_substr($body, 0, 179, 'UTF-8') . '…' : $body;
        return '<div class="fcard"><div class="fhead"><small>' . self::h($label ?: 'المنشورات') . '</small><span class="x">✕</span></div>'
            . ($hasVideo ? '<div class="fvideo">▶</div>' : '')
            . '<b>' . self::h($title ?: 'عنوان المنشور') . '</b><span>' . self::h($preview ?: 'نص المنشور') . '</span>'
            . '<div class="fact"><a>' . ($hasVideo ? '▶ مشاهدة' : 'قراءة المنشور') . '</a><a class="muted">فتح في التطبيق</a></div></div>';
    }

    /** Current row with any pending (unpublished) edit applied. @param array<string,mixed> $p @return array<string,mixed> */
    private function merged(array $p): array
    {
        $d = $p['draft_payload'] ? json_decode((string) $p['draft_payload'], true) : null;
        return is_array($d) && $d ? array_merge($p, $d) : $p;
    }

    /** The optional uploaded video of the post form, stored and validated; null when none was chosen. */
    private function uploadedVideo(Request $req, int $uid): ?string
    {
        $file = $req->files['video'] ?? null;
        if (!is_array($file) || (int) ($file['error'] ?? UPLOAD_ERR_NO_FILE) === UPLOAD_ERR_NO_FILE) {
            return null;
        }
        $id = $this->media->upload($file, $uid);
        $row = $this->media->row($id);
        if ($row === null || $row['kind'] !== 'VIDEO') {
            throw new ValidationError('الملف المرفق يجب أن يكون فيديو (MP4 أو WebM).');
        }
        return $id;
    }

    private function mediaPage(): Response
    {
        $f = '<form method="post" enctype="multipart/form-data" class="card">' . $this->csrf()
            . '<label>رفع صورة أو فيديو (JPEG/PNG/WebP/MP4/WebM)<input type="file" name="file" required accept="image/jpeg,image/png,image/webp,video/mp4,video/webm"></label><button>رفع</button></form>'
            . '<div class="table-wrap"><table><tr><th>الاسم</th><th>النوع</th><th>الحجم</th><th>التاريخ</th></tr>';
        $kinds = ['IMAGE' => 'صورة', 'VIDEO' => 'فيديو', 'SOURCE' => 'الملف الأصلي'];
        foreach ($this->media->list() as $m) {
            $f .= '<tr><td>' . self::h($m['original_name']) . '</td><td>' . self::h($kinds[$m['kind']] ?? $m['kind'])
                . '</td><td>' . number_format((int) $m['size_bytes'] / 1048576, 1) . ' م.ب</td><td>' . self::h(substr((string) $m['created_at'], 0, 10)) . '</td></tr>';
        }
        return $this->page('الوسائط', $f . '</table></div>');
    }

    private function auditPage(): Response
    {
        $f = '<div class="table-wrap"><table><tr><th>الوقت (UTC)</th><th>المحرّر</th><th>الإجراء</th><th>الكيان</th><th>تفاصيل</th></tr>';
        foreach ($this->content->auditLog(200) as $a) {
            $f .= '<tr><td>' . self::h($a['created_at']) . '</td><td>' . self::h($a['display_name'] ?? 'النظام') . '</td><td>' . self::h($a['action'])
                . '</td><td>' . self::h(trim(($a['entity_type'] ?? '') . ' ' . ($a['entity_id'] ?? ''))) . '</td><td>' . self::h($a['details']) . '</td></tr>';
        }
        return $this->page('سجل التدقيق', $f . '</table></div>');
    }

    /** @return array<string,string> topic_id => Arabic title */
    private function topicTitles(): array
    {
        $out = [];
        foreach ($this->content->topics() as $t) {
            $out[(string) $t['topic_id']] = (string) $t['title'];
        }
        return $out;
    }

    /** A dropdown of topic NAMES; the internal code is never shown or typed. */
    private function topicSelect(string $name, string $selected, bool $allowAll): string
    {
        $o = '<select name="' . self::h($name) . '">' . ($allowAll ? '<option value="">كل المواضيع</option>' : '<option value="">— اختر الموضوع —</option>');
        foreach ($this->topicTitles() as $id => $title) {
            $o .= '<option value="' . self::h($id) . '"' . ($id === $selected ? ' selected' : '') . '>' . self::h($title) . '</option>';
        }
        return $o . '</select>';
    }

    private function hadithPage(string $collection): Response
    {
        $f = '<p><a class="btn" href="/admin/hadith/new">+ حديث جديد</a></p><form method="get" class="inline"><select name="collection"><option value="">كل المجموعات</option>';
        foreach ($this->content->hadithCollections() as $c) {
            $f .= '<option value="' . self::h($c) . '"' . ($c === $collection ? ' selected' : '') . '>' . self::h($c) . '</option>';
        }
        $f .= '</select><button>تصفية</button></form><div class="table-wrap"><table><tr><th>المجموعة</th><th>الرقم</th><th>النص</th><th>الدرجة</th><th>الحالة</th></tr>';
        foreach ($this->content->hadithList($collection) as $h) {
            $snippet = mb_substr((string) $h['text'], 0, 90, 'UTF-8') . '…';
            $f .= '<tr><td>' . self::h($h['collection']) . '</td><td>' . self::h($h['number_text']) . '</td><td><a href="/admin/hadith/' . self::h($h['hadith_id']) . '">'
                . self::h($snippet) . '</a></td><td>' . self::h($h['grade']) . '</td><td>' . self::h($this->statusAr((string) $h['status'])) . '</td></tr>';
        }
        return $this->page('الأحاديث', $f . '</table></div>');
    }

    /** @param array<string,mixed>|null $h */
    private function hadithForm(?array $h): Response
    {
        $isNew = $h === null;
        $h = $h ?? ['hadith_id' => '', 'collection' => '', 'number_text' => '', 'text' => '', 'grade' => '', 'narrator' => '', 'source' => '', 'explanation' => '', 'topic_id' => '', 'sort_order' => 0, 'status' => 'DRAFT', 'revision' => 0];
        $f = '<p class="note">لا تُدخل درجة الحديث إلا من مصدرها؛ تُترك فارغة إن لم تكن معلومة ولا تُستنتج.</p>'
            . '<form method="post" action="' . ($isNew ? '/admin/hadith' : '/admin/hadith/' . self::h($h['hadith_id'])) . '" class="card">' . $this->csrf()
            . '<label>الكتاب / المجموعة<input name="collection" value="' . self::h($h['collection']) . '" required maxlength="200"></label>'
            . '<label>رقم الحديث<input name="number_text" value="' . self::h($h['number_text']) . '" maxlength="40"></label>'
            . '<label>نص الحديث<textarea name="text" rows="8" required>' . self::h($h['text']) . '</textarea></label>'
            . '<label>الراوي<input name="narrator" value="' . self::h($h['narrator']) . '" maxlength="300"></label>'
            . '<label>المصدر<input name="source" value="' . self::h($h['source']) . '" maxlength="500"></label>'
            . '<label>الدرجة (من المصدر فقط)<input name="grade" value="' . self::h($h['grade']) . '" maxlength="300"></label>'
            . '<label>الشرح المعتمد (إن وُجد)<textarea name="explanation" rows="4">' . self::h($h['explanation']) . '</textarea></label>'
            . '<label>الموضوع ' . $this->topicSelect('topic_id', (string) $h['topic_id'], false) . '</label>'
            . '<label>الترتيب<input type="number" name="sort_order" value="' . (int) $h['sort_order'] . '"></label>'
            . '<button>حفظ</button></form>';
        if (!$isNew) {
            $id = self::h($h['hadith_id']);
            $f .= '<div class="card"><p>الحالة: <b>' . self::h($this->statusAr((string) $h['status'])) . '</b> · الإصدار ' . (int) $h['revision'] . '</p>'
                . '<form method="post" action="/admin/hadith/' . $id . '/publish" class="inline">' . $this->csrf() . '<button>نشر</button></form>'
                . '<form method="post" action="/admin/hadith/' . $id . '/archive">' . $this->csrf() . '<button class="danger">أرشفة</button></form></div>';
        }
        return $this->page($isNew ? 'حديث جديد' : 'تحرير حديث', $f);
    }

    // ---- helpers --------------------------------------------------------------------------------

    private function csrf(): string
    {
        return '<input type="hidden" name="_csrf" value="' . self::h($this->auth->csrfToken()) . '">';
    }

    /** @param array<int,string> $options */
    private function select(string $name, array $options, string $selected, bool $allowEmpty = false): string
    {
        $o = '<select name="' . self::h($name) . '">' . ($allowEmpty ? '<option value="">—</option>' : '');
        foreach ($options as $opt) {
            $o .= '<option value="' . self::h($opt) . '"' . ($opt === $selected ? ' selected' : '') . '>' . self::h($opt) . '</option>';
        }
        return $o . '</select>';
    }

    private function statusAr(string $s): string
    {
        return ['DRAFT' => 'مسودة', 'PUBLISHED' => 'منشور', 'ARCHIVED' => 'مؤرشف'][$s] ?? $s;
    }

    private function page(string $title, string $body, int $status = 200, bool $nav = true, bool $heading = true): Response
    {
        $menu = '';
        if ($nav) {
            $menu = '<nav><a href="/admin">المواضيع</a><a href="/admin/hadith">الأحاديث</a><a href="/admin/media">الوسائط</a><a href="/admin/audit">السجل</a>'
                . '<form method="post" action="/admin/logout" class="logout">' . $this->csrf() . '<button class="link">خروج</button></form></nav>';
        }
        // Palette from the app's design tokens (navy #013956, teal accent #7FD1C1).
        $css = ':root{--navy:#013956;--navy2:#0b4a6b;--accent:#7fd1c1;--accent2:#2f9e8a;--bg:#f4f7f9;--card:#fff;--line:#dfe7ec;--text:#12303f;--muted:#5f7684;--danger:#b3261e}'
            . '*{box-sizing:border-box}body{font-family:"Noto Kufi Arabic","Segoe UI",Tahoma,system-ui,sans-serif;background:var(--bg);color:var(--text);margin:0;line-height:1.6}'
            . 'header{background:var(--navy);color:#fff;padding:14px 24px;display:flex;align-items:center;gap:12px}header h1{margin:0;font-size:1.05rem;font-weight:700}header .brand{color:var(--accent)}'
            . 'nav{display:flex;gap:4px;align-items:center;padding:0 16px;background:#fff;border-bottom:1px solid var(--line);overflow-x:auto}'
            . 'nav a{color:var(--muted);text-decoration:none;padding:12px 14px;border-bottom:2px solid transparent;white-space:nowrap}nav a:hover{color:var(--navy);border-bottom-color:var(--accent)}'
            . 'nav .logout{margin-inline-start:auto}main{max-width:1120px;margin:0 auto;padding:24px 20px 48px}'
            . 'h2{margin:0 0 4px;font-size:1.35rem}h3{margin:0 0 6px;font-size:1.05rem}.sub{margin:0;color:var(--muted)}'
            . '.pagehead{display:flex;justify-content:space-between;align-items:flex-end;gap:16px;margin:0 0 20px;flex-wrap:wrap}'
            . '.crumbs{color:var(--muted);font-size:.85rem;margin:0 0 10px}.crumbs a{color:var(--muted)}'
            . '.card{background:var(--card);border:1px solid var(--line);border-radius:16px;padding:18px;margin:0 0 16px;box-shadow:0 1px 2px #0a2a3a0d}'
            . '.card.narrow{max-width:400px;margin:40px auto}'
            . '.topics{display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:16px}'
            . '.topic{background:var(--card);border:1px solid var(--line);border-radius:18px;display:flex;flex-direction:column;overflow:hidden;transition:box-shadow .15s,transform .15s}'
            . '.topic:hover{box-shadow:0 8px 24px #0a2a3a1a;transform:translateY(-2px)}.topic-main{display:block;padding:20px 20px 12px;color:inherit;text-decoration:none;flex:1;border-top:4px solid var(--accent)}'
            . '.topic-main p{color:var(--muted);margin:0 0 10px;font-size:.92rem}.stats{display:flex;gap:14px;align-items:center;color:var(--muted);font-size:.88rem}.stats b{color:var(--navy);font-size:1.1rem}'
            . '.topic-actions{display:flex;justify-content:space-between;align-items:center;padding:12px 20px;border-top:1px solid var(--line);background:#fafcfd}'
            . 'label{display:block;margin:0 0 16px;font-weight:600;font-size:.92rem}.flabel{display:block;font-weight:600;font-size:.92rem;margin-bottom:8px}'
            . 'input,select,textarea{display:block;width:100%;padding:11px 12px;border:1px solid #c4d3dc;border-radius:10px;font:inherit;font-weight:400;margin-top:6px;background:#fff;color:var(--text)}'
            . 'textarea{resize:vertical;min-height:220px;line-height:1.8}input:focus,textarea:focus,select:focus{outline:2px solid var(--accent);border-color:var(--accent2)}'
            . 'label.check{display:flex;gap:8px;align-items:center;font-weight:400}label.check input{width:auto;margin:0}label.file input{padding:9px;background:#f7fafb}'
            . '.hint{display:block;color:var(--muted);font-size:.8rem;margin-top:4px}'
            . 'button,.btn{background:var(--navy);color:#fff;border:0;border-radius:10px;padding:10px 20px;font:inherit;font-weight:600;cursor:pointer;text-decoration:none;display:inline-block}'
            . 'button:hover,.btn:hover{background:var(--navy2)}.btn.small{padding:7px 14px;font-size:.88rem}.btn.ghost,button.secondary{background:#fff;color:var(--navy);border:1px solid #c4d3dc}'
            . 'button.danger{background:#fff;color:var(--danger);border:1px solid #e7b9b5}button.link{background:none;color:var(--muted);padding:12px 8px}'
            . 'a.quiet{color:var(--muted);font-size:.85rem;text-decoration:none}a.quiet:hover{color:var(--navy)}'
            . '.actions{display:flex;gap:10px;margin-top:20px;flex-wrap:wrap}.editor{display:grid;grid-template-columns:minmax(0,1fr) 360px;gap:20px;align-items:start}'
            . '@media (max-width:900px){.editor{grid-template-columns:1fr}}details summary{cursor:pointer;color:var(--muted);margin-bottom:10px}details form{margin:8px 0}'
            . 'video{width:100%;max-height:360px;border-radius:12px;background:#000;margin-bottom:10px}'
            . '.toolbar{display:flex;justify-content:space-between;gap:12px;align-items:center;margin:0 0 14px;flex-wrap:wrap}.tabs{display:flex;gap:6px;flex-wrap:wrap}'
            . '.tab{padding:7px 14px;border-radius:999px;background:#fff;border:1px solid var(--line);color:var(--muted);text-decoration:none;font-size:.88rem}.tab.on{background:var(--navy);border-color:var(--navy);color:#fff}'
            . '.search input{margin:0;min-width:260px;border-radius:999px}'
            . '.posts{list-style:none;margin:0;padding:0;background:#fff;border:1px solid var(--line);border-radius:16px;overflow:hidden}'
            . '.posts li{display:flex;justify-content:space-between;gap:16px;padding:14px 18px;border-top:1px solid var(--line);align-items:center}.posts li:first-child{border-top:0}'
            . '.posts li>a{color:inherit;text-decoration:none;flex:1;min-width:0}.ptitle{font-weight:700}.psnip{color:var(--muted);font-size:.88rem;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}'
            . '.pmeta{display:flex;gap:8px;align-items:center;color:var(--muted);font-size:.8rem;white-space:nowrap}'
            . '.pill{display:inline-block;border-radius:999px;padding:2px 10px;font-size:.75rem;font-weight:600;background:#eef3f6;color:var(--muted)}'
            . '.pill.published{background:#e3f6f1;color:#1c7a68}.pill.draft{background:#fff4d9;color:#8a6200}.pill.archived{background:#eceff1;color:#6b7c86}.pill.video{background:#e7eefc;color:#2b4f9e}'
            . '.empty{text-align:center;padding:48px 16px;background:#fff;border:1px dashed #c4d3dc;border-radius:16px;color:var(--muted)}'
            . '.table-wrap{overflow-x:auto;background:#fff;border:1px solid var(--line);border-radius:16px}table{border-collapse:collapse;width:100%}'
            . 'th,td{border-bottom:1px solid var(--line);padding:10px 14px;text-align:right;font-size:.88rem}th{background:#fafcfd;color:var(--muted);font-weight:600}'
            . '.err{color:var(--danger);background:#fdeceb;border:1px solid #f3c9c5;padding:10px 14px;border-radius:10px}.ok{color:#1c7a68;background:#e3f6f1;border:1px solid #bfe7dc;padding:10px 14px;border-radius:10px}'
            . '.note{background:#fff7e0;border:1px solid #ecd994;padding:10px 14px;border-radius:10px}form.inline{display:flex;gap:8px;align-items:center;flex-wrap:wrap}form.inline input,form.inline select{width:auto;margin:0}'
            . '.fcard{display:flex;flex-direction:column;gap:6px;background:var(--navy);color:#fff;border-radius:20px;padding:14px 16px;box-shadow:0 10px 30px #01395640}'
            . '.fhead{display:flex;justify-content:space-between;align-items:center}.fhead small{color:var(--accent);font-weight:700}.fhead .x{display:inline-flex;width:30px;height:30px;border-radius:50%;background:#ffffff24;align-items:center;justify-content:center}'
            . '.fvideo{height:150px;border-radius:12px;background:#000;display:flex;align-items:center;justify-content:center;font-size:2rem}'
            . '.fcard b{font-size:1.05rem}.fcard span{color:#e6eef2;font-size:.92rem;white-space:pre-line}.fact{display:flex;gap:8px;margin-top:6px}'
            . '.fact a{background:var(--accent);color:var(--navy);border-radius:999px;padding:6px 14px;font-weight:700;font-size:.85rem}.fact a.muted{background:none;color:#fff;border:1px solid #b8c7d1}code{font-size:.8rem;word-break:break-all}';
        return Response::html($status,
            '<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
            . '<meta name="robots" content="noindex,nofollow"><title>' . self::h($title) . ' — وَذَكِّر</title><style>' . $css . '</style></head><body>'
            . '<header><h1><span class="brand">وَذَكِّر</span> · إدارة المحتوى</h1></header>' . $menu . '<main>' . ($heading ? '<h2>' . self::h($title) . '</h2>' : '') . $body . '</main></body></html>');
    }
}
