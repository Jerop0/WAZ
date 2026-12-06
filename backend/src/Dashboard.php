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
        $csp = "default-src 'none'; style-src 'unsafe-inline'; img-src 'self' data:; form-action 'self'; base-uri 'none'; frame-ancestors 'none'";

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
            $r = $this->page('تعذّر الحفظ', '<p class="err">' . self::h($e->getMessage()) . '</p><p><a href="javascript:history.back()">رجوع</a></p>', 422);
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
            return $this->postForm(null, $req->query['topic'] ?? '');
        }
        if ($path === '/admin/posts' && $req->method === 'POST') {
            $id = $this->content->createPost($req->post, $uid);
            return Response::redirect('/admin/posts/' . $id);
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})$#', $path, $m)) {
            if ($req->method === 'POST') {
                $this->content->saveDraft($m[1], $req->post, $uid);
                return Response::redirect('/admin/posts/' . $m[1]);
            }
            return $this->postForm($this->content->postRow($m[1]), '');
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
        $topicFilter = (string) ($req->query['topic'] ?? '');
        $statusFilter = (string) ($req->query['status'] ?? '');
        $manifest = $this->content->manifest();
        $out = '<div class="card"><b>رقم المحتوى الحالي:</b> ' . (int) $manifest['revision']
            . ' &nbsp;·&nbsp; <small>آخر تحديث ' . self::h($manifest['updatedAt']) . '</small></div>';

        $out .= '<h2>المواضيع</h2><p><a class="btn" href="/admin/topics/new">+ موضوع جديد</a></p><div class="grid">';
        foreach ($this->content->topics() as $t) {
            $out .= '<div class="card"><h3>' . self::h($t['title']) . '</h3><small>' . self::h($t['topic_id'])
                . ' · الإصدار ' . self::h($t['current_version']) . ' · ' . self::h($this->statusAr((string) $t['status'])) . '</small>'
                . '<p><a href="/admin/topics/' . self::h($t['topic_id']) . '/edit">تحرير</a> · <a href="/admin?topic=' . self::h($t['topic_id']) . '">منشوراته</a>'
                . ' · <a href="/admin/posts/new?topic=' . self::h($t['topic_id']) . '">+ منشور</a></p></div>';
        }
        $out .= '</div><h2>المنشورات حسب الموضوع</h2>'
            . '<form method="get" class="inline">' . $this->topicSelect('topic', $topicFilter, true)
            . '<select name="status"><option value="">كل الحالات</option>';
        foreach (['DRAFT', 'PUBLISHED', 'ARCHIVED'] as $s) {
            $out .= '<option value="' . $s . '"' . ($statusFilter === $s ? ' selected' : '') . '>' . self::h($this->statusAr($s)) . '</option>';
        }
        $out .= '</select><button>تصفية</button></form>';
        $byTopic = [];
        foreach ($this->content->posts($topicFilter, $statusFilter) as $p) {
            $byTopic[(string) $p['topic_id']][] = $p;
        }
        $titles = $this->topicTitles();
        foreach ($byTopic as $tid => $rows) {
            $out .= '<h3>' . self::h($titles[$tid] ?? $tid) . ' <small>(' . count($rows) . ')</small></h3>'
                . '<div class="table-wrap"><table><tr><th>العنوان</th><th>النوع</th><th>الحالة</th><th>الإصدار</th><th>آخر تعديل</th></tr>';
            foreach ($rows as $p) {
                $pending = $p['draft_payload'] ? ' <span class="tag">مسودة معلّقة</span>' : '';
                $out .= '<tr><td><a href="/admin/posts/' . self::h($p['post_id']) . '">' . self::h($p['title']) . '</a>' . $pending . '</td><td>'
                    . self::h($p['type']) . '</td><td>' . self::h($this->statusAr((string) $p['status'])) . '</td><td>' . (int) $p['post_revision']
                    . '</td><td>' . self::h($p['updated_at']) . '</td></tr>';
            }
            $out .= '</table></div>';
        }
        if (!$byTopic) {
            $out .= '<p>لا توجد منشورات.</p>';
        }
        return $this->page('لوحة المحتوى', $out);
    }

    /** @param array<string,mixed>|null $t */
    private function topicForm(?array $t): Response
    {
        $isNew = $t === null;
        $t = $t ?? ['topic_id' => '', 'title' => '', 'description' => '', 'section' => 'POSTS', 'sort_order' => 0, 'current_version' => '1.0', 'status' => 'DRAFT'];
        $action = $isNew ? '/admin/topics' : '/admin/topics/' . self::h($t['topic_id']);
        $f = '<form method="post" action="' . $action . '" class="card">' . $this->csrf()
            . '<label>العنوان<input name="title" value="' . self::h($t['title']) . '" required maxlength="200"></label>'
            . '<label>الوصف<textarea name="description" rows="3">' . self::h($t['description']) . '</textarea></label>'
            . '<label>القسم' . $this->select('section', Validation::SECTIONS, (string) $t['section']) . '</label>'
            . '<label>الترتيب<input type="number" name="sort_order" value="' . (int) $t['sort_order'] . '"></label>'
            . '<button>حفظ</button></form>';
        if (!$isNew) {
            $f .= '<div class="card"><h3>نشر إصدار الموضوع</h3><p>الحالة: ' . self::h($this->statusAr((string) $t['status'])) . ' · الإصدار الحالي ' . self::h($t['current_version'])
                . '. إصدار الموضوع تسمية تحريرية مستقلة عن إصدارات المنشورات.</p>'
                . '<form method="post" action="/admin/topics/' . self::h($t['topic_id']) . '/publish" class="inline">' . $this->csrf()
                . '<input name="version" value="' . self::h($t['current_version']) . '" pattern="\d{1,3}\.\d{1,3}" size="6"><button>نشر الإصدار</button></form>'
                . '<form method="post" action="/admin/topics/' . self::h($t['topic_id']) . '/archive" onsubmit="return confirm(\'أرشفة الموضوع؟\')">' . $this->csrf() . '<button class="danger">أرشفة الموضوع</button></form></div>';
        }
        return $this->page($isNew ? 'موضوع جديد' : 'تحرير موضوع', $f);
    }

    /** @param array<string,mixed>|null $p */
    private function postForm(?array $p, string $topicHint): Response
    {
        $isNew = $p === null;
        $draft = [];
        if (!$isNew && $p['draft_payload']) {
            $d = json_decode((string) $p['draft_payload'], true);
            $draft = is_array($d) ? $d : [];
        }
        $v = $isNew
            ? ['topic_id' => $topicHint, 'section' => 'POSTS', 'type' => 'ARTICLE', 'title' => '', 'body' => '', 'category' => '', 'language' => 'ar', 'source' => '', 'author' => '', 'reference_text' => '', 'grade' => '', 'thumbnail_media_id' => '', 'video_media_id' => '', 'video_url' => '', 'notification_eligible' => 1, 'sort_order' => 0, 'expires_at' => '']
            : array_merge($p, $draft);
        $action = $isNew ? '/admin/posts' : '/admin/posts/' . self::h($p['post_id']);
        $f = '';
        if (!$isNew && $draft) {
            $f .= '<p class="note">يوجد تعديل معلّق (مسودة) لم يُنشر بعد. المنشور الحي لم يتغيّر.</p>';
        }
        $f .= '<form method="post" action="' . $action . '" class="card" id="postform">' . $this->csrf()
            . '<label>الموضوع ' . $this->topicSelect('topic_id', (string) $v['topic_id'], false) . '</label>'
            . '<label>القسم' . $this->select('section', Validation::SECTIONS, (string) $v['section']) . '</label>'
            . '<label>النوع' . $this->select('type', Validation::TYPES, (string) $v['type']) . '</label>'
            . '<label>العنوان<input name="title" id="f-title" value="' . self::h($v['title']) . '" required maxlength="300"></label>'
            . '<label>النص<textarea name="body" id="f-body" rows="9" maxlength="20000">' . self::h($v['body']) . '</textarea></label>'
            . '<label>التصنيف في التذكيرات' . $this->select('category', Validation::CATEGORIES, (string) ($v['category'] ?? ''), true) . '</label>'
            . '<label>المصدر<input name="source" value="' . self::h($v['source']) . '" maxlength="500"></label>'
            . '<label>المؤلف<input name="author" value="' . self::h($v['author']) . '" maxlength="200"></label>'
            . '<label>المرجع<input name="reference_text" value="' . self::h($v['reference_text']) . '" maxlength="500"></label>'
            . '<label>الدرجة (إن وُجدت ولا تُستنتج)<input name="grade" value="' . self::h($v['grade']) . '" maxlength="200"></label>'
            . '<label>معرّف الصورة المصغّرة<input name="thumbnail_media_id" value="' . self::h($v['thumbnail_media_id']) . '"></label>'
            . '<label>معرّف الفيديو المرفوع<input name="video_media_id" value="' . self::h($v['video_media_id']) . '"></label>'
            . '<label>أو رابط فيديو خارجي (https)<input name="video_url" value="' . self::h($v['video_url']) . '"></label>'
            . '<label><input type="checkbox" name="notification_eligible" value="1"' . ((int) $v['notification_eligible'] ? ' checked' : '') . '> يصلح للتذكيرات</label>'
            . '<label>الترتيب<input type="number" name="sort_order" value="' . (int) $v['sort_order'] . '"></label>'
            . '<label>تاريخ الانتهاء (UTC، اختياري)<input name="expires_at" value="' . self::h($v['expires_at']) . '" placeholder="2027-01-31 00:00"></label>'
            . '<button>حفظ كمسودة</button></form>';

        if (!$isNew) {
            $id = self::h($p['post_id']);
            $f .= '<div class="card"><h3>معاينة البطاقة العائمة</h3>' . $this->floatingCard((string) $v['title'], (string) $v['body'], (string) ($v['category'] ?? ''))
                . '<p><a href="/admin/posts/' . $id . '/preview" target="_blank" rel="noopener">فتح المعاينة</a></p></div>';
            $f .= '<div class="card"><h3>النشر</h3><p>الحالة: <b>' . self::h($this->statusAr((string) $p['status'])) . '</b> · إصدار المنشور ' . (int) $p['post_revision']
                . ' · المعرّف الثابت <code>' . $id . '</code></p>'
                . '<form method="post" action="/admin/posts/' . $id . '/publish">' . $this->csrf()
                . '<label>ملخص التغيير<input name="summary" maxlength="500"></label>'
                . '<label><input type="checkbox" name="notify" value="1"> إشعار المستخدمين بهذا التحديث (يجعل المنشور المعدَّل قابلًا للإرسال من جديد)</label>'
                . '<button>نشر</button></form>'
                . '<form method="post" action="/admin/posts/' . $id . '/schedule" class="inline">' . $this->csrf()
                . '<input name="publish_at" placeholder="2026-12-20 06:00 (UTC)" required><label><input type="checkbox" name="notify" value="1"> إشعار</label><button>جدولة</button></form>'
                . '<form method="post" action="/admin/posts/' . $id . '/repost" onsubmit="return confirm(\'إعادة نشر هذا المنشور للمستخدمين؟\')">' . $this->csrf() . '<button>إعادة نشر</button></form>'
                . '<form method="post" action="/admin/posts/' . $id . '/archive" onsubmit="return confirm(\'أرشفة المنشور وإزالته من التذكيرات؟\')">' . $this->csrf() . '<button class="danger">أرشفة</button></form></div>';
            $f .= '<div class="card"><h3>سجل الإصدارات</h3><ul>';
            foreach ($this->content->revisions((string) $p['post_id']) as $r) {
                $f .= '<li>الإصدار ' . (int) $r['current_revision'] . ' — ' . self::h($r['created_at']) . ' — ' . self::h($r['change_summary'])
                    . ((int) $r['notify_users'] ? ' <span class="tag">إشعار</span>' : '') . '</li>';
            }
            $f .= '</ul></div>';
        }
        return $this->page($isNew ? 'منشور جديد' : 'تحرير منشور', $f);
    }

    /** @param array<string,mixed>|null $p */
    private function preview(?array $p): Response
    {
        if ($p === null) {
            return $this->page('غير موجود', '<p>المنشور غير موجود.</p>', 404);
        }
        $d = $p['draft_payload'] ? json_decode((string) $p['draft_payload'], true) : [];
        $v = is_array($d) && $d ? array_merge($p, $d) : $p;
        return $this->page('معاينة', '<p>هكذا تظهر البطاقة العائمة في التطبيق (تقريبية):</p>'
            . $this->floatingCard((string) $v['title'], (string) $v['body'], (string) ($v['category'] ?? '')));
    }

    private function floatingCard(string $title, string $body, string $category): string
    {
        $label = ['adhkar' => 'ذكر', 'prayer' => 'الصلاة', 'hereafter' => 'الموت والآخرة', 'work_rizq' => 'العمل والرزق', 'intention' => 'النية'][$category] ?? 'تذكير';
        $preview = mb_strlen($body, 'UTF-8') > 140 ? mb_substr($body, 0, 139, 'UTF-8') . '…' : $body;
        return '<div class="fcard"><small>' . self::h($label) . '</small><b>' . self::h($title) . '</b><span>' . self::h($preview)
            . '</span><div><a>فتح</a> <a class="muted">إغلاق</a></div></div>';
    }

    private function mediaPage(): Response
    {
        $f = '<form method="post" enctype="multipart/form-data" class="card">' . $this->csrf()
            . '<label>رفع صورة أو فيديو (JPEG/PNG/WebP/MP4/WebM)<input type="file" name="file" required accept="image/jpeg,image/png,image/webp,video/mp4,video/webm"></label><button>رفع</button></form>'
            . '<div class="table-wrap"><table><tr><th>المعرّف</th><th>النوع</th><th>الاسم</th><th>الحجم</th><th>SHA-256</th></tr>';
        foreach ($this->media->list() as $m) {
            $f .= '<tr><td><code>' . self::h($m['media_id']) . '</code></td><td>' . self::h($m['kind']) . '</td><td>' . self::h($m['original_name'])
                . '</td><td>' . number_format((int) $m['size_bytes']) . '</td><td><code>' . self::h(substr((string) $m['sha256'], 0, 12)) . '…</code></td></tr>';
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
                . '<form method="post" action="/admin/hadith/' . $id . '/archive" onsubmit="return confirm(\'أرشفة الحديث؟\')">' . $this->csrf() . '<button class="danger">أرشفة</button></form></div>';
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

    private function page(string $title, string $body, int $status = 200, bool $nav = true): Response
    {
        $menu = '';
        if ($nav) {
            $menu = '<nav><a href="/admin">الرئيسية</a><a href="/admin/hadith">الأحاديث</a><a href="/admin/media">الوسائط</a><a href="/admin/audit">السجل</a>'
                . '<form method="post" action="/admin/logout" class="inline">' . $this->csrf() . '<button class="link">خروج</button></form></nav>';
        }
        $css = 'body{font-family:system-ui,"Segoe UI",Tahoma,sans-serif;background:#f3f6f8;color:#12303f;margin:0}'
            . 'header{background:#013956;color:#fff;padding:12px 16px}header h1{margin:0;font-size:1.1rem}'
            . 'nav{display:flex;gap:16px;align-items:center;padding:10px 16px;background:#fff;border-bottom:1px solid #d6e0e6}nav a{color:#013956}'
            . 'main{max-width:960px;margin:0 auto;padding:16px}.card{background:#fff;border:1px solid #d6e0e6;border-radius:12px;padding:14px;margin:0 0 14px}'
            . '.card.narrow{max-width:380px;margin:30px auto}.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(240px,1fr));gap:12px}'
            . 'label{display:block;margin:10px 0;font-size:.9rem}input,select,textarea{display:block;width:100%;box-sizing:border-box;padding:8px;border:1px solid #b9c8d1;border-radius:8px;font:inherit;margin-top:4px}'
            . 'input[type=checkbox]{display:inline;width:auto}button,.btn{background:#013956;color:#fff;border:0;border-radius:8px;padding:9px 16px;font:inherit;cursor:pointer;text-decoration:none;display:inline-block;margin-top:8px}'
            . 'button.danger{background:#a4262c}button.link{background:none;color:#013956;margin:0;padding:0}form.inline{display:flex;gap:8px;align-items:center;flex-wrap:wrap}'
            . '.table-wrap{overflow-x:auto}table{border-collapse:collapse;width:100%;background:#fff}th,td{border:1px solid #d6e0e6;padding:8px;text-align:right;font-size:.88rem}'
            . '.err{color:#a4262c}.note{background:#fff7e0;border:1px solid #e8d48a;padding:8px;border-radius:8px}.tag{background:#e3f4f0;border-radius:6px;padding:1px 6px;font-size:.75rem}'
            . '.fcard{display:flex;flex-direction:column;gap:4px;background:#013956;color:#fff;border-radius:16px;padding:12px 14px;max-width:340px;margin:8px 0 8px auto;box-shadow:0 4px 14px #0003}'
            . '.fcard small{color:#7fd1c1;font-weight:700}.fcard span{color:#e6eef2;font-size:.9rem}.fcard a{color:#7fd1c1;font-weight:700}.fcard a.muted{color:#b8c7d1;font-weight:400}code{font-size:.8rem;word-break:break-all}';
        return Response::html($status,
            '<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
            . '<meta name="robots" content="noindex,nofollow"><title>' . self::h($title) . ' — وَذَكِّر</title><style>' . $css . '</style></head><body>'
            . '<header><h1>وَذَكِّر — لوحة المحتوى</h1></header>' . $menu . '<main><h2>' . self::h($title) . '</h2>' . $body . '</main></body></html>');
    }
}
