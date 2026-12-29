<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * The simple dashboard: read, check, approve. For a person who knows the religion well and nothing about computers, so a page asks
 * one thing, uses his words, and always has a way back. It decides nothing: every right and every rule is checked again in
 * [Approvals], [TextEditor] and [Auth].
 */
final class ReaderDashboard
{
    /** Where a page of this dashboard begins. A reviewer who is not an editor may open these addresses and no others. */
    private const PATHS = ['start', 'find', 'read', 'source', 'wrong', 'change', 'older', 'add', 'phone', 'explain', 'practice', 'seen', 'quran-words', 'hadith-text', 'similar'];
    private const OWNER = ['mistakes', 'proposals', 'advanced', 'only-approved'];

    private const STATES = ['' => 'الكل', 'new' => 'لم أوافق بعد', 'approved' => 'وافقت عليه', 'mistake' => 'فيه خطأ'];
    private const SHOWN = ['' => 'الكل', 'yes' => 'يظهر', 'no' => 'لا يظهر'];
    private const WRONG = ['source' => 'المصدر غير صحيح', 'meaning' => 'المعنى غير صحيح', 'words' => 'خطأ في الكتابة', 'other' => 'شيء آخر'];
    private const PAGE = 40;

    private const ICONS = [
        'help' => 'M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.4-1 .9-1 1.7M12 16.5h.01', 'check' => 'M5 12.5l4.5 4.5L19 7.5',
        'search' => 'M11 4a7 7 0 1 0 0 14a7 7 0 0 0 0-14zM16.2 16.2L20.5 20.5', 'plus' => 'M12 5v14M5 12h14', 'phone' => 'M8 3h8a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zM11 18h2',
        'on' => 'M15 5l-7 7 7 7', 'back' => 'M9 5l7 7-7 7', 'edit' => 'M4 20h4L19 9l-4-4L4 16zM13 7l4 4', 'wrong' => 'M12 4l9 16H3zM12 10v4M12 17h.01', 'skip' => 'M13 6l-6 6 6 6',
        'eye' => 'M4 12c2-4 5-6 8-6s6 2 8 6c-2 4-5 6-8 6s-6-2-8-6zM12 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 0 0 0-5z', 'star' => 'M12 4l2.4 5 5.4.7-4 3.8 1 5.4-4.8-2.7-4.8 2.7 1-5.4-4-3.8 5.4-.7z',
        'text' => 'M5 18l5-12 5 12M7 14h6M16 18l2.5-6 2.5 6M17 16h3', 'mark' => 'M7 4h10v16l-5-4-5 4z', 'more' => 'M4 7h16M4 12h16M4 17h10',
    ];

    /** @var TextBook */
    private $book;
    /** @var Approvals */
    private $approvals;
    /** @var TextEditor */
    private $editor;
    /** @var LineBook */
    private $lines;
    /** @var Auth */
    private $auth;
    /** @var PDO */
    private $pdo;
    /** @var callable():string */
    private $csrf;
    /** @var callable():string the nonce of this answer */
    private $nonce;
    /** @var callable():array{0:string,1:string} the uploader of the old post form: its field and its script */
    private $uploader;

    public function __construct(TextBook $book, Approvals $approvals, TextEditor $editor, LineBook $lines, Auth $auth, PDO $pdo, callable $csrf, callable $nonce, callable $uploader)
    {
        $this->book = $book;
        $this->approvals = $approvals;
        $this->editor = $editor;
        $this->lines = $lines;
        $this->auth = $auth;
        $this->pdo = $pdo;
        $this->csrf = $csrf;
        $this->nonce = $nonce;
        $this->uploader = $uploader;
    }

    // ---- the ways in ------------------------------------------------------------------------------------------------

    /** Letters, colours and the film. They hold nothing private, and the page to sign in needs them. */
    public static function asset(Request $req, string $path): ?Response
    {
        $files = ['reader.css' => ['assets/reader.css', 'text/css; charset=utf-8'], 'film.mp4' => ['data/help/film.mp4', 'video/mp4']];
        foreach (['ibm_plex_sans_arabic_regular', 'ibm_plex_sans_arabic_medium', 'hafs_20', 'wazaker_naskh'] as $f) {
            $files[$f . '.ttf'] = ['assets/fonts/' . $f . '.ttf', 'font/ttf'];
        }
        $name = strpos($path, '/admin/assets/') === 0 ? substr($path, 14) : '';
        if (!isset($files[$name])) {
            return null;
        }
        $file = dirname(__DIR__) . '/' . $files[$name][0];
        if (!is_file($file)) {
            return new Response(404, ['Content-Type' => 'text/plain; charset=utf-8'], '');
        }
        $size = (int) filesize($file);
        $headers = ['Content-Type' => $files[$name][1], 'Cache-Control' => 'public, max-age=' . ($name === 'reader.css' ? '300' : '604800'), 'Accept-Ranges' => 'bytes'];
        // A phone's browser asks for a film piece by piece.
        if (preg_match('/^bytes=(\d+)-(\d*)$/', (string) $req->header('range'), $m) && (int) $m[1] < $size) {
            $end = $m[2] === '' ? $size - 1 : min($size - 1, (int) $m[2]);
            if ($end >= (int) $m[1]) {
                $headers['Content-Range'] = 'bytes ' . $m[1] . '-' . $end . '/' . $size;
                return new Response(206, $headers, (string) file_get_contents($file, false, null, (int) $m[1], $end - (int) $m[1] + 1));
            }
        }
        return new Response(200, $headers, (string) file_get_contents($file));
    }

    private static function first(string $path): string
    {
        return explode('/', strpos($path, '/admin/') === 0 ? substr($path, 7) : '')[0];
    }

    /** Whether [path] is a page of the reader, so that a reviewer may ask for it. */
    public static function owns(string $path): bool
    {
        return in_array(self::first($path), self::PATHS, true);
    }

    public function route(Request $req, string $path, int $uid): ?Response
    {
        try {
            return $this->answer($req, $path, $uid);
        } catch (ValidationError $e) {
            if ($req->method !== 'POST') {
                throw $e;
            }
            return $this->notSaved($e->getMessage(), $req, $path);
        }
    }

    /** What went wrong, in the same look, and the way back to the words: the page itself still has them. */
    private function notSaved(string $why, Request $req, string $path): Response
    {
        $a = self::asked($req->post);
        $keep = ['again' => '1'];
        foreach (['t', 'one', 'n', 'c'] as $k) {
            $keep[$k] = is_scalar($req->post[$k] ?? null) ? (string) $req->post[$k] : '';
        }
        $page = strpos($path, '/admin/') === 0 ? substr($path, 7) : 'start';
        $back = self::owns($path) ? self::to($page, $a, $keep) : $path;
        return $this->page('لم يُحفظ بعد', $this->say(self::h($why), '', 'no') . ($path === '/admin/read' ? '<div class="stack"><a class="btn" href="' . self::h(self::to('change', $a, $keep)) . '">' . self::icon('edit') . 'عدّل الكلام</a><a class="link" href="' . self::h($back) . '">ارجع إلى الكلام</a></div>'
            : '<div class="card"><p>ما كتبته باقٍ. ارجع إليه، وأصلح ما ذُكر في الأعلى، ثم احفظ مرة أخرى.</p></div><div class="stack"><a class="btn" href="' . self::h($back) . '">ارجع إلى ما كتبته</a></div>'), '', '/admin/start', 'البداية', 422);
    }

    private function answer(Request $req, string $path, int $uid): ?Response
    {
        $name = self::first($path);
        if (in_array($name, self::OWNER, true)) {
            if (!$this->auth->can('admin')) {
                return $this->refused();
            }
        } elseif (!in_array($name, self::PATHS, true)) {
            return null;
        } elseif (!$this->auth->can('review') && !$this->auth->can('editor')) {
            return $this->refused();
        }
        $post = $req->method === 'POST';
        switch ($path) {
            case '/admin/start': return $this->start($uid);
            case '/admin/find': return $this->find($req);
            case '/admin/read': return $post ? $this->decide($req, $uid) : $this->read($req, $uid);
            case '/admin/source': return $this->source($req);
            case '/admin/wrong': return $post ? $this->sendWrong($req, $uid) : $this->wrong($req);
            case '/admin/change': return $post ? $this->store($req, $uid) : $this->change($req);
            case '/admin/older': return $post ? $this->restore($req, $uid) : $this->older($req);
            case '/admin/add': return $this->addChoice();
            case '/admin/phone': return $this->phone($req);
            case '/admin/explain': return $this->explain();
            case '/admin/practice': return $this->practice();
            case '/admin/seen': return $post ? $this->seen($req, $uid) : null;
            case '/admin/quran-words': return $this->words($req);
            case '/admin/hadith-text': return $this->hadithText($req);
            case '/admin/similar': return $this->similar($req);
            case '/admin/mistakes': return $post ? $this->fixed($req, $uid) : $this->mistakes($req);
            case '/admin/proposals': return $this->proposals();
            case '/admin/advanced': return $this->advanced();
            case '/admin/only-approved': return $post ? $this->switchOnly($req, $uid) : $this->onlyApproved($req);
        }
        if (preg_match('#^/admin/add/(niyyah|benefit|post|hadith|scholar)$#', $path, $m)) {
            return $post ? $this->addNew($m[1], $req, $uid) : $this->addForm($m[1]);
        }
        return null;
    }

    private function refused(): Response
    {
        return $this->page('هذه الصفحة لصاحب التطبيق', '<div class="card"><p>حسابك لا يفتح هذه الصفحة. كل ما تحتاجه موجود في صفحة البداية.</p></div>', '', '/admin/start', 'البداية', 403);
    }

    // ---- small parts ------------------------------------------------------------------------------------------------

    private static function h($v): string
    {
        return htmlspecialchars((string) $v, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
    }

    /** Arabic digits everywhere, except inside a Latin word such as an address. */
    private static function d($v): string
    {
        return (string) preg_replace_callback('/(?<![A-Za-z0-9])[0-9]+(?![A-Za-z0-9])/', function ($m) { return strtr($m[0], ['0' => '٠', '1' => '١', '2' => '٢', '3' => '٣', '4' => '٤', '5' => '٥', '6' => '٦', '7' => '٧', '8' => '٨', '9' => '٩']); }, (string) $v);
    }

    private static function latin(string $v): string
    {
        return strtr(trim($v), ['٠' => '0', '١' => '1', '٢' => '2', '٣' => '3', '٤' => '4', '٥' => '5', '٦' => '6', '٧' => '7', '٨' => '8', '٩' => '9']);
    }

    private static function icon(string $name, int $size = 24, float $line = 1.5): string
    {
        return '<svg width="' . $size . '" height="' . $size . '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="' . $line . '" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="' . self::ICONS[$name] . '"/></svg>';
    }

    /** «نتيجة واحدة»، «نتيجتان»، «٥ نتائج»، «٥٨ نتيجة». */
    private static function results(int $n): string
    {
        return $n === 0 ? 'لا توجد نتائج' : ($n === 1 ? 'نتيجة واحدة' : ($n === 2 ? 'نتيجتان' : self::d($n) . ($n % 100 >= 3 && $n % 100 <= 10 ? ' نتائج' : ' نتيجة')));
    }

    private static function when(?string $utc): string
    {
        return $utc === null || $utc === '' ? '' : self::d(CairoTime::show($utc));
    }

    /** One page. [$part] is the title of its explanation in HELP_AR.md, '' for none. */
    private function page(string $title, string $body, string $part = '', string $back = '/admin/start', string $backLabel = 'البداية', int $status = 200, bool $wide = false): Response
    {
        $help = '';
        $dialog = '';
        if ($part !== '') {
            $help = '<a class="pillbtn no-print" href="/admin/explain" data-help>' . self::icon('help', 21) . 'اشرح لي</a>';
            $text = self::help()[$part] ?? '';
            $first = $this->firstTime($part);
            $dialog = '<dialog id="help" aria-label="شرح هذه الصفحة"' . ($first ? ' data-first="1"' : '') . '><div class="in help"><h2>' . self::h($part) . '</h2>' . self::markdown($text) . '</div>'
                . '<form class="foot" method="post" action="/admin/seen">' . ($this->csrf)() . '<input type="hidden" name="part" value="' . self::h($part) . '"><button class="btn" data-close>فهمت</button></form></dialog>';
        }
        $version = substr(md5((string) @filemtime(dirname(__DIR__) . '/assets/reader.css')), 0, 8);
        $html = '<!DOCTYPE html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex">'
            . '<title>' . self::h($title) . '</title><link rel="stylesheet" href="/admin/assets/reader.css?v=' . $version . '"></head><body><a class="skip" href="#main">إلى الصفحة</a><main id="main"' . ($wide ? ' class="wide"' : '') . '>'
            . ($back === '' ? '' : '<a class="back no-print" href="' . self::h($back) . '">' . self::icon('back', 20) . self::h($backLabel) . '</a>')
            . '<div class="top"><h1>' . self::h($title) . '</h1>' . $help . '</div>' . $body . '</main>' . $dialog
            . '<script nonce="' . ($this->nonce)() . '">' . file_get_contents(dirname(__DIR__) . '/assets/reader.js') . '</script></body></html>';
        return Response::html($status, $html);
    }

    private function say(string $text, string $extra = '', string $class = ''): string
    {
        return '<div class="say ' . $class . '" role="status"><span>' . $text . '</span>' . $extra . '</div>';
    }

    // ---- the explanation --------------------------------------------------------------------------------------------

    /** @return array<string,string> title => text, as HELP_AR.md has them */
    private static function help(): array
    {
        static $parts = null;
        if ($parts === null) {
            $parts = [];
            foreach (array_slice(preg_split('/^## /m', (string) file_get_contents(dirname(__DIR__) . '/data/help_ar.md')), 1) as $p) {
                [$title, $text] = explode("\n", $p, 2) + [1 => ''];
                $parts[trim($title)] = trim($text);
            }
        }
        return $parts;
    }

    /** The few signs that HELP_AR.md uses: paragraphs, two kinds of lists and strong words. */
    private static function markdown(string $text): string
    {
        $out = '';
        foreach (preg_split('/\n\s*\n/', $text) as $block) {
            $rows = array_map('trim', explode("\n", trim($block)));
            $strong = function (string $s): string { return (string) preg_replace('/\*\*(.+?)\*\*/u', '<b>$1</b>', self::h($s)); };
            if (preg_match('/^(-|\d+\.) /', $rows[0], $m)) {
                $tag = $m[1] === '-' ? 'ul' : 'ol';
                $out .= '<' . $tag . '><li>' . implode('</li><li>', array_map(function ($r) use ($strong) { return $strong((string) preg_replace('/^(-|\d+\.) /', '', $r)); }, $rows)) . '</li></' . $tag . '>';
            } else {
                $out .= '<p>' . implode('<br>', array_map($strong, $rows)) . '</p>';
            }
        }
        return $out;
    }

    /** Each explanation opens by itself once for an account, whether or not «فهمت» was pressed. */
    private function firstTime(string $part): bool
    {
        $e = $this->auth->editor();
        if ($e === null) {
            return false;
        }
        $state = new DashboardState($this->pdo);
        $name = 'seen:' . substr(md5($part), 0, 12);
        if ($state->get((int) $e['id'], $name) !== '') {
            return false;
        }
        $state->set((int) $e['id'], $name, '1');
        return true;
    }

    private function seen(Request $req, int $uid): Response
    {
        return Response::redirect('/admin/start');
    }

    private function explain(): Response
    {
        $film = is_file(dirname(__DIR__) . '/data/help/film.mp4')
            ? '<div class="card film no-print"><video controls preload="metadata" playsinline src="/admin/assets/film.mp4" aria-label="شاهد كيف تراجع وتوافق"></video><div><b>شاهد كيف تراجع وتوافق</b><br><span class="quiet">أقل من دقيقة ونصف، مع كلام مكتوب</span></div></div>' : '';
        $steps = '';
        foreach ([['اضغط «راجع ووافق»', 'يظهر لك كلام واحد فقط، بخط كبير.'], ['اقرأه، وافتح مصدره', 'اضغط «افتح المصدر» لترى الآية أو الحديث في كتابه.'],
            ['علّم على الثلاثة', 'قرأته، والمصدر صحيح، والصياغة سليمة. ثم اضغط «أوافق».'], ['وجدت خطأ؟', 'اضغط «عدّل» لتصلحه، أو «فيه خطأ» واكتب ما رأيت، ويصل إلى صاحب التطبيق.']] as $i => [$b, $t]) {
            $steps .= '<div class="card stepc"><span class="no">' . self::d($i + 1) . '</span><span><b>' . $b . '</b><span class="quiet">' . $t . '</span></span></div>';
        }
        $all = '';
        foreach (self::help() as $title => $text) {
            $all .= '<section class="card"><h2>' . self::h($title) . '</h2>' . self::markdown($text) . '</section>';
        }
        return $this->page('الشرح', $film . $steps . '<div class="stack no-print"><a class="btn" href="/admin/practice">' . self::icon('check') . 'جرّب الآن على مثال</a>'
            . '<button type="button" class="btn line" data-print>اطبع الشرح على ورق</button></div><div class="help">' . $all . '</div>');
    }

    /** The review page with a sentence made up for practice. It names no ayah and no hadith, and nothing is sent. */
    private function practice(): Response
    {
        $body = $this->say('مثال للتدريب. لا يُحفظ هنا شيء.', '', 'wait')
            . '<form data-practice><div class="card"><p class="place">في الإشعار</p><p class="read">ابدأ يومك بابتسامة لمن في بيتك.</p><p class="place cut">في المنشور</p><p class="read post">هذه جملة كتبناها للتدريب فقط، ولا يراها الناس. اقرأها، ثم علّم على المربعات الثلاثة.</p></div>'
            . $this->checks(false) . '</form><div class="card soft" data-practice-done tabindex="-1" hidden><p><b>أحسنت، هكذا توافق.</b></p><p>لو كانت هذه جملة حقيقية، لفُتح لك الكلام التالي الآن.</p><a class="btn" href="/admin/read?s=new">راجع ووافق</a></div>';
        return $this->page('مثال للتدريب', $body, '', '/admin/explain', 'الشرح');
    }

    // ---- the start --------------------------------------------------------------------------------------------------

    private function start(int $uid): Response
    {
        $c = $this->book->counts([]);
        $all = (int) $c['total'];
        $done = (int) $c['state']['approved']['count'];
        $left = max(0, $all - $done);
        $door = function (string $href, string $icon, string $title, string $text, bool $main = false): string {
            return '<a class="card door' . ($main ? ' main' : '') . '" href="' . $href . '"><span class="ico">' . self::icon($icon, 30) . '</span><span><b>' . $title . '</b><small>' . $text . '</small></span>' . self::icon('on', 22) . '</a>';
        };
        $o = '<p class="lead">ماذا تريد أن تفعل اليوم؟</p><div class="card"><div class="row"><span>وافقت على <b>' . self::d($done) . '</b> من ' . self::d($all) . '</span><span class="quiet">بقي ' . self::d($left) . '</span></div>'
            . '<div class="bar"><i style="width:' . ($all ? round($done * 100 / $all, 1) : 0) . '%"></i></div></div>'
            . $door('/admin/read?s=new', 'check', 'راجع ووافق', 'يعرض عليك الكلام واحدًا بعد واحد', true)
            . $door('/admin/find', 'search', 'ابحث وعدّل', 'تعرف ما تريد تغييره؟ ابحث عنه هنا') . $door('/admin/add', 'plus', 'أضف جديدًا', 'منشور، نية، فائدة، أو حديث')
            . $door('/admin/phone', 'phone', 'كما يظهر في الهاتف', 'شكل الإشعار والمنشور عند الناس');
        $o .= '<div class="card soft">لا تخف من الخطأ: كل تغيير يُحفظ قديمه، وترجع إليه بضغطة واحدة.</div>';
        if ($this->auth->can('admin')) {
            $wrong = count($this->approvals->mistakes());
            $o .= ($wrong ? $door('/admin/mistakes', 'wrong', 'أخطاء كتبها المراجع', $wrong === 1 ? 'خطأ واحد ينتظر الإصلاح' : self::d($wrong) . ' تنتظر الإصلاح') : '') . $door('/admin/advanced', 'more', 'صفحات متقدمة', 'المواضيع والمستخدمون وبقية الصفحات');
        }
        $o .= '<form method="post" action="/admin/logout" class="center stack">' . ($this->csrf)() . '<div><a class="link" href="/admin/explain">الشرح</a> · <button class="link">اخرج من اللوحة</button></div></form>';
        return $this->page('أهلًا بك', $o, 'البداية', '');
    }

    // ---- search and filters -----------------------------------------------------------------------------------------

    /** What the address says, and nothing else. @param array<string,mixed> $in @return array<string,string> */
    private static function asked(array $in): array
    {
        $allowed = ['g' => array_keys(self::groups()), 's' => ['new', 'approved', 'mistake'], 'v' => ['yes', 'no'], 'm' => array_keys(LineBook::MOMENTS), 'p' => array_keys(EditorialSchema::PRAYERS), 'k' => array_keys(TextBook::SOURCES)];
        $out = [];
        $q = is_string($in['q'] ?? null) ? mb_substr(trim($in['q']), 0, 200, 'UTF-8') : '';
        if ($q !== '') {
            $out['q'] = $q;
        }
        foreach ($allowed as $key => $values) {
            if (is_string($in[$key] ?? null) && in_array($in[$key], array_map('strval', $values), true)) {
                $out[$key] = $in[$key];
            }
        }
        return $out;
    }

    /** @param array<string,string> $a @return array<string,mixed> the filter of [TextBook] */
    private static function filter(array $a): array
    {
        $names = ['q' => 'q', 'g' => 'group', 's' => 'state', 'v' => 'shown', 'm' => 'moment', 'p' => 'prayer', 'k' => 'source'];
        $out = [];
        foreach ($names as $short => $long) {
            if (isset($a[$short])) {
                $out[$long] = $a[$short];
            }
        }
        return $out;
    }

    /** @return array<string,array{0:string,1:string}> */
    private static function groups(): array
    {
        return array_diff_key(TextBook::GROUPS, ['other' => 1]);
    }

    /** @param array<string,string> $a */
    private static function to(string $page, array $a, array $more = []): string
    {
        $q = http_build_query(array_filter(array_merge($a, $more), function ($v) { return $v !== '' && $v !== null; }));
        return '/admin/' . $page . ($q === '' ? '' : '?' . $q);
    }

    private static function key(array $t): string
    {
        return $t['type'] . ':' . $t['id'];
    }

    /** @return array<string,mixed>|null the text that «t» of the address names */
    private function text(array $in): ?array
    {
        $t = is_string($in['t'] ?? null) ? explode(':', $in['t'], 2) : [];
        return count($t) === 2 && $t[0] !== '' && $t[1] !== '' ? $this->book->get($t[0], $t[1]) : null;
    }

    private function find(Request $req): Response
    {
        $a = self::asked($req->query);
        $counts = $this->book->counts(self::filter($a));
        $list = $this->book->all(self::filter($a));
        $n = function (string $what, string $value) use ($counts): string {
            return self::d((int) ($counts[$what][$value]['count'] ?? 0));
        };
        $chips = function (string $key, string $what, array $values) use ($a, $n): string {
            $o = '<div class="chips">';
            foreach ($values as $v => $label) {
                $v = (string) $v;
                $on = ($a[$key] ?? '') === $v;
                $count = $v === '' || $n($what, $v) === '٠' ? '' : $n($what, $v);
                $o .= '<a class="chip' . ($on ? ' on' : '') . '"' . ($on ? ' aria-current="true"' : '') . ' href="' . self::h(self::to('find', $a, [$key => $v])) . '">' . $label . ($count === '' ? '' : ' <span>' . $count . '</span>') . '</a>';
            }
            return $o . '</div>';
        };
        $hidden = '';
        foreach (array_diff_key($a, ['q' => 1]) as $k => $v) {
            $hidden .= '<input type="hidden" name="' . $k . '" value="' . self::h($v) . '">';
        }
        $o = '<div class="two"><div data-questions><form method="get" action="/admin/find#results" role="search"><div class="find">' . self::icon('search', 23) . '<input type="search" name="q" value="' . self::h($a['q'] ?? '')
            . '" placeholder="اكتب أي كلمة تتذكرها" aria-label="اكتب أي كلمة تتذكرها"><button>ابحث</button></div>' . $hidden . '</form>';
        $o .= '<h2 class="q">ماذا تريد أن ترى؟</h2><div class="opts">';
        foreach (['' => ['كل شيء', 'الإشعارات والمنشورات']] + self::groups() as $g => [$label, $about]) {
            $on = ($a['g'] ?? '') === (string) $g;
            $count = $n('group', (string) $g);
            $o .= '<a class="opt' . ($on ? ' on' : '') . '"' . ($on ? ' aria-current="true"' : '') . ' href="' . self::h(self::to('find', $a, ['g' => (string) $g])) . '"><span><b>' . $label . '</b><small>' . $about . '</small></span><span>' . $count . '</span></a>';
        }
        $o .= '</div><h2 class="q">هل وافقت عليه؟</h2>' . $chips('s', 'state', self::STATES) . '<h2 class="q">هل يظهر للناس؟</h2>' . $chips('v', 'shown', self::SHOWN);
        $more = isset($a['m']) || isset($a['p']) || isset($a['k']);
        $o .= '<details' . ($more ? ' open' : '') . '><summary>' . self::icon('plus', 20) . 'اختيارات أكثر: الوقت، والصلاة، والمصدر</summary><h2 class="q">متى يظهر؟</h2>' . $chips('m', 'moment', ['' => 'الكل'] + LineBook::MOMENTS)
            . '<h2 class="q">أي صلاة؟</h2>' . $chips('p', 'prayer', ['' => 'الكل'] + EditorialSchema::PRAYERS) . '<h2 class="q">ما مصدره؟</h2>' . $chips('k', 'source', ['' => 'الكل'] + TextBook::SOURCES) . '</details></div><div>';
        $total = count($list);
        $o .= '<div class="row found" id="results" tabindex="-1"><span role="status">' . self::results($total) . '</span>' . ($a ? '<a class="link" href="/admin/find">امسح الاختيارات</a>' : '') . '</div>';
        if ($total === 0) {
            return $this->page('ابحث وعدّل', $o . '<div class="card"><p>لا يوجد كلام بهذه الاختيارات. جرّب كلمة واحدة فقط، أو امسح الاختيارات.</p><a class="btn" href="/admin/find">امسح الاختيارات</a></div></div></div>', 'ابحث وعدّل', '/admin/start', 'البداية', 200, true);
        }
        $o .= '<a class="btn" href="' . self::h(self::to('read', $a, ['n' => (string) $total, 'c' => '1'])) . '">' . self::icon('check') . 'راجعها واحدًا بعد واحد</a>';
        $show = max(self::PAGE, min(2000, (int) ($req->query['show'] ?? self::PAGE)));
        foreach (array_slice($list, 0, $show) as $t) {
            $o .= $this->card($t, self::to('read', $a, ['t' => self::key($t), 'one' => '1', 'show' => $show > self::PAGE ? (string) $show : '']));
        }
        if ($total > $show) {
            $o .= '<div class="stack"><a class="btn line" href="' . self::h(self::to('find', $a, ['show' => (string) ($show + self::PAGE)])) . '#c-' . $show . '">اعرض ' . self::d(min(self::PAGE, $total - $show)) . ' أخرى</a></div>';
        }
        return $this->page('ابحث وعدّل', $o . '</div></div>', 'ابحث وعدّل', '/admin/start', 'البداية', 200, true);
    }

    private static function anchor(array $t): string
    {
        return 'c-' . substr(md5(self::key($t)), 0, 10);
    }

    /** What a person knows the text by. */
    private static function face(array $t): string
    {
        foreach ((array) $t['parts'] as $p) {
            if ($p['place'] === 'notice' && trim((string) $p['text']) !== '') {
                return (string) $p['text'];
            }
        }
        foreach ((array) $t['parts'] as $p) {
            if ($p['kind'] === 'hadith' || $p['kind'] === 'quote') {
                return (string) $p['text'];
            }
        }
        return (string) $t['title'];
    }

    private static function state(array $t): string
    {
        $s = ['new' => 'لم توافق بعد', 'approved' => 'وافقت عليه', 'mistake' => 'فيه خطأ'][$t['state']] ?? 'لم توافق بعد';
        $s .= empty($t['waiting']) ? '' : '، تنتظر المراجع الشرعي';
        return '<span class="tag ' . self::h($t['state']) . '">' . $s . '</span><span class="tag shown">' . (!empty($t['shown']) ? 'يظهر للناس' : 'لا يظهر') . '</span>';
    }

    private function card(array $t, string $href): string
    {
        $src = (array) ($t['sources'][0] ?? []);
        $about = self::groups()[$t['group']][1] ?? '';
        return '<a class="card item" id="' . self::anchor($t) . '" href="' . self::h($href) . '"><span class="g"><span>' . self::h($t['groupLabel'] . ($about === '' ? '' : ' · ' . $about)) . '</span>' . self::icon('on', 19) . '</span><span class="t">' . self::h(self::d(self::face($t))) . '</span>'
            . (!empty($src['reference']) ? '<span class="quiet">' . self::h(self::d($src['reference'])) . '</span>' : '') . '<span class="tags">' . self::state($t) . '</span><span class="go">' . self::icon('check') . 'راجع</span>'
            . (!empty($t['changed']) ? '<span class="quiet">تغيّر الكلام بعد الموافقة</span>' : '') . (!empty($t['nextVersionOnly']) ? '<span class="quiet">يُصلَح في النسخة القادمة من التطبيق</span>' : '') . '</a>';
    }

    // ---- the words, as people read them ------------------------------------------------------------------------------

    /** @return array<string,array<int,string>> the text that belongs to the Hafs font */
    private static function hafs(): array
    {
        static $q = null;
        return $q ?? ($q = (array) json_decode((string) file_get_contents(dirname(__DIR__) . '/data/quran_hafs20.json'), true));
    }

    private static function bones(string $s): string
    {
        return (string) preg_replace('/[^\x{0628}\x{062A}-\x{063A}\x{0641}-\x{0647}]/u', '', str_replace('ة', 'ه', $s));
    }

    /** «سورة النساء، الآية ١٠٣», «النساء: ١٠٣», «البقرة، الآيات ٢٨٥-٢٨٦». @return array{0:int,1:int,2:int}|null surah, first and last ayah */
    private static function place(string $reference): ?array
    {
        if (!preg_match('/^\s*[\[(]?\s*(?:سورة\s+)?([^\[\]():،0-9]+?)\s*[:،]\s*(?:الآي(?:ة|ات|تان)|آية)?\s*([0-9]+)(?:\s*[-–]\s*([0-9]+))?/u', self::latin($reference), $m)) {
            return null;
        }
        $plain = function (string $s): string { return trim(strtr($s, ['أ' => 'ا', 'إ' => 'ا', 'آ' => 'ا', 'ٱ' => 'ا'])); };
        foreach (QuranText::surahs() as $no => $name) {
            if ($plain($name) === $plain($m[1])) {
                $last = (int) ($m[3] ?? $m[2]);
                return (int) $m[2] >= 1 && $last >= (int) $m[2] && $last <= count(self::hafs()[(string) $no] ?? []) ? [(int) $no, (int) $m[2], $last] : null;
            }
        }
        return null;
    }

    /** The digits stand in the ring that the font itself draws; the two signs keep their order. */
    private static function ring(int $n): string
    {
        return '<span class="ring">&nbsp;&#x202E;' . self::d($n) . '&#x202C;</span>';
    }

    /**
     * The words of an ayah in the Hafs font, taken from its own text by the place that the reference names. An ayah that is not found
     * there keeps the letters it is stored with, in the text font: never another ayah in its place.
     */
    private static function ayah(string $stored, string $reference): string
    {
        $words = trim((string) preg_replace('/﴿[0-9٠-٩]+﴾|[﴿﴾]/u', ' ', $stored));
        $at = self::place($reference);
        if ($at !== null) {
            $all = [];
            for ($a = $at[1]; $a <= $at[2]; $a++) {
                foreach (explode(' ', self::hafs()[(string) $at[0]][$a - 1]) as $w) {
                    $all[] = [$w, $a, false];
                }
                $all[count($all) - 1][2] = true;
            }
            $want = self::bones($words);
            for ($i = 0, $n = count($all); $i < $n && $want !== ''; $i++) {
                $got = '';
                for ($j = $i; $j < $n && strlen($got) < strlen($want); $j++) {
                    $got .= self::bones($all[$j][0]);
                }
                if ($got === $want && self::bones($all[$i][0]) !== '') {
                    $o = '';
                    for ($k = $i; $k < $j; $k++) {
                        $o .= ($k > $i ? ' ' : '') . self::h($all[$k][0]) . ($all[$k][2] ? self::ring($all[$k][1]) : '');
                    }
                    return '<p class="w" lang="ar">' . $o . '</p>';
                }
            }
        }
        return '<p class="w old" lang="ar">' . self::h($words) . '</p>';
    }

    /** «افتح المصدر», or what is known of the place when there is no address that was checked. */
    private static function open(string $kind, string $reference, ?string $link, string $back): string
    {
        $at = $kind === 'ayah' ? self::place($reference) : null;
        if ($at !== null) {
            return '<a class="link" href="' . self::h('/admin/source?' . http_build_query(['s' => $at[0], 'a' => $at[1], 'back' => $back])) . '">افتح المصدر</a>';
        }
        if ($link !== null && trim($link) !== '') {
            $link = preg_match('#^https?://#i', $link) ? $link : 'https://' . $link;
            if (preg_match('#^https?://[^\s"<>]+$#i', $link)) {
                return '<a class="link" href="' . self::h($link) . '" target="_blank" rel="noopener noreferrer">افتح المصدر<span class="quiet"> (صفحة أخرى)</span></a>';
            }
        }
        return '';
    }

    /** A long text, with every quoted ayah on its own beside a line. */
    private static function prose(string $text, string $back): string
    {
        $o = '';
        $from = 0;
        preg_match_all('/﴿((?:[^﴾﴿]|﴿[0-9٠-٩]+﴾)*)﴾\s*(?:\[([^\]]+)\])?/u', $text, $all, PREG_SET_ORDER | PREG_OFFSET_CAPTURE);
        $p = function (string $s): string {
            $s = trim($s, " \n\t.");
            return $s === '' ? '' : self::paragraphs($s);
        };
        foreach ($all as $m) {
            if (!preg_match('/\pL/u', $m[1][0])) {
                continue;
            }
            $o .= $p(substr($text, $from, $m[0][1] - $from));
            $ref = $m[2][0] ?? '';
            $o .= '<div class="ayah">' . self::ayah($m[1][0], $ref) . ($ref === '' ? '' : '<div class="src"><span>' . self::h(self::d($ref)) . '</span>' . self::open('ayah', $ref, null, $back) . '</div>') . '</div>';
            $from = $m[0][1] + strlen($m[0][0]);
        }
        $rest = trim(substr($text, $from));
        return $o . ($rest === '' || $rest === '.' ? '' : self::paragraphs($rest));
    }

    private static function paragraphs(string $s): string
    {
        return '<p class="read post">' . implode('</p><p class="read post">', array_map(function ($p) { return self::h(self::d(trim($p))); }, preg_split('/\n\s*\n/', $s))) . '</p>';
    }

    /** Everything people read of a text, nothing cut and nothing hidden. */
    private function whole(array $t, string $back): string
    {
        $o = '';
        $places = ['name' => 'الاسم', 'notice' => 'في الإشعار', 'post' => 'في المنشور', 'evidence' => 'المصادر'];
        $now = '';
        $read = []; // the ayat that already stand on the page, as «surah:ayah»
        $note = function (string $ref) use (&$read): void {
            $at = self::place($ref);
            for ($a = $at[1] ?? 1; $a <= ($at[2] ?? 0); $a++) {
                $read[$at[0] . ':' . $a] = true;
            }
        };
        foreach ((array) $t['parts'] as $part) {
            $text = trim((string) $part['text']);
            $ref = trim((string) ($part['reference'] ?? ''));
            $link = (string) ($part['link'] ?? '');
            $label = trim((string) ($part['label'] ?? ''));
            $evidence = $part['place'] === 'evidence';
            $src = function (string $say, string $of) use ($part, $link, $back): string {
                return $say === '' && $link === '' ? '' : '<div class="src"><span>' . self::h(self::d($say)) . '</span>' . self::open($part['kind'], $of, $link, $back) . '</div>';
            };
            if ($part['kind'] === 'ayah') {
                // A source may hold only the name of its place: «سورة النساء، الآية 103».
                $only = $evidence && strpos($text, '﴿') === false && self::place($text) !== null ? self::place($text) : null;
                $name = $only !== null ? $text : (preg_match('/﴾\s*\[([^\]]+)\]/u', $text, $m) ? $m[1] : $ref);
                $words = $only !== null ? '' : trim((string) preg_replace('/\[[^\]]+\]\s*$/u', '', $text));
                $grade = $only !== null ? $ref : '';
                $at = self::place($name);
                $there = $at !== null && isset($read[$at[0] . ':' . $at[1]]);
                if ($only !== null && !$there) {
                    for ($a = $only[1]; $a <= $only[2]; $a++) {
                        $words .= ($words === '' ? '' : ' ') . self::hafs()[(string) $only[0]][$a - 1];
                    }
                }
                $inside = $evidence && $there ? $src(trim($name . ($grade === '' ? '' : ' · ' . $grade)), $name)
                    : '<div class="ayah">' . self::ayah($words, $name) . $src(trim($name . ($grade === '' ? '' : ' · ' . $grade)), $name) . '</div>';
                $note($name);
            } elseif ($part['kind'] === 'hadith' && !($evidence && $ref === '')) {
                $inside = '<p class="hadith">' . self::h($text) . '</p>' . $src($ref, $ref);
            } elseif ($evidence && ($ref === '' || mb_strlen($text, 'UTF-8') < 140 && mb_strpos($ref, $text) !== false)) {
                $inside = $src($text, $text); // the name of a book, and no words from it
            } elseif ($part['kind'] === 'post' || strpos($text, '﴿') !== false) {
                $inside = self::prose($text, $back) . $src($ref, $ref);
                preg_match_all('/﴾\s*\[([^\]]+)\]/u', $text, $all);
                array_map($note, $all[1]);
            } else {
                $inside = '<p class="read' . ($part['place'] === 'notice' || $part['place'] === 'name' ? '' : ' post') . '">' . self::h(self::d($text)) . '</p>' . $src($ref, $ref);
            }
            if ($inside === '') {
                continue;
            }
            $new = $part['place'] !== $now;
            $o .= $new ? '<h2 class="place' . ($o === '' ? '' : ' cut') . '">' . $places[$part['place']] . '</h2>' : '';
            $many = count(array_filter((array) $t['parts'], function ($p) use ($part) { return $p['place'] === $part['place']; })) > 1;
            $o .= ($many && !$evidence && $label !== '' && $label !== 'المنشور كاملًا' ? '<p class="quiet sub">' . self::h($label) . '</p>' : '') . $inside;
            $now = $part['place'];
        }
        return '<article class="card">' . $o . '</article>';
    }

    /** The pictures and the video of a post are part of what people see. */
    private function pictures(array $t): string
    {
        $st = $this->pdo->prepare('SELECT a.media_id, m.kind FROM post_attachments a JOIN media_assets m ON m.media_id = a.media_id WHERE a.post_id = ? ORDER BY a.sort_order, a.media_id');
        $st->execute([$t['id']]);
        $all = $st->fetchAll();
        if (!empty($t['video'])) {
            $all[] = ['media_id' => $t['video'], 'kind' => 'video'];
        }
        $o = '';
        foreach ($all as $m) {
            $src = self::h('/api/v1/media/' . $m['media_id']);
            $kind = strtolower((string) $m['kind']);
            $o .= $kind === 'image' ? '<img src="' . $src . '" alt="صورة المنشور">' : ($kind === 'video' ? '<video controls preload="metadata" playsinline src="' . $src . '"></video>' : '<audio controls preload="none" src="' . $src . '"></audio>');
        }
        return $o === '' ? '' : '<div class="card media"><p class="place">مع المنشور</p>' . $o . '</div>';
    }

    private static function noticeName(array $t): string
    {
        return 'notice:' . substr(md5(self::key($t)), 0, 16);
    }

    /** What the last save left for a person to look at. It stays above the text, for whoever opens it, until «فهمت». */
    private function notice(array $t, array $a, Request $req): string
    {
        $text = (new DashboardState($this->pdo))->get(0, self::noticeName($t));
        if ($text === '') {
            return '';
        }
        $keep = ['t' => self::key($t)];
        foreach (['one', 'n', 'c', 'show'] as $k) {
            $keep[$k] = is_scalar($req->query[$k] ?? null) ? (string) $req->query[$k] : '';
        }
        return '<div class="say wait"><span>' . self::h($text) . '</span><form method="post" action="/admin/read">' . ($this->csrf)() . self::keep($a, $keep) . '<button class="link" name="do" value="understood">فهمت</button></form></div>';
    }

    private function source(Request $req): Response
    {
        $s = (int) ($req->query['s'] ?? 0);
        $a = (int) ($req->query['a'] ?? 0);
        $all = self::hafs()[(string) $s] ?? [];
        $back = (string) ($req->query['back'] ?? '');
        $back = preg_match('#^/admin/(read|phone|change)\?[^\s"<>\\\\]*$#', $back) ? $back : '/admin/start';
        if (!isset($all[$a - 1])) {
            return $this->page('المصحف', '<div class="card"><p>لا توجد آية بهذا الرقم.</p></div>', '', $back, 'ارجع', 404);
        }
        $o = '';
        for ($i = max(1, $a - 1); $i <= min(count($all), $a + 1); $i++) {
            $o .= '<div class="card' . ($i === $a ? ' mint' : '') . '"><p class="place">' . ($i === $a ? 'الآية المطلوبة' : ($i < $a ? 'الآية التي قبلها' : 'الآية التي بعدها')) . '</p><div class="ayah"><p class="w">' . self::h($all[$i - 1]) . self::ring($i) . '</p></div></div>';
        }
        return $this->page('سورة ' . QuranText::surahs()[$s] . '، الآية ' . self::d($a), $o . '<p class="quiet">من نص المصحف الذي في التطبيق، برواية حفص.</p><a class="btn" href="' . self::h($back) . '">ارجع إلى الكلام</a>', '', $back, 'ارجع');
    }

    // ---- review -----------------------------------------------------------------------------------------------------

    /** The three checks and the button. They start empty for every text and are never remembered. */
    private function checks(bool $noSource): string
    {
        $o = '<div class="card checks" data-checks>';
        foreach ([['read', 'قرأته كاملًا', 'قرأت الكلام من أوله إلى آخره'],
            ['source', $noSource ? Approvals::NO_SOURCE_CHECK : 'المصدر صحيح', $noSource ? 'هذا كلام بلا مصدر مكتوب' : 'فتحت المصدر، والآية أو الحديث كما هو'],
            ['wording', 'الصياغة سليمة', 'المعنى صحيح، والكلام واضح للناس']] as [$k, $b, $small]) {
            $o .= '<label class="checkline"><input type="checkbox" name="checks[' . $k . ']" value="1" autocomplete="off"><span><b>' . $b . '</b><small>' . $small . '</small></span></label>';
        }
        return $o . '</div><p class="quiet center" data-why>علّم على الثلاثة ليعمل زر «أوافق»</p><button class="btn" name="do" value="approve" data-approve>' . self::icon('check') . 'أوافق</button>';
    }

    /** @param array<string,string> $a hidden fields that keep the list */
    private static function keep(array $a, array $more): string
    {
        $o = '';
        foreach (array_merge($a, $more) as $k => $v) {
            $o .= $v === '' ? '' : '<input type="hidden" name="' . $k . '" value="' . self::h($v) . '">';
        }
        return $o;
    }

    private function backToList(array $a, Request $req, ?array $t): array
    {
        if ($a === ['s' => 'new'] && empty($req->query['one'])) {
            return ['/admin/start', 'البداية'];
        }
        $show = (string) (int) ($req->query['show'] ?? 0);
        return [self::to('find', $a, ['show' => $show === '0' ? '' : $show]) . ($t === null ? '' : '#' . self::anchor($t)), 'ارجع إلى القائمة'];
    }

    private function read(Request $req, int $uid): Response
    {
        $a = self::asked($req->query);
        $t = $this->text($req->query);
        $one = !empty($req->query['one']);
        $list = $one && $t !== null ? [] : $this->book->all(self::filter($a));
        if ($t === null && !empty($req->query['t'])) {
            return $this->page('راجع ووافق', '<div class="card"><p>لم نجد هذا الكلام. ربما تغيّرت القائمة.</p><a class="btn" href="/admin/find">ابحث وعدّل</a></div>', 'راجع ووافق', '/admin/start', 'البداية', 404);
        }
        $note = $this->after($req, $a);
        $t = $t ?? ($list[0] ?? null);
        $total = max((int) ($req->query['n'] ?? 0), count($list));
        $at = max(1, (int) ($req->query['c'] ?? 1));
        if ($t === null || !empty($req->query['end'])) {
            return $this->finished($a, $note, $uid, $req);
        }
        [$back, $backLabel] = $this->backToList($a, $req, $one ? $t : null);
        $here = self::to('read', $a, ['t' => self::key($t), 'one' => $one ? '1' : '', 'n' => $one ? '' : (string) $total, 'c' => $one ? '' : (string) $at]);
        $o = $note . '<div class="row quiet"><span>' . self::h($t['groupLabel'] . (empty($t['whenLabel']) ? '' : ' · ' . $t['whenLabel'])) . '</span>' . ($one ? '' : '<span>' . self::d(min($at, $total)) . ' من ' . self::d($total) . '</span>') . '</div>';
        if (!empty($req->query['changed'])) {
            $o .= $this->say('غيّر أحد هذا الكلام وأنت تقرؤه. هذا هو الكلام الجديد، فاقرأه مرة أخرى.', '', 'wait');
        }
        $o .= '<div class="tags">' . self::state($t) . '</div>';
        if ($t['state'] === 'approved') {
            $o .= '<p class="quiet">وافق عليه ' . self::h($t['by']) . '، ' . self::h(self::when($t['at'])) . '</p>';
        } elseif (!empty($t['waiting']) && ($req->query['what'] ?? '') !== 'scholar') {
            $o .= $this->say(self::h(Approvals::NEEDS_SCHOLAR), '', 'wait');
        } elseif (!empty($t['changed'])) {
            $o .= '<p class="quiet">تغيّر الكلام بعد الموافقة</p>';
        }
        if (!empty($t['nextVersionOnly'])) {
            $o .= '<p class="quiet">هذا الكلام داخل التطبيق نفسه. يُصلَح في النسخة القادمة من التطبيق.</p>';
        }
        $o .= $this->notice($t, $a, $req) . $this->whole($t, $here) . ($t['type'] === 'post' ? $this->pictures($t) : '');
        $keep = self::keep($a, ['t' => self::key($t), 'n' => $one ? '' : (string) $total, 'c' => $one ? '' : (string) $at, 'one' => $one ? '1' : '', 'show' => (string) ($req->query['show'] ?? '')]);
        $change = '<a class="btn line" href="' . self::h(self::to('change', $a, ['t' => self::key($t), 'one' => $one ? '1' : '', 'n' => $one ? '' : (string) $total, 'c' => $one ? '' : (string) $at])) . '">' . self::icon('edit') . 'عدّل</a>';
        $o .= '<form method="post" action="/admin/read">' . ($this->csrf)() . $keep . '<input type="hidden" name="fingerprint" value="' . self::h($t['fingerprint']) . '">';
        if ($t['state'] === 'approved') {
            return $this->page('راجع ووافق', $o . '<div class="btns">' . $change . ($this->auth->can('approve') ? '<button class="btn grey" name="do" value="undo">ألغِ الموافقة</button>' : '') . '</div>' . $this->nextOnly($one, $a, $list, $t, $total, $at) . '</form>', 'راجع ووافق', $back, $backLabel);
        }
        $o .= $this->auth->can('approve') ? $this->checks(empty($t['sources'])) : '<p class="quiet">اقرأه، وأصلح ما تراه. الموافقة لصاحب التطبيق والمراجع الشرعي.</p>';
        $wrong = '<a class="btn bad" href="' . self::h(self::to('wrong', $a, ['t' => self::key($t), 'one' => $one ? '1' : '', 'n' => $one ? '' : (string) $total, 'c' => $one ? '' : (string) $at])) . '">' . self::icon('wrong') . 'فيه خطأ</a>';
        $skip = $one ? '' : '<a class="btn grey" href="' . self::h($this->nextUrl($a, $list, $t, $total, $at)) . '">' . self::icon('skip') . 'تخطَّ</a>';
        return $this->page('راجع ووافق', $o . '<div class="btns">' . $change . $wrong . $skip . '</div></form>', 'راجع ووافق', $back, $backLabel);
    }

    private function nextOnly(bool $one, array $a, array $list, array $t, int $total, int $at): string
    {
        return $one ? '' : '<div class="stack"><a class="btn" href="' . self::h($this->nextUrl($a, $list, $t, $total, $at)) . '">الكلام التالي</a></div>';
    }

    /** The one after [$t] in the same list; the end of the list when there is none. */
    private function nextUrl(array $a, array $list, array $t, int $total, int $at, array $more = []): string
    {
        foreach ($list as $i => $x) {
            if ($x['type'] === $t['type'] && (string) $x['id'] === (string) $t['id']) {
                $next = $list[$i + 1] ?? null;
                return self::to('read', $a, ($next === null ? ['end' => '1'] : ['t' => self::key($next)]) + ['n' => (string) $total, 'c' => (string) ($at + 1)] + $more);
            }
        }
        return self::to('read', $a, ['n' => (string) $total, 'c' => (string) $at] + $more);
    }

    /** The green line above the next text: what happened, and «تراجع». */
    private function after(Request $req, array $a): string
    {
        $done = is_string($req->query['done'] ?? null) ? $req->query['done'] : '';
        $what = (string) ($req->query['what'] ?? '');
        $lines = ['approved' => 'وافقت عليه', 'scholar' => 'حُفظت موافقتك. ولأن فيه آية أو حديثًا، يظهر التعديل للناس بعد موافقة المراجع الشرعي', 'mistake' => 'وصل الخطأ إلى صاحب التطبيق', 'undone' => 'رجع الكلام إلى «لم توافق بعد»',
            'checks' => 'لم تُحفظ الموافقة: علّم على المربعات الثلاثة أولًا', 'saved' => 'حُفظ تعديلك. يراه الناس بعد الموافقة عليه', 'proposed' => 'حُفظ تصحيحك، ويصل إلى الناس مع النسخة القادمة من التطبيق', 'added' => 'حُفظ الكلام الجديد. يراه الناس بعد الموافقة عليه', 'restored' => 'رجع الكلام القديم. يراه الناس بعد الموافقة عليه',
            'shown' => 'يظهر هذا الكلام للناس الآن', 'hidden' => 'لا يظهر هذا الكلام للناس الآن', 'same' => 'لم يتغيّر شيء'];
        if (!isset($lines[$what])) {
            return '';
        }
        $undo = '';
        if ($done !== '' && in_array($what, ['approved', 'scholar', 'mistake'], true)) {
            $undo = '<form method="post" action="/admin/read">' . ($this->csrf)() . self::keep($a, ['t' => $done] + (empty($req->query['one']) && !empty($req->query['n']) ? ['n' => (string) (int) $req->query['n'], 'c' => (string) max(1, (int) ($req->query['c'] ?? 2) - 1)] : ['one' => '1'])) . '<button class="link" name="do" value="undo">تراجع</button></form>';
        }
        $t = $this->text($req->query);
        if ($t !== null && $t['state'] === 'approved' && $what === 'restored') {
            $lines[$what] = 'رجع الكلام القديم، وقد وافقت عليه من قبل';
        } elseif (in_array($what, ['saved', 'added', 'restored'], true) && $this->auth->can('approve')) {
            $lines[$what] = ['saved' => 'حُفظ تعديلك', 'added' => 'حُفظ الكلام الجديد', 'restored' => 'رجع الكلام القديم'][$what] . '. اقرأه الآن ووافق عليه، ليراه الناس';
        }
        if ($t !== null && in_array($what, ['saved', 'proposed', 'restored'], true)) {
            $before = $this->editor->versions($t['type'], (string) $t['id'])[1] ?? null;
            $undo = $before === null ? '' : '<form method="post" action="/admin/older">' . ($this->csrf)() . self::keep($a, ['t' => self::key($t), 'one' => '1', 'version' => (string) $before['version']]) . '<button class="link">تراجع</button></form>';
        } elseif ($t !== null && in_array($what, ['shown', 'hidden'], true)) {
            $undo = '<form method="post" action="/admin/change">' . ($this->csrf)() . self::keep($a, ['t' => self::key($t), 'one' => '1', 'shown' => $what === 'shown' ? '0' : '1']) . '<button class="link">تراجع</button></form>';
        }
        return $this->say($lines[$what], $undo, $what === 'checks' ? 'no' : '') . (in_array($what, ['saved', 'proposed', 'added', 'restored', 'shown', 'hidden', 'same'], true) ? '<span data-saved="' . self::h((string) ($req->query['form'] ?? $done)) . '"></span>' : '');
    }

    private function decide(Request $req, int $uid): Response
    {
        $a = self::asked($req->post);
        $t = $this->text($req->post);
        if ($t === null) {
            throw new ValidationError('لم نجد هذا الكلام. ارجع إلى القائمة واختره مرة أخرى.');
        }
        if (($req->post['do'] ?? '') === 'understood') {
            (new DashboardState($this->pdo))->set(0, self::noticeName($t), '');
            return Response::redirect(self::to('read', $a, ['t' => self::key($t)] + array_map('strval', array_intersect_key(array_filter($req->post, 'is_scalar'), ['one' => 1, 'n' => 1, 'c' => 1, 'show' => 1]))));
        }
        if (!$this->auth->can('approve')) {
            return $this->refused();
        }
        $one = !empty($req->post['one']);
        $total = (int) ($req->post['n'] ?? 0);
        $at = max(1, (int) ($req->post['c'] ?? 1));
        $key = self::key($t);
        $here = ['t' => $key, 'one' => $one ? '1' : '', 'n' => $one ? '' : (string) $total, 'c' => $one ? '' : (string) $at, 'show' => (string) ($req->post['show'] ?? '')];
        if (($req->post['do'] ?? '') === 'undo') {
            $this->approvals->undo($t['type'], (string) $t['id'], $uid);
            return Response::redirect(self::to('read', $a, ['what' => 'undone'] + $here));
        }
        $checks = array_values(array_filter(array_keys(Approvals::CHECKS), function ($k) use ($req) { return !empty($req->post['checks'][$k]); }));
        if (count($checks) < count(Approvals::CHECKS)) {
            return Response::redirect(self::to('read', $a, $here + ['what' => 'checks']));
        }
        // The list as it is before the approval: afterwards this text may no longer belong to it.
        $list = $one ? [] : $this->book->all(self::filter($a));
        $r = $this->approvals->approve($t['type'], (string) $t['id'], (string) ($req->post['fingerprint'] ?? ''), $checks, $uid);
        $result = (string) ($r['result'] ?? '');
        if ($result === 'changed') {
            return Response::redirect(self::to('read', $a, $here + ['changed' => '1']));
        }
        $what = $result === 'needs_scholar' ? 'scholar' : 'approved';
        return Response::redirect($one ? self::to('read', $a, $here + ['what' => $what, 'done' => $key]) : $this->nextUrl($a, $list, $t, $total, $at, ['what' => $what, 'done' => $key]));
    }

    private function finished(array $a, string $note, int $uid, Request $req): Response
    {
        $today = (int) $this->approvals->today($uid);
        [$back, $label] = $this->backToList($a, $req, null);
        return $this->page('راجع ووافق', $note . '<div class="card"><p class="read">انتهيت من هذه القائمة</p><p class="quiet">وافقت اليوم على ' . self::d($today) . '.</p></div><div class="stack"><a class="btn" href="/admin/start">ارجع إلى البداية</a>'
            . ($back === '/admin/start' ? '' : '<a class="btn line" href="' . self::h($back) . '">' . $label . '</a>') . '</div>', 'راجع ووافق');
    }

    // ---- «فيه خطأ» --------------------------------------------------------------------------------------------------

    private function wrong(Request $req): Response
    {
        $a = self::asked($req->query);
        $t = $this->text($req->query);
        if ($t === null) {
            return Response::redirect('/admin/find');
        }
        $keepUrl = ['t' => self::key($t), 'one' => (string) ($req->query['one'] ?? ''), 'n' => (string) ($req->query['n'] ?? ''), 'c' => (string) ($req->query['c'] ?? '')];
        $back = self::to('read', $a, $keepUrl);
        $o = '<div class="card"><p class="read post">' . self::h(self::d(self::face($t))) . '</p></div><form method="post" action="/admin/wrong" data-keep="wrong-' . self::h(self::key($t)) . '">' . ($this->csrf)() . self::keep($a, $keepUrl) . $this->kept()
            . '<h2 class="f">ما الخطأ؟</h2><div class="card checks radios" role="radiogroup" aria-label="ما الخطأ؟">';
        $i = 0;
        foreach (self::WRONG as $k => $label) {
            $o .= '<label class="checkline"><input type="radio" name="wrong" value="' . $k . '"' . ($i++ === 0 ? ' checked' : '') . '><span>' . $label . '</span></label>';
        }
        $o .= '</div><label class="f" for="note">اكتب ما رأيت (إن أردت)</label><textarea id="note" name="note" maxlength="2000" placeholder="مثال: الآية من سورة أخرى"></textarea>';
        if (!empty($t['shown']) && Approvals::canHide($t) && $this->auth->can('approve')) {
            $o .= '<label class="card switch"><span><b>أوقف ظهوره الآن</b><small>لا يراه الناس حتى يُصلَح</small></span><input type="checkbox" name="hide" value="1" autocomplete="off"></label>';
        }
        $o .= '<div class="stack"><button class="btn">' . self::icon('check') . 'أرسل إلى صاحب التطبيق</button><a class="link" href="' . self::h($back) . '">ارجع من غير إرسال</a></div></form>';
        return $this->page('فيه خطأ', $o, 'فيه خطأ', $back, 'ارجع');
    }

    private function sendWrong(Request $req, int $uid): Response
    {
        $a = self::asked($req->post);
        $t = $this->text($req->post);
        $wrong = (string) ($req->post['wrong'] ?? '');
        if ($t === null || !isset(self::WRONG[$wrong])) {
            throw new ValidationError('اختر نوع الخطأ أولًا.');
        }
        $list = !empty($req->post['one']) ? [] : $this->book->all(self::filter($a));
        $this->approvals->mistake($t['type'], (string) $t['id'], $wrong, mb_substr(trim((string) ($req->post['note'] ?? '')), 0, 2000, 'UTF-8'), !empty($req->post['hide']), $uid);
        $more = ['what' => 'mistake', 'done' => self::key($t)];
        return Response::redirect(!empty($req->post['one']) ? self::to('read', $a, ['t' => self::key($t), 'one' => '1'] + $more) : $this->nextUrl($a, $list, $t, (int) ($req->post['n'] ?? 0), max(1, (int) ($req->post['c'] ?? 1)), $more));
    }

    private function mistakes(Request $req): Response
    {
        $o = !empty($req->query['fixed']) ? $this->say('كُتب أنه أُصلح.') : '';
        $list = $this->approvals->mistakes();
        foreach ($list as $m) {
            $t = $m['text'];
            $open = self::to('read', [], ['t' => self::key($t), 'one' => '1']);
            $o .= '<div class="card"><p class="place">' . self::h($t['groupLabel']) . '</p><p class="read post">' . self::h(self::d(self::face($t))) . '</p><p><b>' . self::h(self::WRONG[$m['wrong']] ?? $m['wrongLabel']) . '</b>' . (trim((string) $m['note']) === '' ? '' : ': ' . self::h($m['note'])) . '</p>'
                . '<p class="quiet">كتبه ' . self::h($m['by']) . '، ' . self::h(self::when($m['at'])) . (empty($m['hidden']) ? '' : '. أُوقف ظهوره') . (empty($m['corrected']) ? '' : '. تغيّر الكلام بعدها') . '</p><form method="post" action="/admin/mistakes" class="btns">' . ($this->csrf)() . '<input type="hidden" name="t" value="' . self::h(self::key($t)) . '">'
                . '<a class="btn line" href="' . self::h($open) . '">افتح الكلام</a><button class="btn line">' . self::icon('check') . 'تم إصلاحه</button></form></div>';
        }
        return $this->page('أخطاء كتبها المراجع', $o . ($list ? '' : '<div class="card"><p>لا توجد أخطاء تنتظر الإصلاح.</p></div>'));
    }

    private function fixed(Request $req, int $uid): Response
    {
        $t = $this->text($req->post);
        if ($t !== null) {
            $this->approvals->fixed($t['type'], (string) $t['id'], $uid);
        }
        return Response::redirect('/admin/mistakes?fixed=1');
    }

    private function proposals(): Response
    {
        $o = '<p class="lead">تصحيحات لكلام داخل التطبيق نفسه. تصل إلى الناس مع النسخة القادمة.</p>';
        $list = $this->editor->proposals();
        foreach ($list as $p) {
            $o .= '<div class="card"><p class="place">' . self::h($p['text']['groupLabel'] . ' · ' . $p['text']['title']) . '</p>';
            foreach ($p['changes'] as $c) {
                $o .= '<p class="quiet sub">' . self::h($c['label']) . '، الكلام القديم</p>' . self::prose((string) $c['was'], '/admin/proposals') . '<p class="quiet sub">الكلام الجديد</p>' . self::prose((string) $c['text'], '/admin/proposals');
            }
            $o .= '<p class="quiet">كتبه ' . self::h($p['by']) . '، ' . self::h(self::when($p['at'])) . '</p></div>';
        }
        return $this->page('تصحيحات للنسخة القادمة', $o . ($list ? '' : '<div class="card"><p>لا توجد تصحيحات بعد.</p></div>'));
    }

    // ---- editing ----------------------------------------------------------------------------------------------------

    private function kept(): string
    {
        return '<div class="say wait" data-kept hidden><span>عندك كلام كتبته هنا ولم تحفظه.</span><span><button type="button" class="link" data-bring>أرجعه</button> <button type="button" class="link" data-drop>اتركه</button></span></div>';
    }

    /** Our names for what people read, where the editor's own are for the owner. */
    private const LABELS = ['text' => 'الكلام الذي يقرؤه الناس', 'short' => 'الكلام نفسه مختصرًا'];

    /** How many letters a phone shows of a field; 0 when it shows everything. */
    private static function most(string $name, array $values): int
    {
        $row = function (string $type): int { return LineBook::LETTERS - LineBook::letters(LineBook::rowLabel($type) . ':') - 1; };
        switch ($name) {
            case 'text':
                return LineBook::mostRows((string) ($values['type'] ?? 'niyyah')) * LineBook::LETTERS;
            case 'short':
                return $row((string) ($values['type'] ?? 'niyyah'));
            case 'prayer_short':
            case 'life_short':
                return $row('moment');
        }
        return 0;
    }

    /** One field that is written by hand. */
    private function field(array $f, array $values): string
    {
        $name = $f['name'];
        $id = 'f-' . $name;
        $value = (string) ($values[$name] ?? '');
        $label = isset($values['type']) ? (self::LABELS[$name] ?? $f['label']) : $f['label'];
        $label = $name === 'short' && ($values['type'] ?? '') === 'name' ? 'الاسم ومعناه، مختصرًا' : $label;
        $o = '<label class="f" for="' . $id . '">' . self::h($label) . '</label>';
        if ($f['type'] === 'choice') {
            $o .= '<select id="' . $id . '" name="' . $name . '">';
            foreach ($f['options'] as $k => $v) {
                $o .= '<option value="' . self::h($k) . '"' . ((string) $k === $value ? ' selected' : '') . '>' . self::h($v) . '</option>';
            }
            return $o . '</select>';
        }
        $most = self::most($name, $values);
        $long = in_array($name, ['full_post', 'body', 'explanation'], true);
        if ($f['type'] === 'text' && !$most) {
            return $o . '<input class="box" id="' . $id . '" name="' . $name . '" maxlength="300" value="' . self::h($value) . '">' . (empty($f['hint']) ? '' : '<p class="quiet">' . self::h($f['hint']) . '</p>');
        }
        return $o . '<textarea id="' . $id . '" name="' . $name . '"' . ($long ? ' class="long"' : ' rows="2"') . ($most ? ' data-most="' . $most . '" data-livekey="' . $name . '" aria-describedby="l-' . $id . '"' : '') . ($name === 'text' ? ' data-inpost' : '') . ' maxlength="20000">' . self::h($value) . '</textarea>'
            . ($most ? '<p class="len" id="l-' . $id . '" role="status"></p>' : '');
    }

    /** An ayah is chosen. [$now] is the one that stands there: it stays as it is until «اختر آية أخرى». */
    private function ayahField(string $now, string $reference, bool $part): string
    {
        $o = '<div class="card" data-ayahpick' . ($part ? ' data-part' : '') . '>';
        if ($now !== '') {
            $o .= '<div class="row"><span><b>الآية</b><br><span class="quiet">' . self::h(self::d($reference)) . '</span></span><button type="button" class="btn line small" data-open="pick">اختر آية أخرى</button></div>';
        } else {
            $o .= '<b>الآية</b>';
        }
        $o .= '<fieldset id="pick" class="plain"' . ($now !== '' ? ' hidden disabled' : '') . '><label class="f" for="surah">السورة</label><select id="surah" name="surah"><option value="">اختر السورة</option>';
        foreach (QuranText::surahs() as $n => $name) {
            $o .= '<option value="' . $n . '">' . self::d($n) . ' · ' . self::h($name) . '</option>';
        }
        $o .= '</select><label class="f" for="ayahno">رقم الآية</label><input class="box" id="ayahno" name="ayah" inputmode="numeric" autocomplete="off"><fieldset class="plain" data-range hidden disabled><label class="f" for="from">من أين تبدأ؟</label><select id="from" name="from"></select>'
            . '<label class="f" for="to">وأين تنتهي؟</label><select id="to" name="to"></select></fieldset></fieldset><div class="ayah" data-ayahbox' . ($now === '' ? ' hidden' : '') . '><div data-ayahshow>' . ($now === '' ? '' : self::ayah($now, $reference)) . '</div></div><p class="len over" data-ayaherr role="status"></p>';
        return $o . '<p class="quiet">الآية تُختار من المصحف، ولا تُكتب باليد، حتى لا يقع فيها خطأ.</p></div>';
    }

    private function hadithField(string $text, string $reference): string
    {
        $has = $reference !== '';
        $now = $has ? '<div class="row"><span><b>الحديث</b><br><span class="quiet">' . self::h(self::d($reference)) . '</span></span><button type="button" class="btn line small" data-open="hpick">اختر حديثًا آخر</button></div>' . ($text === '' ? '' : '<p class="hadith">' . self::h($text) . '</p>') : '<b>الحديث</b>';
        $o = '<div class="card" data-hadithpick>' . $now . '<fieldset id="hpick" class="plain"' . ($has ? ' hidden disabled' : '') . '><p class="f">من أي كتاب؟</p><div class="chips">';
        foreach (TextEditor::HADITH_BOOKS as $book) {
            $o .= '<label class="chip"><input type="radio" name="h_book" value="' . $book . '">' . $book . '</label>';
        }
        return $o . '</div><label class="f" for="hno">رقم الحديث</label><input class="box" id="hno" name="h_number" inputmode="numeric" autocomplete="off"><div class="stack"><button type="button" class="btn line" data-hadithfind>' . self::icon('search') . 'اعرض الحديث</button></div><p class="len over" data-haditherr role="status"></p>'
            . '<div data-hadithgot hidden><p class="hadith" data-ht></p><p class="quiet" data-hn></p><button type="button" class="btn line" data-hadithyes>نعم، هذا هو</button></div><input type="hidden" name="h_ok" value=""></fieldset><p class="quiet">نص الحديث يأتي من موقعه كما هو، ولا يُكتب باليد.</p></div>';
    }

    private function citeField(): string
    {
        $o = '';
        foreach (['by' => 'من قاله؟', 'book' => 'في أي كتاب؟', 'page' => 'رقم الصفحة'] as $k => $label) {
            $o .= '<label class="f" for="cite' . $k . '">' . $label . '</label><input class="box" id="cite' . $k . '" name="' . $k . '" maxlength="200"' . ($k === 'page' ? ' inputmode="numeric"' : '') . ' data-need="اكتب من قاله، واسم الكتاب، ورقم الصفحة.">';
        }
        return $o;
    }

    /** The moments at which a text of this type can come at all: a benefit before the prayer, a dhikr after it. @return array<string,string> */
    private static function moments(string $type, array $now): array
    {
        $can = ['faidah' => ['before', 'at'], 'dhikr' => ['after', 'morning', 'evening']][$type] ?? array_keys(LineBook::MOMENTS);
        return array_filter(LineBook::MOMENTS, function ($k) use ($can, $now) { return in_array($k, $can, true) || in_array($k, $now, true); }, ARRAY_FILTER_USE_KEY);
    }

    private function whenField(array $options, array $moments, array $prayers, bool $apart = false): string
    {
        $o = '<input type="hidden" name="asked" value="1"><fieldset class="plain"><legend class="f">متى يظهر؟</legend><div class="chips"' . ($apart ? ' data-apart' : '') . '>';
        foreach ($options as $k => $label) {
            $o .= '<label class="chip"><input type="checkbox" name="moments[]" value="' . $k . '"' . (in_array($k, $moments, true) ? ' checked' : '') . '>' . $label . '</label>';
        }
        $o .= '</div></fieldset>' . ($apart ? '<p class="quiet">الفائدة تظهر قبل الصلاة أو عند الأذان. والذكر يظهر بعد الصلاة، أو صباحًا، أو مساءً.</p>' : '');
        $say = $prayers ? implode('، ', array_intersect_key(EditorialSchema::PRAYERS, array_flip($prayers))) : 'كل الصلوات';
        $o .= '<details><summary>' . self::icon('plus', 20) . '<span>مع أي صلاة؟ ' . $say . '</span></summary><div class="chips">';
        foreach (EditorialSchema::PRAYERS as $k => $label) {
            $o .= '<label class="chip"><input type="checkbox" name="prayers[]" value="' . $k . '"' . (in_array($k, $prayers, true) ? ' checked' : '') . '>' . $label . '</label>';
        }
        return $o . '</div><p class="quiet">إن لم تختر صلاة، ظهر مع كل الصلوات.</p></details>';
    }

    private function live(string $title, string $key, string $text): string
    {
        return '<p class="q">هكذا يظهر في الهاتف الآن</p><div class="phone flat"><div class="n"><p class="app">وَذَكِّر · الآن</p><h2>' . self::h($title) . '</h2><p class="livetext" data-live="' . $key . '">' . self::h($text) . '</p></div></div>';
    }

    private function change(Request $req): Response
    {
        $a = self::asked($req->query);
        $t = $this->text($req->query);
        if ($t === null) {
            return Response::redirect('/admin/find');
        }
        $keepUrl = ['t' => self::key($t), 'one' => (string) ($req->query['one'] ?? ''), 'n' => (string) ($req->query['n'] ?? ''), 'c' => (string) ($req->query['c'] ?? '')];
        $back = self::to('read', $a, $keepUrl);
        $f = $this->editor->fields($t['type'], (string) $t['id']);
        if (!$f['fields'] || (empty($t['editable']) && empty($t['nextVersionOnly']))) {
            return $this->page('عدّل الكلام', '<div class="card"><p>هذا الكلام لا يتغيّر من هنا. إن وجدت فيه خطأ، فاكتبه لصاحب التطبيق.</p><a class="btn" href="' . self::h(self::to('wrong', $a, $keepUrl)) . '">فيه خطأ</a></div>', 'عدّل الكلام', $back, 'ارجع');
        }
        $v = $f['values'];
        $line = $t['type'] === 'line' && ($v['type'] ?? '') !== '';
        $owner = $this->auth->can('admin');
        $main = '';
        $post = '';
        $more = '';
        foreach ($f['fields'] as $x) {
            $name = $x['name'];
            if ($x['type'] === 'ayah') {
                [$now, $ref] = self::ayahNow($t);
                $main .= $this->ayahField($now, $ref, ($v['type'] ?? '') === 'name');
            } elseif ($x['type'] === 'hadith') {
                [$now, $ref] = self::hadithNow($t);
                $main .= $this->hadithField($now, $ref);
            } elseif ($name === 'moments') {
                $main .= $this->whenField(self::moments((string) $v['type'], (array) $v['moments']), (array) $v['moments'], (array) $v['prayers']);
            } elseif ($name === 'prayers') {
                continue; // stands with the moments
            } elseif (in_array($name, $f['owner'], true) || (in_array($name, ['short', 'prayer_short', 'life_short'], true) && $line && trim((string) $v[$name]) === '')) {
                $more .= $owner ? $this->field($x, $v) : '';
            } elseif ($name === 'full_post' && $line) {
                $post = '<details class="card" data-post><summary>' . self::icon('edit', 21) . 'عدّل المنشور أيضًا</summary>' . $this->field($x, $v) . '<p class="quiet" data-inpostsaid hidden>هذا الكلام مكتوب في المنشور أيضًا، فتغيّر هناك معه.</p></details>';
            } else {
                $main .= $this->field($x, $v);
            }
        }
        $o = '<form method="post" action="/admin/change" data-keep="' . self::h(self::key($t)) . '">' . ($this->csrf)() . self::keep($a, $keepUrl) . '<input type="hidden" name="_version" value="' . (int) $f['version'] . '">' . $this->kept() . $main . $post;
        if ($f['canHide'] && empty($t['isNew']) && $this->auth->can('approve')) {
            $o .= '<label class="card switch"><b>يظهر للناس</b><input type="hidden" name="shown" value="0"><input type="checkbox" name="shown" value="1" autocomplete="off"' . (!empty($f['shown']) ? ' checked' : '') . '></label>';
        }
        if ($line && isset($v['text']) && $v['type'] !== 'name') {
            $moment = (string) (((array) $v['moments'])[0] ?? 'at');
            $o .= $this->live($moment === 'after' ? 'تقبّل الله صلاتك' : self::d(LineBook::title($moment, in_array($moment, ['morning', 'evening'], true) ? '' : (string) (((array) $v['prayers'])[0] ?? 'fajr'))), 'text', (string) $v['text']);
        }
        if ($more !== '') {
            $o .= '<details><summary>' . self::icon('plus', 20) . 'خيارات أخرى</summary>' . $more . '</details>';
        }
        $o .= '<p class="quiet">' . (!empty($t['nextVersionOnly']) ? 'نحفظ تصحيحك، ويصل إلى الناس مع النسخة القادمة من التطبيق.' : 'لا يتغيّر الكلام عند الناس حتى توافق على الجديد.') . '</p><div class="stack"><button class="btn">' . self::icon('check') . 'احفظ</button>'
            . '<a class="link" href="' . self::h(self::to('older', $a, $keepUrl)) . '">ارجع إلى الكلام القديم</a></div></form>';
        return $this->page('عدّل الكلام', $o, 'عدّل الكلام', $back, 'ارجع');
    }

    /** @return array{0:string,1:string} the words and the place of the ayah that a text has now */
    private static function ayahNow(array $t): array
    {
        foreach ((array) $t['parts'] as $p) {
            if ($p['kind'] === 'ayah') {
                $ref = preg_match('/﴾\s*\[([^\]]+)\]/u', (string) $p['text'], $m) ? $m[1] : (string) $p['reference'];
                return [trim((string) preg_replace('/\[[^\]]+\]\s*$/u', '', (string) $p['text'])), $ref !== '' ? $ref : (string) $p['text']];
            }
        }
        return ['', ''];
    }

    /** @return array{0:string,1:string} */
    private static function hadithNow(array $t): array
    {
        foreach ((array) $t['sources'] as $s) {
            if ($s['kind'] === 'hadith') {
                return [(string) $s['text'], (string) $s['reference']];
            }
        }
        return ['', ''];
    }

    /** @param array<string,mixed> $post @return array<string,mixed> only the fields that the pages have */
    private static function written(array $post): array
    {
        $out = [];
        foreach ($post as $k => $v) {
            if (is_string($v) && !in_array($k, ['h_book', 'h_number', 'h_ok', 'surah', 'ayah', 'from', 'to', 'shown', 'asked', '_version'], true)) {
                $out[$k] = trim(str_replace("\r\n", "\n", $v));
            }
        }
        $surah = (string) ($post['surah'] ?? '');
        $ayah = self::latin((string) ($post['ayah'] ?? ''));
        if ($surah !== '' && $ayah !== '') {
            $out['surah'] = $surah;
            $out['ayah'] = $ayah;
            foreach (['from', 'to'] as $k) {
                if (ctype_digit((string) ($post[$k] ?? ''))) {
                    $out[$k] = (string) $post[$k];
                }
            }
        }
        if (($post['h_ok'] ?? '') === '1') { // «نعم، هذا هو» was pressed; otherwise the stored hadith stays
            $out['book'] = (string) ($post['h_book'] ?? '');
            $out['number'] = self::latin((string) ($post['h_number'] ?? ''));
        }
        if (isset($out['page'])) {
            $out['page'] = self::latin($out['page']);
        }
        if (!empty($post['asked'])) { // nothing chosen is an answer too
            foreach (['moments' => array_keys(LineBook::MOMENTS), 'prayers' => array_keys(EditorialSchema::PRAYERS)] as $k => $allowed) {
                $out[$k] = array_values(array_intersect($allowed, array_filter((array) ($post[$k] ?? []), 'is_string')));
            }
        }
        return $out;
    }

    private function store(Request $req, int $uid): Response
    {
        $a = self::asked($req->post);
        $t = $this->text($req->post);
        if ($t === null) {
            throw new ValidationError('لم نجد هذا الكلام. ارجع إلى القائمة واختره مرة أخرى.');
        }
        $type = $t['type'];
        $id = (string) $t['id'];
        $now = $this->editor->fields($type, $id);
        $new = [];
        foreach (self::written($req->post) as $k => $v) {
            $was = $now['values'][$k] ?? null;
            $same = is_array($v) ? $was !== null && array_values((array) $was) === $v : $was !== null && TextNormalizer::normalize(trim((string) $was)) === TextNormalizer::normalize($v);
            if (!$same && (array_key_exists($k, $now['values']) || in_array($k, ['surah', 'ayah', 'from', 'to'], true))) {
                $new[$k] = $v;
            }
        }
        if (isset($new['ayah']) || isset($new['surah']) || isset($new['from']) || isset($new['to'])) {
            $new = array_intersect_key(self::written($req->post), ['surah' => 1, 'ayah' => 1, 'from' => 1, 'to' => 1]) + $new;
        }
        if (isset($new['moments']) && !$new['moments']) {
            throw new ValidationError('اختر وقتًا واحدًا على الأقل يظهر فيه الكلام. وإن أردت ألا يراه الناس، فأوقف «يظهر للناس».');
        }
        $on = isset($req->post['shown']) ? $req->post['shown'] === '1' : null;
        $switch = $on !== null && $on !== (bool) $t['shown'];
        $this->pdo->beginTransaction(); // both are done, or neither
        try {
            if ($switch) {
                $this->approvals->show($type, $id, $on, $uid);
            }
            if ($new) {
                $saved = $this->editor->save($type, $id, $new + (ctype_digit((string) ($req->post['_version'] ?? '')) && (int) $req->post['_version'] > 0 && !$switch ? ['_version' => (string) $req->post['_version']] : []), $uid);
            }
            if (!empty($saved['notice'])) { // one that nobody has seen yet is not wiped away by a later save
                (new DashboardState($this->pdo))->set(0, self::noticeName($t), (string) $saved['notice']);
            }
            $this->pdo->commit();
        } catch (\Throwable $e) {
            if ($this->pdo->inTransaction()) {
                $this->pdo->rollBack();
            }
            throw $e;
        }
        $what = $new ? (!empty($t['nextVersionOnly']) ? 'proposed' : 'saved') : ($switch ? ($on ? 'shown' : 'hidden') : 'same');
        return Response::redirect(self::to('read', $a, ['t' => self::key($t), 'one' => (string) ($req->post['one'] ?? ''), 'n' => (string) ($req->post['n'] ?? ''), 'c' => (string) ($req->post['c'] ?? ''), 'what' => $what, 'form' => self::key($t)]));
    }

    private function older(Request $req): Response
    {
        $a = self::asked($req->query);
        $t = $this->text($req->query);
        if ($t === null) {
            return Response::redirect('/admin/find');
        }
        $keepUrl = ['t' => self::key($t), 'one' => (string) ($req->query['one'] ?? ''), 'n' => (string) ($req->query['n'] ?? ''), 'c' => (string) ($req->query['c'] ?? '')];
        $back = self::to('change', $a, $keepUrl);
        $o = '';
        $list = $this->editor->versions($t['type'], (string) $t['id']);
        if (count($list) < 2) {
            return $this->page('الكلام القديم', '<div class="card"><p>لم يتغيّر هذا الكلام من قبل، فليس له كلام قديم.</p></div>', '', $back, 'ارجع');
        }
        foreach ($list as $v) {
            $o .= '<div class="card' . ($v['current'] ? ' soft' : '') . '"><p class="place">' . ($v['current'] ? 'الكلام الآن' : 'كلام قديم') . '</p><p class="quiet">' . self::h(self::when($v['at'])) . ($v['by'] === '' ? '' : '، كتبه ' . self::h($v['by'])) . '</p>';
            foreach ($v['parts'] as $p) {
                $o .= ($p['label'] === '' ? '' : '<p class="quiet sub">' . self::h($p['label']) . '</p>') . self::prose($p['text'], $back);
            }
            $o .= ($v['current'] ? '' : '<form method="post" action="/admin/older">' . ($this->csrf)() . self::keep($a, $keepUrl) . '<input type="hidden" name="version" value="' . (int) $v['version'] . '"><button class="btn line">ارجع إلى هذا الكلام</button></form>') . '</div>';
        }
        return $this->page('الكلام القديم', $o, '', $back, 'ارجع');
    }

    private function restore(Request $req, int $uid): Response
    {
        $a = self::asked($req->post);
        $t = $this->text($req->post);
        if ($t === null) {
            throw new ValidationError('لم نجد هذا الكلام. ارجع إلى القائمة واختره مرة أخرى.');
        }
        (new DashboardState($this->pdo))->set(0, self::noticeName($t), ''); // the old words come back with their own source
        $this->editor->restore($t['type'], (string) $t['id'], (int) ($req->post['version'] ?? 0), $uid);
        return Response::redirect(self::to('read', $a, ['t' => self::key($t), 'one' => (string) ($req->post['one'] ?? ''), 'n' => (string) ($req->post['n'] ?? ''), 'c' => (string) ($req->post['c'] ?? ''), 'what' => 'restored', 'form' => self::key($t)]));
    }

    // ---- adding -----------------------------------------------------------------------------------------------------

    private function addChoice(): Response
    {
        $o = '<p class="lead">ماذا تريد أن تضيف؟</p>';
        foreach (['niyyah' => ['star', 'نية', 'تظهر في السطر الأول من الإشعار'], 'benefit' => ['check', 'فائدة أو ذكر', 'تظهر في السطر الثالث من الإشعار'], 'post' => ['text', 'منشور', 'كلام طويل، ومعه صورة أو فيديو إن أردت'],
            'hadith' => ['search', 'حديث', 'تختاره بالكتاب والرقم: البخاري أو مسلم'], 'scholar' => ['mark', 'قول عالم', 'مع اسم الكتاب ورقم الصفحة']] as $k => [$icon, $title, $about]) {
            $o .= '<a class="card door small" href="/admin/add/' . $k . '"><span class="ico">' . self::icon($icon, 25) . '</span><span><b>' . $title . '</b><small>' . $about . '</small></span>' . self::icon('on', 20) . '</a>';
        }
        return $this->page('أضف جديدًا', $o . '<div class="card soft">بعد الاختيار نسألك سؤالًا واحدًا في كل صفحة. ولا يظهر شيء للناس حتى توافق عليه.</div>', 'أضف جديدًا');
    }

    private function addForm(string $kind): Response
    {
        $title = ['niyyah' => 'نية جديدة', 'benefit' => 'فائدة أو ذكر جديد', 'post' => 'منشور جديد', 'hadith' => 'حديث جديد', 'scholar' => 'قول عالم جديد'][$kind];
        $most = LineBook::mostRows($kind === 'scholar' ? 'qawl' : 'niyyah') * LineBook::LETTERS - ($kind === 'scholar' ? 30 : 0); // «قال فلان عن كذا» stands before a quote
        $name = ['post' => 'body', 'scholar' => 'quote'][$kind] ?? 'text';
        $nav = function (bool $first, bool $last): string {
            return '<p class="len over" data-steperr role="alert"></p><div class="stack">' . ($last ? '<button class="btn">' . self::icon('check') . 'احفظ</button>' : '<button type="button" class="btn" data-next hidden>التالي</button>') . ($first ? '' : '<button type="button" class="link" data-prev hidden>السؤال السابق</button>') . '</div>';
        };
        $words = '<textarea id="w0" name="' . $name . '" data-similar data-need="اكتب الكلام أولًا."' . ($kind === 'post' ? ' class="long"' : ' data-most="' . $most . '" data-livekey="text" rows="3" aria-describedby="lw0"') . ' maxlength="20000" aria-label="الكلام"></textarea>' . ($kind === 'post' ? '' : '<p class="len" id="lw0" role="status"></p>');
        $similar = '<div class="card" data-similarbox hidden><b>عندنا كلام قريب من هذا</b><div data-similarlist></div><p class="quiet">إن كان هو نفسه، فلا داعي لإضافته. وإن كان مختلفًا، فاضغط «التالي».</p></div>';
        $steps = [];
        if ($kind === 'hadith') {
            $steps[] = ['أي حديث؟', $this->hadithField('', '')];
            $steps[] = ['هل تريد أن تكتب شرحًا؟', '<textarea class="long" id="w0" name="explanation" maxlength="20000" aria-label="الشرح"></textarea><p class="quiet">الشرح من كلامك أنت. اتركه فارغًا إن لم ترد.</p>'];
        } else {
            $steps[] = ['ما الكلام؟', ($kind === 'post' ? '<label class="f" for="wt">العنوان</label><input class="box" id="wt" name="title" maxlength="300" data-need="اكتب العنوان أولًا."><p class="f">الكلام</p>' : '') . $words . $similar];
            if ($kind === 'scholar') {
                $steps[] = ['من قاله، وأين؟', $this->citeField() . '<label class="f" for="about">عن أي شيء يتكلم؟</label><input class="box" id="about" name="about" maxlength="120" placeholder="مثال: فوائد الذكر" data-need="اكتب بكلمة أو كلمتين عن أي شيء يتكلم.">'];
            } else {
                $origins = ['own' => 'من كلامنا', 'quran' => 'آية', 'hadith' => 'حديث'] + ($kind === 'post' ? ['scholar' => 'كلام عالم'] : []);
                $chips = '';
                foreach ($origins as $k => $label) {
                    $chips .= '<label class="chip"><input type="radio" name="origin" value="' . $k . '"' . ($k === 'own' ? ' checked' : '') . '>' . $label . '</label>';
                }
                $steps[] = ['ما مصدره؟', '<div class="chips">' . $chips . '</div><fieldset class="plain" data-origin="quran" hidden disabled>' . $this->ayahField('', '', false) . '</fieldset><fieldset class="plain" data-origin="hadith" hidden disabled>' . $this->hadithField('', '') . '</fieldset>'
                    . ($kind === 'post' ? '<fieldset class="plain" data-origin="scholar" hidden disabled>' . $this->citeField() . '</fieldset>' : '')];
            }
        }
        if ($kind === 'post') {
            [$field, $script] = ($this->uploader)();
            $script = str_replace('احفظ المنشور أو انشره.', 'اضغط «احفظ».', $script);
            // The uploader of the old form, in the words of this one.
            $field = (string) preg_replace(['~(<small[^>]*id="upload_status"[^>]*>).*?(</small>)~su', '~<label class="file">[^<]*~u'], ['$1قد يأخذ رفع الفيديو بضع دقائق.$2', '<label class="btn line file">اختر فيديو من جهازك'], $field);
            $steps[] = ['هل معه صورة أو فيديو؟', '<p class="quiet">إن لم ترد، فاضغط «احفظ».</p><div class="stack"><label class="btn line file">اختر صورة من جهازك<input type="file" name="file" accept="image/jpeg,image/png,image/webp" data-file></label><p class="len" data-filename role="status"></p></div>' . $field];
        } elseif ($kind !== 'hadith') {
            $steps[] = ['متى يظهر؟', $kind === 'scholar' ? $this->whenField(self::moments('dhikr', []), ['after'], []) . '<p class="quiet">يظهر القول مع الأذكار.</p>' : $this->whenField(LineBook::MOMENTS, [], [], $kind === 'benefit')];
            $steps[] = ['هكذا يظهر في الهاتف', '<div class="phone flat"><div class="n"><p class="app">وَذَكِّر · الآن</p><h2>حان وقت الصلاة</h2><p class="livetext" data-live="text"></p></div></div>'];
        }
        $o = '<form method="post" action="/admin/add/' . $kind . '" enctype="multipart/form-data" data-keep="add-' . $kind . '">' . ($this->csrf)() . $this->kept() . '<p class="stepno" data-stepno role="status"></p>';
        foreach ($steps as $i => [$question, $inside]) {
            $o .= '<section class="step"><h2 class="f" style="font-size:1.375rem" tabindex="-1">' . $question . '</h2>' . $inside . $nav($i === 0, $i === count($steps) - 1) . '</section>';
        }
        $o .= '<p class="quiet center">لا يظهر شيء للناس حتى توافق عليه.</p></form>';
        return $this->page($title, $o . (isset($script) ? '<script nonce="' . ($this->nonce)() . '">' . $script . '</script>' : ''), 'أضف جديدًا', '/admin/add', 'ارجع');
    }

    private function addNew(string $kind, Request $req, int $uid): Response
    {
        $f = self::written($req->post);
        $origin = in_array($f['origin'] ?? '', ['own', 'quran', 'hadith', 'scholar'], true) ? $f['origin'] : 'own';
        if (($kind === 'hadith' || $origin === 'hadith') && !isset($f['number'])) {
            throw new ValidationError('اختر كتاب الحديث ورقمه، ثم اضغط «نعم، هذا هو».');
        }
        if ($origin === 'quran' && !isset($f['ayah'])) {
            throw new ValidationError('اختر السورة، واكتب رقم الآية.');
        }
        if (in_array($kind, ['niyyah', 'benefit', 'scholar'], true) && empty($f['moments'])) {
            throw new ValidationError('اختر وقتًا واحدًا على الأقل يظهر فيه الكلام.');
        }
        // What was chosen, never typed, stands below the words in the post.
        $below = '';
        if ($origin === 'quran') {
            $below = "\n\n" . QuranText::line((int) $f['surah'], (int) $f['ayah']);
        } elseif ($origin === 'hadith') {
            $h = $this->editor->hadith($f['book'], $f['number']);
            if (!$h['ok']) {
                throw new ValidationError($h['message']);
            }
            $below = "\n\n«" . $h['text'] . '» [' . $h['book'] . ' (' . $h['number'] . ')]';
        }
        if ($kind === 'post') {
            $f['body'] = ($f['body'] ?? '') . $below;
            if ($origin === 'hadith') {
                $f = ['source' => $f['book'], 'reference_text' => 'رقم ' . $f['number']] + $f;
            } elseif ($origin === 'scholar') {
                $f = ['source' => $f['book'] ?? '', 'author' => $f['by'] ?? '', 'reference_text' => 'صفحة ' . ($f['page'] ?? '')] + $f;
            }
            if (!empty($req->files['file'])) {
                $f['file'] = $req->files['file'];
            }
        } elseif ($kind === 'benefit') {
            $before = array_intersect(['before', 'at'], $f['moments']);
            if ($before && count($before) !== count($f['moments'])) {
                throw new ValidationError('اختر قبل الصلاة وعند الأذان، أو اختر بعد الصلاة وصباحًا ومساءً. لا يجتمع الاثنان في كلام واحد.');
            }
            $kind = $before ? 'faidah' : 'dhikr';
        } elseif ($kind === 'scholar') {
            $kind = 'qawl';
            $f['links'] = ['dhikr'];
        }
        if (in_array($kind, ['niyyah', 'faidah', 'dhikr'], true) && $below !== '') {
            $f['full_post'] = ($f['text'] ?? '') . $below;
        }
        $new = $this->editor->add($kind, $f, $uid);
        return Response::redirect(self::to('read', [], ['t' => $new['type'] . ':' . $new['id'], 'one' => '1', 'what' => 'added', 'form' => 'add-' . substr($req->path, strlen('/admin/add/'))]));
    }

    // ---- as it looks on the phone -----------------------------------------------------------------------------------

    private function phone(Request $req): Response
    {
        $m = is_string($req->query['m'] ?? null) && isset(LineBook::MOMENTS[$req->query['m']]) ? $req->query['m'] : 'at';
        $p = in_array($m, ['morning', 'evening'], true) ? '' : (is_string($req->query['p'] ?? null) && isset(EditorialSchema::PRAYERS[$req->query['p']]) ? $req->query['p'] : 'fajr');
        $turn = max(0, min(500, (int) ($req->query['n'] ?? 0)));
        $full = ($req->query['f'] ?? '') === 'full';
        $url = function (array $over) use ($m, $p, $full): string {
            return self::to('phone', [], $over + ['m' => $m, 'p' => $p, 'f' => $full ? 'full' : '']);
        };
        $chip = function (string $label, string $href, bool $on): string { return '<a class="chip' . ($on ? ' on' : '') . '"' . ($on ? ' aria-current="true"' : '') . ' href="' . self::h($href) . '">' . $label . '</a>'; };
        $o = '<h2 class="q">أي صلاة؟</h2><div class="chips">';
        foreach (EditorialSchema::PRAYERS as $k => $label) {
            $o .= $chip($label, $url(['p' => $k, 'm' => $p === '' ? 'at' : $m]), $k === $p);
        }
        $o .= $chip('صباحًا', $url(['m' => 'morning', 'p' => '']), $m === 'morning') . $chip('مساءً', $url(['m' => 'evening', 'p' => '']), $m === 'evening') . '</div>';
        if ($p !== '') {
            $o .= '<h2 class="q">متى؟</h2><div class="chips">';
            foreach (['before', 'at', 'after'] as $k) {
                $o .= $chip(LineBook::MOMENTS[$k], $url(['m' => $k]), $k === $m);
            }
            $o .= '</div>';
        }
        $view = $this->lines->preview($m, $p, $turn, null, !$full);
        $here = $url(['n' => (string) $turn]);
        $rows = '';
        $order = ['السطر الأول', 'السطر الثاني', 'السطر الثالث', 'السطر الرابع', 'السطر الخامس'];
        $byNo = [];
        foreach ($this->lines->all() as $l) {
            $byNo[$l['no']] = $l['id'];
        }
        $names = ['niyyah' => 'النية', 'name' => 'الاسم', 'faidah' => 'الفائدة', 'moment' => 'الوقت', 'qawl' => 'قول عالم'];
        foreach (array_values(array_filter($full ? $view['sections'] : $view['short'], function ($s) { return ($s['shown'] ?? true); })) as $i => $s) {
            $rows .= '<a class="nline" href="' . self::h(self::to('change', [], ['t' => 'line:' . ($byNo[$s['no']] ?? ''), 'one' => '1'])) . '"><span><small>' . ($order[$i] ?? '') . ': ' . ($full ? self::h($s['label']) : $names[$s['section']] ?? self::h($s['label'])) . '</small>' . self::h(self::d($s['text'])) . '</span>' . self::icon('edit', 21) . '</a>';
        }
        $o .= '<div class="phone"><div class="n"><p class="app">وَذَكِّر · الآن</p><h2>' . self::h($view['title']) . '</h2>' . $rows . '</div></div><p class="quiet">اضغط على أي سطر لتعدّله. والكلام يتغيّر كل يوم من تلقاء نفسه.</p>';
        $open = !empty($req->query['open']);
        $o .= '<div class="btns"><a class="btn line" href="' . self::h($url(['n' => (string) ($turn + 1)])) . '">' . self::icon('skip') . 'مثال آخر</a><a class="btn line" href="' . self::h($url(['n' => (string) $turn, 'open' => $open ? '' : '1'])) . ($open ? '' : '#post') . '">' . self::icon('eye') . ($open ? 'أغلق المنشور' : 'افتح المنشور') . '</a></div>';
        if ($open) {
            $o .= '<div id="post">';
            $seen = [];
            foreach ($view['sections'] as $s) {
                if (isset($seen[$s['id']])) {
                    continue;
                }
                $seen[$s['id']] = true;
                $o .= '<article class="card"><p class="place">' . self::h($s['label']) . '</p><p class="read"><b>' . self::h($s['post']['title']) . '</b></p>' . self::prose((string) $s['post']['fullPost'], $here);
                foreach ((array) $s['post']['sources'] as $src) {
                    $o .= '<p class="quiet">' . self::h(self::d($src['citation'] . (isset($src['grade']) ? ' · ' . $src['grade'] : ''))) . '</p>';
                }
                $o .= '</article>';
            }
            foreach ($view['related'] as $r) {
                $o .= '<article class="card"><p class="place">منشور معه</p><p class="read"><b>' . self::h($r['title']) . '</b></p>' . self::prose((string) $r['text'], $here) . '</article>';
            }
            $o .= '</div>';
        }
        if ($this->auth->can('admin')) {
            $o .= '<details><summary>خيارات أخرى</summary><p class="q">شكل الإشعار</p><div class="chips">' . $chip('مختصر', $url(['f' => '', 'n' => (string) $turn]), !$full) . $chip('كامل', $url(['f' => 'full', 'n' => (string) $turn]), $full)
                . '</div><p><a class="link" href="/admin/lines?' . self::h(http_build_query(array_filter(['m' => $m, 'p' => $p], 'strlen'))) . '">رتّب أقسام الإشعار، أو أوقف قسمًا</a></p></details>';
        }
        return $this->page('كما يظهر في الهاتف', $o, 'كما يظهر في الهاتف');
    }

    // ---- answers for the scripts of these pages ----------------------------------------------------------------------

    private function words(Request $req): Response
    {
        $s = self::latin((string) ($req->query['s'] ?? ''));
        $a = self::latin((string) ($req->query['a'] ?? ''));
        $ayah = ctype_digit($a) ? (self::hafs()[$s][(int) $a - 1] ?? null) : null;
        if ($ayah === null) {
            $count = count(self::hafs()[$s] ?? []);
            return Response::json(200, ['error' => $count ? 'آيات هذه السورة ' . self::d($count) . '. اكتب رقمًا من ١ إلى ' . self::d($count) . '.' : 'اختر السورة أولًا.']);
        }
        // An ayah is cut only where it has a stopping mark. The marks are those of the stored text, the letters those of the font.
        $words = array_values(array_filter(explode(' ', $ayah), function ($w) { return (bool) preg_match('/\pL/u', $w); }));
        $parts = [];
        $at = 0;
        foreach (QuranText::parts((int) $s, (int) $a) as $p) {
            $n = count(explode(' ', $p));
            $parts[] = implode(' ', array_slice($words, $at, $n));
            $at += $n;
        }
        return Response::json(200, ['parts' => $at === count($words) ? $parts : [implode(' ', $words)], 'reference' => 'سورة ' . QuranText::surahs()[(int) $s] . '، الآية ' . self::d($a)]);
    }

    private function hadithText(Request $req): Response
    {
        $h = $this->editor->hadith((string) ($req->query['book'] ?? ''), self::latin((string) ($req->query['number'] ?? '')));
        return Response::json(200, $h['ok'] ? ['text' => $h['text'], 'about' => ($h['narrator'] === '' ? '' : 'عن ' . $h['narrator'] . '، ') . $h['book'] . '، رقم ' . self::d($h['number'])] : ['error' => $h['message']]);
    }

    private function similar(Request $req): Response
    {
        $q = mb_substr(trim((string) ($req->query['q'] ?? '')), 0, 2000, 'UTF-8');
        $found = mb_strlen($q, 'UTF-8') < 6 ? [] : $this->editor->similar($q);
        return Response::json(200, array_slice(array_map(function ($t) { return is_array($t) ? self::d(isset($t['parts']) ? self::face($t) : (string) ($t['text'] ?? '')) : self::d((string) $t); }, array_values($found)), 0, 3));
    }

    // ---- «أظهر للناس ما وافقت عليه فقط» ------------------------------------------------------------------------------

    private function onlyApproved(Request $req): Response
    {
        $on = $this->approvals->onlyApproved();
        $see = $this->approvals->onlyApprovedPreview();
        $o = isset($req->query['done']) ? $this->say($on ? 'شُغّل. يرى الناس الآن ما وافقت عليه فقط.' : 'أُوقف. رجع كل شيء كما كان.') : '';
        $o .= '<div class="card"><p>' . self::h($see['covers']) . '</p><p class="quiet">لا يُحذف شيء ولا يتغيّر. حين توقفه يرجع كل شيء كما كان.</p></div>';
        if (!$on) {
            $o .= '<section class="card"><p class="place">لو شغّلته الآن، يختفي عن الناس</p>';
            foreach ($see['gone'] as $g) {
                $o .= '<div class="row"><span>' . self::h($g['label']) . '</span><b>' . self::d((int) $g['count']) . '</b></div>';
            }
            $o .= '</section>';
            if ($see['refused']) {
                return $this->page('أظهر للناس ما وافقت عليه فقط', $o . $this->say('لا يمكن تشغيله الآن، لأن أوقاتًا ستبقى بلا كلام كافٍ:', '', 'wait') . '<div class="card"><p>' . implode('<br>', array_map([self::class, 'h'], array_slice($see['refused'], 0, 4))) . (count($see['refused']) > 4 ? '<br>وكذلك أوقات أخرى.' : '') . '</p></div>', '', '/admin/advanced', 'صفحات متقدمة');
            }
        }
        $o .= '<form method="post" action="/admin/only-approved" class="stack">' . ($this->csrf)() . '<input type="hidden" name="on" value="' . ($on ? '0' : '1') . '"><button class="btn">' . ($on ? 'أوقفه، وأظهر كل شيء' : 'شغّله') . '</button></form>';
        return $this->page('أظهر للناس ما وافقت عليه فقط', $o, '', '/admin/advanced', 'صفحات متقدمة');
    }

    private function switchOnly(Request $req, int $uid): Response
    {
        $this->approvals->setOnlyApproved(($req->post['on'] ?? '') === '1', $uid);
        return Response::redirect('/admin/only-approved?done=1');
    }

    // ---- «صفحات متقدمة» ----------------------------------------------------------------------------------------------

    private function advanced(): Response
    {
        $groups = [
            'الأخطاء والتصحيحات' => ['/admin/mistakes' => 'أخطاء كتبها المراجع', '/admin/proposals' => 'تصحيحات للنسخة القادمة', '/admin/only-approved' => 'أظهر للناس ما وافقت عليه فقط', '/admin/lines/check' => 'سطور تحتاج نظرك'],
            'المنشورات والملفات' => ['/admin/posts' => 'كل المنشورات', '/admin/topics' => 'المواضيع', '/admin/media' => 'الصور والفيديو', '/admin/slots' => 'منشور الصباح والمساء', '/admin/hadith' => 'صفحة الأحاديث', '/admin/archived' => 'المؤرشف', '/admin/deleted' => 'المحذوف'],
            'الإشعارات' => ['/admin/lines' => 'سطور الإشعارات، وترتيب أقسامها', '/admin/names' => 'أسماء الله الحسنى', '/admin/intentions' => 'النوايا', '/admin/e/template' => 'قوالب الإشعارات', '/admin/e/combo' => 'تركيبات الإشعارات', '/admin/e/worship' => 'مكتبة العبادة', '/admin/worship-import' => 'إدخال مكتبة العبادة من ملف'],
            'التطبيق' => ['/admin/app' => 'تحديثات التطبيق', '/admin/quran' => 'القرآن: الكتب والأصوات', '/admin/tasks' => 'قائمة ما قبل الإصدار'],
            'اللوحة نفسها' => ['/admin/home' => 'الصفحة الأولى القديمة', '/admin/users' => 'المستخدمون', '/admin/audit' => 'سجل التعديلات', '/admin/bulk' => 'أرشفة عدة عناصر', '/admin/more' => 'المزيد'],
        ];
        $o = '<p class="lead">هذه الصفحات لصاحب التطبيق فقط.</p>';
        foreach ($groups as $title => $links) {
            $o .= '<section class="card ownerlist"><p class="place">' . $title . '</p>';
            foreach ($links as $href => $label) {
                $o .= '<a href="' . $href . '"><span style="flex:1">' . $label . '</span>' . self::icon('on', 19) . '</a>';
            }
            $o .= '</section>';
        }
        return $this->page('صفحات متقدمة', $o);
    }
}
