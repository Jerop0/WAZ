<?php
declare(strict_types=1);

namespace Wadhakkir;

/** «القرآن» in the dashboard: which books, voices and translations people see, which source answers, and what is saved. */
final class QuranDashboard
{
    private const SOURCES = [
        'source:surah' => ['تطبيق سورة، مركز تفسير', 'منه التفاسير والإعراب ومعلومات السور والصور.'],
        'source:enc' => ['موسوعة القرآن QuranEnc', 'منها الميسر ومعاني الكلمات والترجمات.'],
        'source:audio' => ['تلاوات everyayah.com', 'يسمعها الهاتف من هناك مباشرة.'],
        'source:mp3quran' => ['«كل القراء» من mp3quran.net', 'يسمعها الهاتف من هناك مباشرة.'],
    ];

    /** @var QuranTexts */
    private $texts;
    /** @var callable(string,string,int=):Response */
    private $page;
    /** @var callable():string */
    private $csrf;

    public function __construct(QuranTexts $texts, callable $page, callable $csrf)
    {
        $this->texts = $texts;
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

    /** The short card of the first page: it speaks only when a source is silent. */
    public function card(): string
    {
        $silent = array_filter(array_keys(self::SOURCES), [$this, 'isSilent']);
        $line = $silent ? 'مصدر لا يرد الآن: ' . implode('، ', array_map(function ($s) { return self::SOURCES[$s][0]; }, $silent)) : 'التفاسير والقراء والترجمات.';
        return '<div class="card"><h3>القرآن</h3><p class="sub">' . self::h($line) . '</p><div class="actbar"><a class="btn ghost big" href="/admin/quran">افتح</a></div></div>';
    }

    private function isSilent(string $source): bool
    {
        $s = $this->texts->setting($source);
        return $s['failed_at'] !== null && ($s['ok_at'] === null || $s['failed_at'] > $s['ok_at']);
    }

    private function known(string $name): bool
    {
        if (isset(QuranTexts::WORKS[$name]) || isset(self::SOURCES[$name])) {
            return true;
        }
        foreach (QuranTexts::voices() as $v) {
            if ($name === 'voice:' . $v['id']) {
                return true;
            }
        }
        return in_array($name, array_map(function ($t) { return 'tr-' . $t['key']; }, $this->texts->translations()), true);
    }

    public function route(Request $req, string $path): Response
    {
        if ($path !== '/admin/quran') {
            return ($this->page)('غير موجود', '<p class="err">الصفحة غير موجودة.</p>', 404);
        }
        if ($req->method !== 'POST') {
            return $this->show((string) ($req->query['saved'] ?? ''));
        }
        $name = (string) ($req->post['name'] ?? '');
        if (!$this->known($name)) {
            return ($this->page)('غير موجود', '<p class="err">لا يوجد شيء بهذا الاسم.</p>', 404);
        }
        $said = 'done';
        switch ((string) ($req->post['do'] ?? '')) {
            case 'on':
            case 'off':
                $this->texts->change($name, ['is_on' => $req->post['do'] === 'on' ? 1 : 0]);
                break;
            case 'clear':
                $this->texts->clear($name);
                $said = 'cleared';
                break;
            case 'address':
                $address = trim((string) ($req->post['address'] ?? ''));
                if (!isset(self::SOURCES[$name]) || ($address !== '' && !preg_match('#^https://[a-z0-9.-]+(/[A-Za-z0-9._/-]*)?$#', $address))) {
                    $said = 'bad';
                    break;
                }
                $this->texts->change($name, ['address' => $address]);
                break;
            default:
                return ($this->page)('غير موجود', '<p class="err">لا يوجد هذا الزر.</p>', 404);
        }
        return Response::redirect('/admin/quran?saved=' . $said);
    }

    private function button(string $do, string $name, string $label, string $class = 'secondary'): string
    {
        return '<form method="post" action="/admin/quran" style="display:inline">' . ($this->csrf)() . '<input type="hidden" name="do" value="' . $do . '"><input type="hidden" name="name" value="' . self::h($name) . '">'
            . '<button class="' . $class . '">' . $label . '</button></form>';
    }

    private function row(string $name, string $title, string $about = '', int $saved = 0): string
    {
        $on = $this->texts->isOn($name);
        return '<div class="card"><h3>' . self::h($title) . ' <span class="pill ' . ($on ? 'published">ظاهر' : 'archived">مخفي') . '</span></h3>' . ($about === '' ? '' : '<p class="sub">' . self::h($about) . '</p>')
            . '<div class="actbar">' . $this->button($on ? 'off' : 'on', $name, $on ? 'أخفه' : 'أظهره')
            . ($saved > 0 ? $this->button('clear', $name, 'أفرغ المحفوظ (' . self::digits((string) $saved) . ')') : '') . '</div></div>';
    }

    private function show(string $saved): Response
    {
        $said = ['done' => 'تم الحفظ.', 'cleared' => 'أُفرغ المحفوظ. يُحضر النص من مصدره حين يفتحه أول قارئ.'][$saved] ?? '';
        $out = '<div class="pagehead"><div><h2>القرآن</h2><p class="sub">ما يراه الناس حول المصحف. المصحف نفسه داخل التطبيق ولا يتغير من هنا.</p></div></div>'
            . ($said !== '' ? '<p class="ok">' . $said . '</p>' : '') . ($saved === 'bad' ? '<p class="err">العنوان يبدأ بـ https:// ولا يحتوي على مسافات.</p>' : '');
        $out .= '<h3>المصادر</h3>';
        foreach (self::SOURCES as $name => [$title, $about]) {
            $s = $this->texts->setting($name);
            $silent = $this->isSilent($name);
            $phone = $name === 'source:audio' || $name === 'source:mp3quran';
            $state = $phone ? '' : ($silent ? 'لا يرد منذ ' . CairoTime::show((string) $s['failed_at']) : ($s['ok_at'] === null ? 'لم يُسأل بعد.' : 'آخر رد: ' . CairoTime::show((string) $s['ok_at'])));
            $out .= '<div class="card"><h3>' . self::h($title) . ($silent ? ' <span class="pill archived">لا يرد</span>' : '') . '</h3><p class="sub">' . self::h(trim($about . ' ' . $state)) . '</p>';
            if ($name === 'source:mp3quran') {
                $on = $this->texts->isOn($name);
                $out .= '<div class="actbar">' . $this->button($on ? 'off' : 'on', $name, $on ? 'أخفه' : 'أظهره') . '</div>';
            } else {
                $out .= '<details><summary>تغيير العنوان</summary><form method="post" action="/admin/quran">' . ($this->csrf)() . '<input type="hidden" name="do" value="address"><input type="hidden" name="name" value="' . $name . '">'
                    . '<label>العنوان<input name="address" dir="ltr" value="' . self::h((string) $s['address']) . '"><span class="hint">اتركه فارغًا ليعود العنوان الأصلي.</span></label><button class="secondary">احفظ</button></form></details>';
            }
            $out .= '</div>';
        }
        $counts = $this->texts->counts();
        $out .= '<h3>الكتب</h3>';
        foreach (QuranTexts::WORKS as $name => $w) {
            $out .= $this->row($name, $w[3], '', $counts[$name] ?? 0);
        }
        $out .= '<h3>القراء</h3>';
        foreach (QuranTexts::voices() as $v) {
            $out .= $this->row('voice:' . $v['id'], (string) $v['name'], (string) $v['style']);
        }
        $out .= '<details class="card"><summary>الترجمات</summary>';
        foreach ($this->texts->translations() as $t) {
            $out .= $this->row('tr-' . $t['key'], (string) $t['title'], 'النسخة ' . $t['version'], $counts['tr-' . $t['key']] ?? 0);
        }
        return ($this->page)('القرآن', $out . '</details>');
    }
}
