<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * «سطور الإشعارات», «أسماء الله الحسنى» and «النوايا»: for someone who has never seen a program. He picks a prayer
 * and a time, sees the notification as on the phone, and taps the line he wants to change. Every rule lives in
 * LineBook; this class only draws pages and reads forms. Dashboard has verified the session and the CSRF token.
 */
final class LineDashboard
{
    private const ACTIONS = ['create' => 'كتابة السطر', 'import' => 'أُضيف من محتوى التطبيق', 'save' => 'تعديل', 'publish' => 'نشر', 'unpublish' => 'إلغاء النشر',
        'review' => 'إرسال للمراجعة', 'archive' => 'أرشفة', 'restore' => 'استعادة', 'rollback' => 'رجوع إلى نص سابق', 'off' => 'إيقاف السطر', 'on' => 'تشغيل السطر'];

    /** @var LineBook */
    private $book;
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

    public function __construct(LineBook $book, Editorial $ed, ContentService $content, Auth $auth, callable $page, callable $csrf)
    {
        $this->book = $book;
        $this->ed = $ed;
        $this->content = $content;
        $this->auth = $auth;
        $this->page = $page;
        $this->csrf = $csrf;
    }

    private static function h($v): string
    {
        return htmlspecialchars((string) $v, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
    }

    private static function n(int $n): string
    {
        return TemplateRenderer::digits($n);
    }

    private function page(string $title, string $body, int $status = 200): Response
    {
        return ($this->page)($title, $body, $status);
    }

    private function forbidden(): Response
    {
        return $this->page('غير مسموح', '<p class="err">النشر والإيقاف للمدير فقط. احفظ السطر، ثم اطلب من المدير نشره.</p>', 403);
    }

    /** @return Response|null null when the path is not one of these pages */
    public function route(Request $req, string $path, int $uid): ?Response
    {
        $post = $req->method === 'POST';
        $admin = $this->auth->can('admin');
        $m = [];
        if (!$post && ($path === '/admin/names' || $path === '/admin/intentions')) {
            return $this->listPage($path === '/admin/names');
        }
        if (!$post && ($path === '/admin/e/name' || $path === '/admin/e/intention')) {
            // The old pages, which the phones never read. Their texts are in the two pages above.
            return Response::redirect($path === '/admin/e/name' ? '/admin/names' : '/admin/intentions');
        }
        if ($path === '/admin/lines' && !$post) {
            return $this->home($req);
        }
        if ($path === '/admin/lines/order' && $post) {
            if (!$admin) {
                return $this->forbidden();
            }
            $sections = array_filter((array) ($req->post['sections'] ?? []), 'is_string');
            $open = array_filter((array) ($req->post['open'] ?? []), 'is_string');
            if (!empty($req->post['usual'])) {
                $sections = $open = array_keys(LineBook::SECTIONS);
            }
            $this->book->saveOrder((string) ($req->post['scope'] ?? ''), array_values(array_intersect($sections, $open)), $uid);
            return Response::redirect('/admin/lines?' . self::where($req->post) . '&saved=order');
        }
        if ($path === '/admin/lines/search' && !$post) {
            return $this->searchPage((string) ($req->query['q'] ?? ''));
        }
        if ($path === '/admin/lines/check' && !$post) {
            return $this->checkPage();
        }
        if ($path === '/admin/lines/ayah' && !$post) {
            return $this->ayah($req);
        }
        if ($path === '/admin/lines/new') {
            return $post ? $this->store(null, $req, $uid) : $this->form(null, $req);
        }
        if (preg_match('#^/admin/lines/(\d{1,6})(?:/(on|off|back))?$#', $path, $m)) {
            $line = $this->book->byNumber((int) $m[1]);
            if ($line === null) {
                return $this->page('غير موجود', '<p class="err">لا يوجد سطر بهذا الرقم.</p>' . $this->searchBox(''), 404);
            }
            $action = $m[2] ?? '';
            if (!$post) {
                return $action === '' ? $this->form($line, $req) : null;
            }
            if ($action === '') {
                return $this->store($line, $req, $uid);
            }
            if (!$admin) {
                return $this->forbidden();
            }
            $back = '/admin/lines/' . $line['no'] . '?' . self::where($req->post);
            if ($action === 'back') {
                return Response::redirect($back . '&saved=' . ($this->book->goBack($line['id'], (int) ($req->post['version_id'] ?? 0), $uid) ? 'back' : 'back_draft'));
            }
            $this->book->switchLine($line['id'], $action === 'on', $uid);
            return Response::redirect($back . '&saved=' . $action);
        }
        return null;
    }

    /** The place the visitor came from, kept through every link and form. @param array<string,mixed> $in */
    private static function where(array $in): string
    {
        [$moment, $prayer] = self::place($in);
        return http_build_query(array_filter(['m' => $moment, 'p' => $prayer], 'strlen'));
    }

    /** @param array<string,mixed> $in @return array{0:string,1:string} moment and prayer ('' in the morning and evening) */
    private static function place(array $in): array
    {
        $moment = is_string($in['m'] ?? null) && isset(LineBook::MOMENTS[$in['m']]) ? $in['m'] : 'at';
        $prayer = is_string($in['p'] ?? null) && isset(EditorialSchema::PRAYERS[$in['p']]) ? $in['p'] : 'fajr';
        return [$moment, in_array($moment, ['morning', 'evening'], true) ? '' : $prayer];
    }

    private function searchBox(string $q): string
    {
        return '<form method="get" action="/admin/lines/search" class="card findline"><label>ابحث عن سطر<input type="search" name="q" value="' . self::h($q)
            . '" placeholder="اكتب كلمات منه كما رأيتها، أو رقمه"></label><button class="big">بحث</button></form>';
    }

    // ---- the notification -----------------------------------------------------------------------

    private function home(Request $req): Response
    {
        [$moment, $prayer] = self::place($req->query);
        $turn = max(0, min(500, (int) ($req->query['n'] ?? 0)));
        $where = self::where($req->query);
        $chip = function (string $label, array $to, bool $on): string {
            return '<a class="bigchip' . ($on ? ' on' : '') . '" href="/admin/lines?' . self::h(http_build_query(array_filter($to, 'strlen'))) . '">' . $label . '</a>';
        };
        $out = '<div class="pagehead"><div><h2>سطور الإشعارات</h2><p class="sub">اختر الوقت، ثم اضغط على أي سطر في الإشعار لتعدّله.</p></div></div>';
        $out .= $this->saved((string) ($req->query['saved'] ?? ''));
        $out .= $this->searchBox('');
        $out .= '<h3>١. أي صلاة؟</h3><div class="bigchips">';
        foreach (EditorialSchema::PRAYERS as $p => $label) {
            $out .= $chip($label, ['p' => $p, 'm' => $prayer === '' ? 'at' : $moment], $p === $prayer);
        }
        $out .= $chip('صباحًا', ['m' => 'morning'], $moment === 'morning') . $chip('مساءً', ['m' => 'evening'], $moment === 'evening') . '</div>';
        if ($prayer !== '') {
            $out .= '<h3>٢. متى؟</h3><div class="bigchips">';
            foreach (['before' => 'قبل', 'at' => 'عند الأذان', 'after' => 'بعد'] as $m => $label) {
                $out .= $chip($label, ['p' => $prayer, 'm' => $m], $m === $moment);
            }
            $out .= '</div>';
        }
        $view = $this->book->preview($moment, $prayer, $turn);
        $short = $this->book->preview($moment, $prayer, $turn, null, true);
        $out .= '<div class="twopics"><div><h3>الإشعار على الهاتف</h3>' . $this->bothForms($this->notification($view, $where), $this->shortNotification($short, $where))
            . '<div class="actbar"><a class="btn ghost big" href="/admin/lines?' . self::h($where . '&n=' . ($turn + 1)) . '">مثال آخر</a></div>'
            . '<p class="hint">السطور تتبدّل كل يوم، ولا يرجع سطر قبل أن تنتهي مجموعته. اضغط «مثال آخر» لترى غيرها.</p></div>'
            . '<div><h3>بعد الضغط على «عرض المنشور»</h3>' . '<div data-formview="full">' . $this->window($view) . '</div><div data-formview="short" hidden>' . $this->window($short) . '</div></div></div>';
        $out .= $this->orderCard($moment, $prayer);
        $out .= '<div class="card"><h3>أكثر من ذلك</h3><div class="actbar"><a class="btn ghost big" href="/admin/lines/check">سطور تحتاج نظرك</a>'
            . '<a class="btn ghost big" href="/admin/lines/new?' . self::h($where) . '">اكتب سطرًا جديدًا</a></div></div>';
        return $this->page('سطور الإشعارات', $out);
    }

    /** Exactly the sections the phone shows. With [$where] each line is a link that opens it. */
    private function notification(array $view, ?string $where, bool $live = false): string
    {
        $o = '<div class="notif phone"' . ($live ? ' data-phone' : '') . '><div class="nhead"><span class="napp">وَذَكِّر</span><span>· الآن</span></div><b class="ntitle">' . self::h($view['title']) . '</b>';
        $hidden = [];
        foreach ($view['sections'] as $s) {
            $class = 'nsec' . ($s['edited'] ? ' edited' : '') . ($s['shown'] ? '' : ' off');
            $inner = '<b class="nlabel">' . self::h($s['label']) . '</b><span class="ntext"' . ($s['edited'] ? ' data-live' : '') . '>' . nl2br(self::h($s['text'])) . '</span>';
            $attrs = ' data-section="' . $s['section'] . '" data-optional="' . (in_array($s['section'], ['qawl', 'moment'], true) ? '1' : '') . '"';
            $o .= $where !== null && !$s['edited'] ? '<a class="' . $class . '" href="/admin/lines/' . $s['no'] . '?' . self::h($where) . '"' . $attrs . '>' . $inner . '</a>' : '<div class="' . $class . '"' . $attrs . '>' . $inner . '</div>';
            if (!$s['shown']) {
                $hidden[] = $s;
            }
        }
        $o .= '<div class="nact"><span>عرض المنشور</span></div></div><p class="hint roomnote"' . ($hidden ? '' : ' hidden') . '>لا يتسع الإشعار لكل الأقسام، فتظهر هذه في نافذة «عرض المنشور» فقط: <span data-hidden>'
            . self::h(implode('، ', array_column($hidden, 'label'))) . '</span>';
        if ($where !== null) {
            foreach ($hidden as $s) {
                $o .= ' <a href="/admin/lines/' . $s['no'] . '?' . self::h($where) . '">تعديل «' . self::h($s['label']) . '»</a>';
            }
        }
        return $o . '</p>';
    }

    /** The switch «مختصر» / «كامل» over the two pictures. */
    private function bothForms(string $full, string $short): string
    {
        return '<div class="bigchips formswitch" data-formswitch role="group" aria-label="شكل الإشعار"><button type="button" class="bigchip" data-form="short" aria-pressed="false">مختصر</button>'
            . '<button type="button" class="bigchip on" data-form="full" aria-pressed="true">كامل</button></div><div data-formview="full">' . $full . '</div><div data-formview="short" hidden>' . $short . '</div>';
    }

    /** The three rows of the form «مختصر». A line without a short text is said, not hidden. */
    private function shortNotification(array $view, ?string $where): string
    {
        $o = '<div class="notif phone"><div class="nhead"><span class="napp">وَذَكِّر</span><span>· الآن</span></div><b class="ntitle">' . self::h($view['title']) . '</b>';
        foreach ($view['short'] as $r) {
            $inner = '<b class="nlabel inline">' . self::h($r['label']) . ':</b> <span class="ntext"' . ($r['edited'] ? ' data-live-short' : '') . '>' . self::h($r['text'] !== '' ? $r['text'] : '…') . '</span>';
            $o .= $where !== null && !$r['edited'] ? '<a class="nrow" href="/admin/lines/' . $r['no'] . '?' . self::h($where) . '">' . $inner . '</a>' : '<div class="nrow' . ($r['edited'] ? ' edited' : '') . '">' . $inner . '</div>';
        }
        $o .= '<div class="nact"><span>عرض المنشور</span></div></div>';
        return $o . (count($view['short']) < 3 ? '<p class="hint">في هذا الإشعار سطر بلا نص مختصر، فيختار الهاتف السطر التالي الذي له نص مختصر.</p>' : '');
    }

    /** The reading window that a tap opens. */
    private function window(array $view): string
    {
        $o = '<div class="readwin"><b class="ntitle">' . self::h($view['title']) . '</b><span class="sub">٥:٠١ م</span>';
        foreach ($view['sections'] as $s) {
            $o .= '<div class="wsec' . ($s['edited'] ? ' edited' : '') . '"><b>' . self::h($s['label']) . '</b><span' . ($s['edited'] ? ' data-live' : '') . '>' . nl2br(self::h($s['text'])) . '</span><small>سطر ' . self::n($s['no']) . '</small></div>';
        }
        $o .= '<h4>المنشور كاملًا</h4>';
        $seen = [];
        foreach ($view['sections'] as $s) {
            if (isset($seen[$s['id']])) {
                continue;
            }
            $seen[$s['id']] = true;
            $o .= '<details><summary>' . self::h($s['post']['title']) . '</summary><div>' . nl2br(self::h($s['post']['fullPost'])) . '</div>';
            foreach ($s['post']['sources'] as $src) {
                $o .= '<small>المصدر: ' . self::h($src['citation'] . (isset($src['grade']) ? ' — ' . $src['grade'] : '')) . '</small>';
            }
            $o .= '</details>';
        }
        if ($view['related']) {
            $o .= '<h4>منشورات مرتبطة</h4>';
            foreach ($view['related'] as $r) {
                $o .= '<details><summary>' . self::h($r['title']) . '</summary><div>' . nl2br(self::h($r['text'])) . '</div></details>';
            }
        }
        return $o . '<div class="nact"><span>إغلاق</span><span>فتح التطبيق</span></div></div>';
    }

    private function orderCard(string $moment, string $prayer): string
    {
        if (!$this->auth->can('admin')) {
            return '';
        }
        $open = $this->book->order($moment, $prayer);
        $rows = '';
        foreach (array_merge($open, array_diff(array_keys(LineBook::SECTIONS), $open)) as $s) {
            $rows .= '<div class="orderrow" data-orderrow><input type="hidden" name="sections[]" value="' . $s . '"><label class="check"><input type="checkbox" name="open[]" value="' . $s . '"'
                . (in_array($s, $open, true) ? ' checked' : '') . '> ' . LineBook::SECTIONS[$s] . '</label><button type="button" class="secondary" data-up aria-label="ارفع ' . LineBook::SECTIONS[$s] . '">↑</button>'
                . '<button type="button" class="secondary" data-down aria-label="أنزل ' . LineBook::SECTIONS[$s] . '">↓</button></div>';
        }
        $scopes = ($prayer !== '' ? [$moment . ':' . $prayer => 'هذا الإشعار فقط (' . LineBook::title($moment, $prayer) . ')', $moment => LineBook::MOMENTS[$moment] . '، لكل الصلوات'] : [$moment => 'هذا الإشعار فقط'])
            + ['all' => 'كل إشعارات التطبيق'];
        $pick = '';
        foreach ($scopes as $k => $label) {
            $pick .= '<label class="check"><input type="radio" name="scope" value="' . $k . '"' . ($pick === '' ? ' checked' : '') . '> ' . self::h($label) . '</label>';
        }
        return '<details class="card"><summary>ترتيب الأقسام، أو إيقاف قسم</summary><form method="post" action="/admin/lines/order">' . ($this->csrf)()
            . '<input type="hidden" name="m" value="' . $moment . '"><input type="hidden" name="p" value="' . $prayer . '"><p class="hint">حرّك القسم بالسهمين. أزل العلامة لتوقف القسم.</p>' . $rows
            . '<fieldset class="choice"><legend>أين يُطبّق هذا؟</legend>' . $pick . '</fieldset><div class="actions"><button class="big">احفظ الترتيب</button>'
            . '<button class="secondary big" name="usual" value="1">ارجع إلى الترتيب المعتاد</button></div></form></details>';
    }

    private function saved(string $key): string
    {
        $messages = [
            'published' => 'نُشر السطر. يصل إلى الهواتف المتصلة بالإنترنت خلال ربع ساعة تقريبًا.', 'draft' => 'حُفظ السطر كمسودة. ما زال الناس يرون النص السابق.',
            'off' => 'أُوقف السطر. لن يظهر بعد أن يتصل الهاتف بالإنترنت، خلال ربع ساعة تقريبًا.', 'on' => 'عاد السطر إلى الظهور.',
            'order' => 'حُفظ ترتيب الأقسام.', 'back' => 'رجع النص السابق ونُشر.', 'back_draft' => 'رجع النص السابق كمسودة. لا يصل إلى الهواتف قبل المراجعة الشرعية.',
        ];
        return isset($messages[$key]) ? '<p class="ok">' . $messages[$key] . '</p>' : '';
    }

    // ---- lists ----------------------------------------------------------------------------------

    private function pill(array $l): string
    {
        $o = $l['on'] ? '<span class="pill published">ظاهر</span>' : '<span class="pill archived">' . ($l['live'] === null ? 'لم يُنشر' : 'موقوف') . '</span>';
        return $o . ($l['dirty'] && $l['live'] !== null ? ' <span class="pill draft">تعديل لم يُنشر</span>' : '');
    }

    private function row(array $l, string $note = ''): string
    {
        $line = $l['work']['extra']['line'];
        $post = $line['type'] === '';
        $name = $line['type'] === 'name';
        $text = $post ? $l['work']['title'] : ($name ? $l['work']['title'] : $line['text']);
        $sub = $post ? 'منشور كامل، لا يظهر سطرًا في الإشعار. يُفتح مع الاسم المرتبط به.' : ($name ? $line['name']['meaning'] : LineBook::TYPES[$line['type']] . ' · ' . LineBook::whenText($line));
        $href = $post ? '/admin/e/worship/' . $l['id'] : '/admin/lines/' . $l['no'];
        return '<li data-row><a href="' . self::h($href) . '"><div class="ptitle wrap">' . self::h($text) . '</div><div class="psnip wrap">' . self::h($sub) . '</div>'
            . ($note !== '' ? '<div class="why">' . self::h($note) . '</div>' : '') . '</a><div class="pmeta">' . ($post ? '' : $this->pill($l)) . '<span>سطر ' . self::n($l['no']) . '</span></div></li>';
    }

    private function listPage(bool $names): Response
    {
        $list = $names ? $this->book->names() : $this->book->intentions();
        $title = $names ? 'أسماء الله الحسنى' : 'النوايا';
        $out = '<div class="pagehead"><div><h2>' . $title . '</h2><p class="sub">' . self::n(count($list)) . ' ' . ($names ? 'اسمًا. اضغط على الاسم لترى معناه وآيته وسطوره.' : 'نية. اضغط على النية لتعدّلها أو توقفها.') . '</p></div>'
            . ($names ? '' : '<a class="btn big" href="/admin/lines/new?type=niyyah">اكتب نية جديدة</a>') . '</div>';
        $out .= '<div class="picker"><input type="search" data-filter placeholder="ابحث" aria-label="ابحث"><ul class="posts">';
        foreach ($list as $l) {
            $out .= $this->row($l, (string) ($l['on'] ? '' : ($l['work']['extra']['line']['why'] ?? '')));
        }
        return $this->page($title, $out . '</ul></div>');
    }

    private function searchPage(string $q): Response
    {
        $q = mb_substr(trim($q), 0, 200, 'UTF-8');
        $found = $q === '' ? [] : $this->book->search($q);
        $out = '<p class="crumbs"><a href="/admin/lines">سطور الإشعارات</a> ›</p>' . $this->searchBox($q);
        if (!$found) {
            $out .= '<div class="empty">' . ($q === '' ? 'اكتب كلمات من السطر.' : 'لم نجد سطرًا بهذه الكلمات. جرّب كلمتين فقط من النص.') . '</div>';
            return $this->page('البحث في السطور', $out);
        }
        $out .= '<ul class="posts">';
        foreach ($found as $l) {
            $out .= $this->row($l);
        }
        return $this->page('البحث في السطور', $out . '</ul>');
    }

    private function checkPage(): Response
    {
        $out = '<p class="crumbs"><a href="/admin/lines">سطور الإشعارات</a> ›</p><div class="pagehead"><div><h2>سطور تحتاج نظرك</h2><p class="sub">يبحث النظام عن هذه الأشياء وحده. اضغط على السطر لتصلحه أو توقفه.</p></div></div>';
        $any = false;
        foreach ($this->book->problems() as $group) {
            if (!$group['items']) {
                continue;
            }
            $any = true;
            $out .= '<h3>' . $group['title'] . ' (' . self::n(count($group['items'])) . ')</h3><ul class="posts">';
            foreach ($group['items'] as $i) {
                $out .= $i['line'] !== null ? $this->row($i['line'], $i['why']) : '<li><div class="ptitle wrap">' . self::h($i['why']) . '</div></li>';
            }
            $out .= '</ul>';
        }
        return $this->page('سطور تحتاج نظرك', $out . ($any ? '' : '<div class="empty">لا توجد سطور تحتاج نظرك الآن.</div>'));
    }

    // ---- one line -------------------------------------------------------------------------------

    /** @param array<string,mixed>|null $l */
    private function store(?array $l, Request $req, int $uid): Response
    {
        $publish = ($req->post['action'] ?? '') === 'publish';
        if ($publish && !$this->auth->can('admin')) {
            return $this->forbidden();
        }
        $id = $this->book->save($l['id'] ?? null, $req->post, $uid, (int) ($req->post['_version'] ?? 0));
        $no = $this->book->all()[$id]['no'];
        $to = '/admin/lines/' . $no . '?' . self::where($req->post) . '&saved=';
        if (!$publish) {
            return Response::redirect($to . 'draft');
        }
        try {
            $this->book->publish($id, $uid);
        } catch (ValidationError $e) {
            // The text is saved; the line's own page says what is still missing.
            return Response::redirect($to . 'draft&wait=1');
        }
        return Response::redirect($to . 'published');
    }

    /** @param array<string,mixed>|null $l */
    private function form(?array $l, Request $req): Response
    {
        $admin = $this->auth->can('admin');
        $isNew = $l === null;
        [$moment, $prayer] = self::place($req->query);
        if ($isNew) {
            $type = (string) ($req->query['type'] ?? '');
            $type = isset(LineBook::TYPES[$type]) && $type !== 'name' ? $type : 'niyyah';
            $blank = ['no' => 0, 'type' => $type, 'on' => true, 'moments' => isset($req->query['m']) ? [$moment] : [], 'prayers' => [], 'text' => '', 'label' => 'today'];
            $item = ['id' => '', 'category' => '', 'contentType' => $type === 'dhikr' ? 'hadith' : ($type === 'niyyah' ? 'suggested_intention' : 'practical_advice'), 'title' => '', 'notificationShort' => '', 'fullPost' => '',
                'practicalAction' => '', 'arabicText' => '', 'count' => 0, 'countNote' => '', 'relatedItems' => [], 'sources' => [], 'extra' => ['line' => $blank]];
        } else {
            $item = $l['work'];
        }
        $line = $item['extra']['line'];
        if ($line['type'] === '') {
            return $this->page($item['title'], '<p>هذا منشور كامل، وليس سطرًا في الإشعار.</p><p><a class="btn big" href="/admin/e/worship/' . self::h($item['id']) . '">فتح المنشور</a></p>');
        }
        // Show the line where it really appears, starting from where the visitor came.
        if (!LineBook::fits($line, $moment, $prayer) && $line['moments']) {
            $moment = $line['moments'][0];
            $prayer = in_array($moment, ['morning', 'evening'], true) ? '' : ($line['prayers'][0] ?? ($prayer !== '' ? $prayer : 'fajr'));
        }
        $where = http_build_query(array_filter(['m' => $moment, 'p' => $prayer], 'strlen'));
        $title = $isNew ? 'سطر جديد' : ($line['type'] === 'name' ? $item['title'] : 'سطر ' . self::n($l['no']));
        $out = '<p class="crumbs"><a href="/admin/lines?' . self::h($where) . '">سطور الإشعارات</a> ›</p>' . $this->saved((string) ($req->query['saved'] ?? ''));
        $out .= '<div class="pagehead"><div><h2>' . self::h($title) . '</h2><p class="sub">' . ($isNew ? 'اكتب السطر، وشاهد شكله في الإشعار وأنت تكتب.' : ($line['type'] === 'name' ? 'سطر ' . self::n($l['no']) . ' · ' : '') . self::h(LineBook::whenText($line)) . ' ' . $this->pill($l)) . '</p></div>';
        if (!$isNew && $admin && $l['live'] !== null) {
            $out .= '<form method="post" action="/admin/lines/' . $l['no'] . '/' . ($l['on'] ? 'off' : 'on') . '">' . ($this->csrf)() . '<input type="hidden" name="m" value="' . $moment . '"><input type="hidden" name="p" value="' . $prayer . '">'
                . ($l['on'] ? '<button class="danger big">أوقف هذا السطر الآن</button>' : '<button class="big">شغّل هذا السطر</button>') . '</form>';
        }
        $out .= '</div>';
        if (!$isNew) {
            $notes = [];
            if (!$l['on'] && ($line['why'] ?? '') !== '') {
                $notes[] = 'السطر موقوف: ' . $line['why'];
            }
            if ($l['dirty']) {
                $notes = array_merge($notes, LineBook::missing($item));
                if (!Editorial::isReviewed($this->ed->row($l['id'])['data'] ?? []) && !$this->book->ownerMayPublish($l)) {
                    $notes[] = 'تعديلك محفوظ ولم يصل إلى الهواتف. الآية والحديث وكلام العلماء لا تُنشر قبل مراجعة شرعية باسم المراجع.';
                } elseif ($l['live'] !== null) {
                    $notes[] = 'تعديلك محفوظ ولم يُنشر بعد. ما زال الناس يرون النص السابق.';
                }
            }
            if ($notes) {
                $out .= '<div class="note"><ul><li>' . implode('</li><li>', array_map([self::class, 'h'], $notes)) . '</li></ul></div>';
            }
        }
        $view = $this->book->preview($moment, $prayer, 0, $item);
        $full = $this->notification($view, null, true) . '<p class="err" data-toolong hidden></p>';
        $short = $line['type'] === 'qawl' ? '<p class="hint">كلام العلماء يظهر في الشكل «كامل» وفي نافذة «عرض المنشور» فقط، لأنه لا يُختصر.</p>'
            : $this->shortNotification($this->book->preview($moment, $prayer, 0, $item, true), null);
        $preview = '<div class="sticky"><h3>الإشعار على الهاتف</h3>' . $this->bothForms($full, $short)
            . '<details><summary>النافذة بعد الضغط على «عرض المنشور»</summary>' . $this->window($view) . '</details></div>';
        $row = $isNew ? null : $this->ed->row($l['id']);
        $data = $row['data'] ?? [];
        $form = '<form method="post" action="/admin/lines/' . ($isNew ? 'new' : $l['no']) . '" class="card lineform" data-lineform data-type="' . $line['type'] . '" data-letters="' . LineBook::LETTERS . '" data-room="' . LineBook::ROOM
            . '" data-heading="' . LineBook::HEADING . '" data-most="' . LineBook::mostRows($line['type']) . '" data-name="' . self::h($item['title']) . '">' . ($this->csrf)()
            . '<input type="hidden" name="_version" value="' . ($isNew ? 0 : $l['version']) . '"><input type="hidden" name="m" value="' . $moment . '"><input type="hidden" name="p" value="' . $prayer . '">';
        $form .= $line['type'] === 'name' ? $this->nameFields($item) : ($line['type'] === 'qawl' ? $this->quoteFields($item, $data, (string) ($req->query['for'] ?? '')) : $this->textFields($item));
        $form .= $this->whenFields($line);
        $form .= '<details class="rowcard"><summary>المنشور الكامل</summary><label>نص المنشور الذي يظهر في «عرض المنشور»<textarea name="full_post" rows="8" maxlength="20000">' . "\n" . self::h($item['fullPost']) . '</textarea></label></details>';
        $form .= $this->relatedFields($item);
        $needs = $line['type'] === 'name' || $line['type'] === 'qawl' || LineBook::origin($item) !== 'own';
        $form .= '<details class="rowcard" data-review' . ($needs ? '' : ' hidden') . '><summary>المراجعة الشرعية</summary><p class="hint">الآية والحديث وكلام العلماء لا تصل إلى الهواتف إلا بعد مراجعة عالم. اكتب اسم من راجع النص وتاريخ مراجعته، ولا تكتب اسمًا لم يراجع. إن غيّرت النص بعد المراجعة احتاج مراجعة جديدة.</p>'
            . '<label>اسم المراجع<input name="reviewer" maxlength="120" value="' . self::h($data['reviewer'] ?? '') . '"></label><label>تاريخ المراجعة<input type="date" name="reviewed_at" value="' . self::h($data['reviewed_at'] ?? '') . '"></label></details>';
        $form .= '<div class="actions">' . ($admin ? '<button class="big" name="action" value="publish">احفظ وانشر</button>' : '') . '<button class="secondary big" name="action" value="draft">احفظ كمسودة</button></div></form>';
        $out .= '<div class="lineeditor"><div>' . $form . ($isNew ? '' : $this->history($l, $moment, $prayer, $admin)) . '</div><aside>' . $preview . '</aside></div>';
        return $this->page($title, $out);
    }

    /** @param array<string,string> $options */
    private static function select(string $name, array $options, string $selected, string $attrs = ''): string
    {
        $o = '<select name="' . $name . '"' . $attrs . '>';
        foreach ($options as $k => $label) {
            $o .= '<option value="' . self::h($k) . '"' . ((string) $k === $selected ? ' selected' : '') . '>' . self::h($label) . '</option>';
        }
        return $o . '</select>';
    }

    /** @param array<string,string> $options @param array<int,string> $on */
    private static function checks(string $name, array $options, array $on): string
    {
        $o = '<div class="chips">';
        foreach ($options as $k => $label) {
            $o .= '<label class="check chip"><input type="checkbox" name="' . $name . '[]" value="' . self::h($k) . '"' . (in_array($k, $on, true) ? ' checked' : '') . '>' . self::h($label) . '</label>';
        }
        return $o . '</div>';
    }

    /** «النص المختصر» under a full text, with the letters that are left in the row. */
    private static function shortField(string $name, string $value, string $label, string $hint, bool $live): string
    {
        return '<label>النص المختصر (للشكل «مختصر»)<input name="' . $name . '" maxlength="120" value="' . self::h($value) . '" data-short="' . self::h($label) . '"' . ($live ? ' data-short-live' : '') . '>'
            . '<span class="hint" data-left></span><span class="hint">' . $hint . '</span></label>';
    }

    private function textFields(array $item): string
    {
        $line = $item['extra']['line'];
        $origin = LineBook::origin($item);
        $hadith = LineBook::hadithSource($item['sources']) ?? ['', ''];
        $grade = '';
        foreach ($item['sources'] as $s) {
            if (strpos($s['citation'], $hadith[0] . ' (') === 0) {
                $grade = (string) ($s['grade'] ?? '');
            }
        }
        $books = array_combine(LineBook::BOOKS, LineBook::BOOKS);
        if ($hadith[0] !== '' && !isset($books[$hadith[0]])) {
            $books[$hadith[0]] = $hadith[0];
        }
        $types = LineBook::TYPES;
        unset($types['name'], $types['qawl']);
        $o = '<label>النص<textarea name="text" rows="3" maxlength="200" required data-live-text class="linetext">' . "\n" . self::h($line['text']) . '</textarea><span class="hint" data-count></span></label>'
            . self::shortField('short', (string) ($line['short'] ?? ''), LineBook::rowLabel($line['type'], $line['moments'][0] ?? 'at'), 'سطر واحد كامل المعنى. لا تختصر آية ولا حديثًا ولا كلام عالم. إن تركته فارغًا ظهر السطر في الشكل «كامل» فقط.', true)
            . '<label>نوع السطر' . self::select('type', $types, $line['type'], ' data-linetype') . '</label>'
            . '<label data-only="moment"' . ($line['type'] === 'moment' ? '' : ' hidden') . '>العنوان فوق السطر' . self::select('label', LineBook::LABELS, (string) ($line['label'] ?? 'today'), ' data-label') . '</label>'
            . '<fieldset class="choice"><legend>المصدر</legend><label>من أين هذا الكلام؟' . self::select('origin', LineBook::ORIGINS, $origin, ' data-origin') . '</label>'
            . '<div data-from="hadith"' . ($origin === 'hadith' ? '' : ' hidden') . '><label>كتاب الحديث' . self::select('book', ['' => '— اختر —'] + $books, $hadith[0]) . '</label>'
            . '<label>رقم الحديث<input name="number" inputmode="numeric" maxlength="8" value="' . self::h($hadith[1]) . '"></label><label>درجته كما في المصدر (اختياري)<input name="grade" maxlength="200" value="' . self::h($grade) . '"></label></div>'
            . '<div data-from="quran"' . ($origin === 'quran' ? '' : ' hidden') . '>' . $this->ayahFields(0, '') . '<p class="hint">تُضاف الآية إلى المنشور الكامل من نص المصحف في التطبيق. لا تكتبها بيدك.</p></div>';
        if ($item['sources']) {
            $o .= '<p class="hint">المصادر الآن: ' . self::h(implode('، ', array_column($item['sources'], 'citation'))) . '</p>';
        }
        return $o . '</fieldset>';
    }

    private function ayahFields(int $surah, string $ayah, string $extra = ''): string
    {
        $options = ['0' => '— اختر السورة —'];
        foreach (QuranText::surahs() as $n => $name) {
            $options[(string) $n] = self::n($n) . '. ' . $name;
        }
        return '<div class="ayahpick" data-ayahpick><label>السورة' . self::select('surah', $options, (string) $surah) . '</label><label>رقم الآية<input name="ayah" inputmode="numeric" maxlength="3" value="' . self::h($ayah) . '"></label>'
            . '<div data-parts></div>' . $extra . '</div>';
    }

    private function nameFields(array $item): string
    {
        $line = $item['extra']['line'];
        $n = $line['name'];
        $at = QuranText::find((string) $n['ayah']);
        $o = '<label>معنى الاسم<textarea name="meaning" rows="2" maxlength="300" required data-live-text class="linetext">' . "\n" . self::h($n['meaning']) . '</textarea><span class="hint" data-count></span></label>'
            . self::shortField('short', (string) ($line['short'] ?? ''), LineBook::rowLabel('name'), 'الاسم ومعه أول معناه، مثل: الرزاق، كثير الرزق. الآية تبقى معه في نافذة «عرض المنشور».', true)
            . '<fieldset class="choice"><legend>آية الاسم</legend>' . $this->ayahFields($at[0] ?? 0, $at !== null ? self::n($at[1]) : '')
            . '<p class="ayahnow" data-ayah>' . self::h($n['ayah'] !== '' ? $n['ayah'] : 'لا توجد آية لهذا الاسم بعد.') . '</p></fieldset>';
        foreach ([['prayer', 'سطره في الصلاة', 'مثل: قل «سبحان ربي العظيم» ببطء، واستحضر عظمته.', $n['prayerMoments'] ?? ['at']], ['life', 'سطره في الحياة اليومية', 'مثل: ارحم اليوم من تقدر على رحمته.', $n['lifeMoments'] ?? ['after', 'morning']]] as [$key, $label, $hint, $moments]) {
            $o .= '<fieldset class="choice"><legend>' . $label . '</legend><label>النص (اتركه فارغًا إن لم يناسب هذا الاسم)<textarea name="' . $key . '" rows="2" maxlength="200" class="linetext">' . "\n" . self::h($n[$key] ?? '') . '</textarea><span class="hint">' . $hint . '</span></label>'
                . self::shortField($key . '_short', (string) ($n[$key . 'Short'] ?? ''), LineBook::rowLabel('moment'), 'اختياري.', false)
                . ($key === 'prayer' ? '<label>العنوان فوقه' . self::select('prayer_label', LineBook::LABELS, (string) ($n['prayerLabel'] ?? 'praying')) . '</label>' : '')
                . '<span class="flabel">متى يظهر؟</span>' . self::checks($key . '_moments', LineBook::MOMENTS, $moments) . '</fieldset>';
        }
        $quotes = '';
        foreach ($this->book->lines() as $q) {
            $w = $q['work']['extra']['line'];
            if ($w['type'] === 'qawl' && in_array($item['id'], (array) ($w['quote']['links'] ?? []), true)) {
                $quotes .= '<li><a href="/admin/lines/' . $q['no'] . '">' . self::h($w['text']) . '</a> [' . self::h($w['quote']['book'] . '، ' . $w['quote']['page']) . ']</li>';
            }
        }
        return $o . '<fieldset class="choice"><legend>كلام العلماء عنه</legend>' . ($quotes !== '' ? '<ul>' . $quotes . '</ul>' : '<p class="hint">لا يوجد قول مرتبط بهذا الاسم. لا نضيف قولًا إلا منقولًا من صفحة الكتاب نفسه.</p>')
            . '<a class="btn ghost" href="/admin/lines/new?type=qawl&amp;for=' . self::h($item['id']) . '">أضف قولًا من كتاب</a></fieldset>';
    }

    private function quoteFields(array $item, array $data, string $for): string
    {
        $q = $item['extra']['line']['quote'] ?? ['by' => '', 'book' => '', 'page' => '', 'about' => '', 'links' => []];
        $words = (string) ($data['extra']['quote'] ?? '');
        $links = $q['links'] ?: ($for !== '' ? [$for] : []);
        $rows = [['value' => 'dhikr', 'label' => 'الذكر (أي سطر من سطور الذكر)', 'on' => in_array('dhikr', $links, true)]];
        $rest = [];
        foreach (array_merge($this->book->names(), $this->book->intentions()) as $l) {
            $on = in_array($l['id'], $links, true);
            $r = ['value' => $l['id'], 'label' => ($l['work']['category'] === 'allah_names' ? 'اسم الله ' . $l['work']['title'] : 'نية: ' . $l['work']['title']), 'on' => $on];
            if ($on) {
                $rows[] = $r;
            } else {
                $rest[] = $r;
            }
        }
        foreach ($links as $id) {
            if (!in_array($id, array_column(array_merge($rows, $rest), 'value'), true) && isset($this->book->all()[$id])) {
                $rows[] = ['value' => $id, 'label' => $this->book->all()[$id]['work']['title'], 'on' => true];
            }
        }
        return '<input type="hidden" name="type" value="qawl"><label>القول كما هو في الكتاب<textarea name="quote" rows="3" maxlength="400" required data-live-text class="linetext">' . "\n" . self::h($words) . '</textarea><span class="hint" data-count></span></label>'
            . '<label>من قاله؟<input name="by" maxlength="120" value="' . self::h($q['by']) . '" data-live-text></label><label>عن ماذا؟<input name="about" maxlength="120" value="' . self::h($q['about']) . '" placeholder="الذكر" data-live-text></label>'
            . '<label>الكتاب<input name="book" maxlength="160" value="' . self::h($q['book']) . '"></label><label>الصفحة<input name="page" maxlength="20" value="' . self::h($q['page']) . '"></label>'
            . '<fieldset class="choice"><legend>بماذا يرتبط؟</legend><p class="hint">لا يظهر القول إلا في إشعار فيه ما اخترته هنا.</p>' . EditorialForms::checklist('links[]', array_merge($rows, $rest)) . '</fieldset>';
    }

    private function whenFields(array $line): string
    {
        return '<fieldset class="choice"><legend>متى يظهر؟</legend>' . self::checks('moments', LineBook::MOMENTS, (array) $line['moments']) . '</fieldset>'
            . '<fieldset class="choice"><legend>في أي صلاة؟</legend>' . self::checks('prayers', EditorialSchema::PRAYERS, (array) $line['prayers']) . '<span class="hint">إن لم تختر صلاة ناسب السطر الصلوات كلها.</span></fieldset>';
    }

    /** «المنشورات المرتبطة»: posts written in the dashboard, then the app's own posts; ticked ones first. */
    private function relatedFields(array $item): string
    {
        $o = '<details class="rowcard"><summary>المنشورات المرتبطة</summary><input type="hidden" name="_related" value="1"><p class="hint">تظهر في نافذة «عرض المنشور» مع هذا السطر. لا نعرض منشورًا لم تختره.</p>';
        $ticked = (array) ($item['extra']['line']['posts'] ?? []);
        $rows = [];
        foreach ($this->content->posts(null, 'PUBLISHED') as $p) {
            $rows[] = ['value' => (string) $p['post_id'], 'label' => (string) $p['title'], 'on' => in_array($p['post_id'], $ticked, true)];
        }
        if ($rows) {
            usort($rows, function ($a, $b) { return $b['on'] <=> $a['on']; });
            $o .= '<span class="flabel">منشورات كتبتها أنت</span>' . EditorialForms::checklist('posts[]', $rows);
        }
        $own = [];
        foreach ($this->book->all() as $id => $l) {
            if ($id !== $item['id'] && $l['live'] !== null) {
                $own[] = ['value' => (string) $id, 'label' => $l['work']['title'], 'on' => in_array($id, $item['relatedItems'], true)];
            }
        }
        usort($own, function ($a, $b) { return $b['on'] <=> $a['on']; });
        return $o . '<span class="flabel">منشورات التطبيق</span>' . EditorialForms::checklist('related[]', $own) . '</details>';
    }

    private function history(array $l, string $moment, string $prayer, bool $admin): string
    {
        $o = '<details class="card"><summary>التعديلات السابقة، والرجوع إلى نص سابق</summary><ul class="posts">';
        $rows = $this->ed->history($l['id']);
        $last = '';
        foreach ($rows as $v) {
            $item = LineBook::publicItem($l['id'], $v['data']);
            $text = LineBook::text($item['extra']['line']);
            $canGo = $admin && $item !== $l['work'] && $text !== $last && in_array($v['action'], ['save', 'create', 'import', 'rollback', 'publish'], true);
            $last = $canGo ? $text : $last;
            $o .= '<li><div><div class="ptitle wrap">' . self::h($text) . '</div><div class="psnip wrap">' . (self::ACTIONS[$v['action']] ?? 'تعديل') . ' · ' . self::h($v['editor'] ?? 'النظام') . ' · ' . self::h(CairoTime::show($v['created_at'])) . '</div></div>'
                . ($canGo ? '<form method="post" action="/admin/lines/' . $l['no'] . '/back">' . ($this->csrf)() . '<input type="hidden" name="m" value="' . $moment . '"><input type="hidden" name="p" value="' . $prayer . '"><input type="hidden" name="version_id" value="' . (int) $v['id'] . '"><button class="secondary">رجوع إلى هذا النص</button></form>' : '') . '</li>';
        }
        return $o . '</ul>' . ($rows ? '<p class="hint">لا يُحذف شيء من هنا أبدًا.</p>' : '<p class="hint">لم يتغيّر هذا السطر من قبل.</p>') . '</details>';
    }

    /** The parts of an ayah from the app's own text, for the page's script. */
    private function ayah(Request $req): Response
    {
        try {
            $surah = (int) ($req->query['surah'] ?? 0);
            $number = (int) strtr((string) ($req->query['ayah'] ?? ''), array_combine(['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'], range(0, 9)));
            $end = '﴾ [' . (QuranText::surahs()[$surah] ?? '') . ': ' . self::n($number) . ']';
            return Response::json(200, ['parts' => QuranText::parts($surah, $number), 'end' => $end]);
        } catch (ValidationError $e) {
            return Response::json(422, ['error' => $e->getMessage()]);
        }
    }
}
