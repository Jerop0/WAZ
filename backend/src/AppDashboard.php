<?php
declare(strict_types=1);

namespace Wadhakkir;

/** «نسخة التطبيق»: what people have now, «ما الجديد», and the three buttons. Each asks before it acts. */
final class AppDashboard
{
    private const STATES = ['NEW' => 'لم تُرسل بعد', 'TEST' => 'على هاتفك فقط', 'ALL' => 'عند الجميع', 'STOPPED' => 'أوقفتها'];
    private const ASK = [
        'test' => ['TEST', 'جرّبها على هاتفي أولًا', 'تصل هذه النسخة إلى الهواتف التي فُتح فيها «استقبل النسخ التجريبية» فقط.'],
        'all' => ['ALL', 'أرسلها للجميع', 'تصل هذه النسخة إلى كل من عنده التطبيق من عندنا، خلال يوم أو يومين.'],
        'stop' => ['STOPPED', 'أوقف هذه النسخة', 'لن تصل إلى هواتف جديدة. من وصلته لا ترجع عنده النسخة القديمة، ويحتاج إلى نسخة أحدث.'],
    ];

    /** @var AppReleases */
    private $releases;
    /** @var callable(string,string,int=):Response */
    private $page;
    /** @var callable():string */
    private $csrf;

    public function __construct(AppReleases $releases, callable $page, callable $csrf)
    {
        $this->releases = $releases;
        $this->page = $page;
        $this->csrf = $csrf;
    }

    private static function h(string $v): string
    {
        return htmlspecialchars($v, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
    }

    private static function digits(string $v): string
    {
        return strtr($v, ['0' => '٠', '1' => '١', '2' => '٢', '3' => '٣', '4' => '٤', '5' => '٥', '6' => '٦', '7' => '٧', '8' => '٨', '9' => '٩']);
    }

    /** The short card of the first page. */
    public function card(): string
    {
        $now = $this->releases->latest('all');
        $waiting = $this->releases->latest('test');
        $line = $now === null ? 'لم تُرسل نسخة للجميع بعد.' : 'عند الناس الآن: ' . self::digits((string) $now['version_name']);
        if ($waiting !== null && ($now === null || (int) $waiting['version_code'] > (int) $now['version_code'])) {
            $line .= ' · تجرّبها أنت: ' . self::digits((string) $waiting['version_name']);
        }
        return '<div class="card"><h3>نسخة التطبيق</h3><p class="sub">' . self::h($line) . '</p><div class="actbar"><a class="btn ghost big" href="/admin/app">افتح</a></div></div>';
    }

    public function route(Request $req, string $path): Response
    {
        if ($path === '/admin/app' && $req->method === 'GET') {
            return $this->show((string) ($req->query['saved'] ?? ''));
        }
        if (preg_match('#^/admin/app/(\d{1,9})/(notes|test|all|stop)$#', $path, $m)) {
            $row = $this->releases->row((int) $m[1]);
            if ($row !== null && $m[2] === 'notes' && $req->method === 'POST') {
                $this->releases->setNotes((int) $m[1], (string) ($req->post['notes'] ?? ''));
                return Response::redirect('/admin/app?saved=notes');
            }
            if ($row !== null && isset(self::ASK[$m[2]])) {
                [$state, $label, $about] = self::ASK[$m[2]];
                if ($req->method === 'POST') {
                    $this->releases->setState((int) $m[1], $state);
                    return Response::redirect('/admin/app?saved=' . $m[2]);
                }
                return ($this->page)($label, '<div class="card narrow"><h2>' . self::h($label) . '؟</h2><p>النسخة ' . self::h(self::digits((string) $row['version_name'])) . '. ' . self::h($about) . '</p>'
                    . '<form method="post" action="' . self::h($path) . '" class="actions">' . ($this->csrf)() . '<button' . ($m[2] === 'stop' ? ' class="dangerfill"' : '') . '>نعم، ' . self::h($label) . '</button>'
                    . '<a class="btn ghost" href="/admin/app">رجوع</a></form></div>');
            }
        }
        return ($this->page)('غير موجود', '<p class="err">الصفحة غير موجودة.</p>', 404);
    }

    private function show(string $saved): Response
    {
        $said = ['notes' => 'حُفظ «ما الجديد».', 'test' => 'النسخة الآن على هاتفك فقط.', 'all' => 'بدأ إرسال النسخة للجميع.', 'stop' => 'أوقفنا النسخة. لن تصل إلى هواتف جديدة.'][$saved] ?? '';
        $out = '<div class="pagehead"><div><h2>نسخة التطبيق</h2><p class="sub">النسخة التي تصل وحدها إلى من عنده التطبيق من عندنا. من نزّله من Google Play يحدّثه Google.</p></div></div>'
            . ($said !== '' ? '<p class="ok">' . $said . '</p>' : '');
        $rows = $this->releases->all();
        if (!$rows) {
            $out .= '<p class="empty">لا نسخة هنا بعد. تظهر حين يرفعها المطوّر.</p>';
        }
        foreach ($rows as $i => $r) {
            $code = (int) $r['version_code'];
            $state = (string) $r['state'];
            $head = 'النسخة ' . self::h(self::digits((string) $r['version_name'])) . ' <span class="pill' . ($state === 'ALL' ? ' published' : ($state === 'STOPPED' ? ' archived' : ' draft')) . '">' . self::STATES[$state] . '</span>';
            $about = '<p class="sub">' . self::h(CairoTime::show((string) $r['created_at'])) . ' · ' . self::digits(number_format(((int) $r['size_bytes']) / 1048576, 1)) . ' ميجابايت</p>';
            if ($i > 0) {
                $out .= '<details class="card"><summary>' . $head . '</summary>' . $about . '<p>' . nl2br(self::h((string) $r['notes_ar'])) . '</p>'
                    . ($state === 'ALL' || $state === 'TEST' ? '<div class="actbar"><a class="btn dangerlink" href="/admin/app/' . $code . '/stop">أوقف هذه النسخة</a></div>' : '') . '</details>';
                continue;
            }
            $out .= '<div class="card"><h3>' . $head . '</h3>' . $about
                . '<form method="post" action="/admin/app/' . $code . '/notes">' . ($this->csrf)()
                . '<label>ما الجديد<textarea name="notes" rows="3" style="min-height:0">' . self::h((string) $r['notes_ar']) . '</textarea><span class="hint">ثلاثة أسطر على الأكثر. يراها المستخدم مرة واحدة بعد التحديث.</span></label>'
                . '<button class="secondary">احفظ «ما الجديد»</button></form><div class="actbar" style="margin-top:16px">'
                . ($state !== 'TEST' && $state !== 'ALL' ? '<a class="btn big" href="/admin/app/' . $code . '/test">جرّبها على هاتفي أولًا</a>' : '')
                . ($state === 'TEST' ? '<a class="btn big" href="/admin/app/' . $code . '/all">أرسلها للجميع</a>' : '')
                . ($state === 'TEST' || $state === 'ALL' ? '<a class="btn dangerlink big" href="/admin/app/' . $code . '/stop">أوقف هذه النسخة</a>' : '') . '</div>'
                . ($state === 'TEST' || $state === 'ALL' ? '<p class="hint">الإيقاف يمنع وصولها إلى هواتف جديدة فقط. الهاتف الذي وصلته يحتاج إلى نسخة أحدث.</p>' : '') . '</div>';
        }
        return ($this->page)('نسخة التطبيق', $out);
    }
}
