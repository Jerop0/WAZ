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
    /** @var ContentLifecycle */
    private $life;
    /** @var UploadService|null */
    private $uploads;
    /** @var string per-response CSP nonce for the dashboard's own small scripts */
    private $nonce = '';
    /** @var string script for the current page (run under the nonce), empty when none */
    private $script = '';
    /** @var EditorialDashboard|null */
    private $editorial;
    /** @var LineDashboard|null */
    private $lines;
    /** @var AppDashboard|null */
    private $appPage = null;
    /** @var ReaderDashboard|null the simple pages: read, check, approve */
    private $reader = null;
    /** @var QuranDashboard|null */
    private $quranPage = null;

    /** design/brand/wazaker_icon.svg */
    private const MARK = 'data:image/svg+xml;base64,PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciIHZpZXdCb3g9IjAgMCA1MTIgNTEyIj48ZGVmcz48bGluZWFyR3JhZGllbnQgaWQ9ImciIHgxPSIwIiB5MT0iMCIgeDI9IjAiIHkyPSIxIj48c3RvcCBvZmZzZXQ9IjAiIHN0b3AtY29sb3I9IiMwMTM5NTYiLz48c3RvcCBvZmZzZXQ9IjEiIHN0b3AtY29sb3I9IiMwNDIyMkYiLz48L2xpbmVhckdyYWRpZW50PjwvZGVmcz48cmVjdCB3aWR0aD0iNTEyIiBoZWlnaHQ9IjUxMiIgZmlsbD0idXJsKCNnKSIvPjxnIHRyYW5zZm9ybT0idHJhbnNsYXRlKDAgMTgpIj48cGF0aCB0cmFuc2Zvcm09InRyYW5zbGF0ZSgxNDcuNCA0MjAuMSkgc2NhbGUoMC4yMzg5IC0wLjIzODkpIiBkPSJNNzk5IDI4OVE3OTkgMjQ5IDc4MS4wIDE5NS4wUTc2MyAxNDEgNzQwIDEyNVE2MjMgNDYgNTA1LjAgMTcuMFEzODcgLTEyIDI2NCAtMTJRMTkxIC0xMiAxNTAuNSAtOC4wUTExMCAtNCAxMTAgOVExMTAgMTMgMTEzLjUgNDQuNVExMTcgNzYgMTIyLjAgMTE1LjBRMTI3IDE1NCAxMzIuNSAxODMuNVExMzggMjEzIDE0MiAyMTNRMTQ5IDIxMyAxOTcuMCAyMDcuNVEyNDUgMjAyIDI4MyAyMDJRMzM1IDIwMiA0MDUuMCAyMTEuNVE0NzUgMjIxIDU0NC41IDIzNy4wUTYxNCAyNTMgNjY2LjAgMjcyLjVRNzE4IDI5MiA3MzQgMzEyUTcyNiAzODIgNjgxLjUgNDQwLjVRNjM3IDQ5OSA1NzQuMCA1NDMuNVE1MTEgNTg4IDQ0Ni4wIDYxNi41UTM4MSA2NDUgMzMyIDY1NFEzMjMgNjU5IDMyMyA2NzFRMzIzIDY4MyAzMzAuNSA3MTQuNVEzMzggNzQ2IDM0OC4wIDc4MS4wUTM1OCA4MTYgMzY3LjUgODQxLjVRMzc3IDg2NyAzODAgODY3UTM4OCA4NjcgMzk0IDg2NFE1MjcgODIwIDYxNy4wIDcyNi4wUTcwNyA2MzIgNzUzLjAgNTE2LjBRNzk5IDQwMCA3OTkgMjg5WiIgZmlsbD0iI0Y3RkJGQSIvPjxjaXJjbGUgY3g9IjI2MiIgY3k9IjEyOCIgcj0iNDIiIGZpbGw9IiNGRkMxNDUiLz48cGF0aCBkPSJNMjAwLjAgMTI4LjBMMTgyLjAgMTI4LjAiIHN0cm9rZT0iI0ZGQzE0NSIgc3Ryb2tlLXdpZHRoPSI5IiBzdHJva2UtbGluZWNhcD0icm91bmQiLz48cGF0aCBkPSJNMjA4LjMgOTcuMEwxOTIuNyA4OC4wIiBzdHJva2U9IiNGRkMxNDUiIHN0cm9rZS13aWR0aD0iOSIgc3Ryb2tlLWxpbmVjYXA9InJvdW5kIi8+PHBhdGggZD0iTTIzMS4wIDc0LjNMMjIyLjAgNTguNyIgc3Ryb2tlPSIjRkZDMTQ1IiBzdHJva2Utd2lkdGg9IjkiIHN0cm9rZS1saW5lY2FwPSJyb3VuZCIvPjxwYXRoIGQ9Ik0yNjIuMCA2Ni4wTDI2Mi4wIDQ4LjAiIHN0cm9rZT0iI0ZGQzE0NSIgc3Ryb2tlLXdpZHRoPSI5IiBzdHJva2UtbGluZWNhcD0icm91bmQiLz48cGF0aCBkPSJNMjkzLjAgNzQuM0wzMDIuMCA1OC43IiBzdHJva2U9IiNGRkMxNDUiIHN0cm9rZS13aWR0aD0iOSIgc3Ryb2tlLWxpbmVjYXA9InJvdW5kIi8+PHBhdGggZD0iTTMxNS43IDk3LjBMMzMxLjMgODguMCIgc3Ryb2tlPSIjRkZDMTQ1IiBzdHJva2Utd2lkdGg9IjkiIHN0cm9rZS1saW5lY2FwPSJyb3VuZCIvPjxwYXRoIGQ9Ik0zMjQuMCAxMjguMEwzNDIuMCAxMjguMCIgc3Ryb2tlPSIjRkZDMTQ1IiBzdHJva2Utd2lkdGg9IjkiIHN0cm9rZS1saW5lY2FwPSJyb3VuZCIvPjwvZz48L3N2Zz4=';

    /** Search inside a list, insert a placeholder in the field above, show only the inputs of the chosen option. */
    private const FORM_SCRIPT = <<<'JS'
(function () {
  function fold(s) { return s.normalize('NFD').replace(/[\u0640\u064b-\u065f\u0670]/g, '').replace(/[\u0622\u0623\u0625\u0671]/g, '\u0627').replace(/\u0629/g, '\u0647').replace(/\u0649/g, '\u064a').toLowerCase().trim(); }
  document.querySelectorAll('.picker').forEach(function (box) {
    var q = box.querySelector('[data-filter]'), rows = box.querySelectorAll('[data-row]');
    q.addEventListener('input', function () {
      var want = fold(q.value);
      rows.forEach(function (r) { r.hidden = fold(r.textContent).indexOf(want) < 0; });
    });
    q.addEventListener('keydown', function (e) { if (e.key === 'Enter') e.preventDefault(); });
  });
  document.querySelectorAll('[data-insert]').forEach(function (b) {
    b.addEventListener('click', function () {
      var f = b.closest('.inserts').previousElementSibling.querySelector('textarea,input');
      f.setRangeText(b.dataset.insert, f.selectionStart, f.selectionEnd, 'end'); f.focus();
    });
  });
  document.querySelectorAll('[data-switch]').forEach(function (s) {
    var parts = s.closest('.rowcard').querySelectorAll('[data-when]');
    function show() { parts.forEach(function (p) { p.hidden = p.dataset.when !== s.value; }); }
    s.addEventListener('change', show); show();
  });

  // ---- the order of the sections
  document.querySelectorAll('[data-orderrow]').forEach(function (row) {
    row.querySelector('[data-up]').addEventListener('click', function () { var p = row.previousElementSibling; if (p && p.matches('[data-orderrow]')) row.parentNode.insertBefore(row, p); });
    row.querySelector('[data-down]').addEventListener('click', function () { var n = row.nextElementSibling; if (n && n.matches('[data-orderrow]')) row.parentNode.insertBefore(n, row); });
  });

  // ---- «مختصر» and «كامل»
  document.querySelectorAll('[data-formswitch]').forEach(function (box) {
    box.querySelectorAll('[data-form]').forEach(function (b) {
      b.addEventListener('click', function () {
        box.querySelectorAll('[data-form]').forEach(function (x) { var on = x === b; x.classList.toggle('on', on); x.setAttribute('aria-pressed', on ? 'true' : 'false'); });
        (box.closest('.twopics') || box.parentNode).querySelectorAll('[data-formview]').forEach(function (v) { v.hidden = v.dataset.formview !== b.dataset.form; });
      });
    });
  });

  // ---- one line: the notification changes while he types
  var form = document.querySelector('[data-lineform]');
  if (!form) return;
  var letters = +form.dataset.letters, room = +form.dataset.room, heading = +form.dataset.heading;
  var phone = document.querySelector('[data-phone]'), warn = document.querySelector('[data-toolong]'), ayah = form.querySelector('[data-ayah]');
  var dirty = false;
  function digits(n) { return String(n).replace(/[0-9]/g, function (d) { return '\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669'[d]; }); }
  function rows(t) {
    return t.split('\n').reduce(function (n, l) {
      var c = Array.from(l.replace(/[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]/g, '').trim()).length;
      return n + Math.max(1, Math.ceil(c / letters));
    }, 0);
  }
  function val(name) { var e = form.elements[name]; return e ? e.value.trim() : ''; }
  function text() {
    if (form.dataset.type === 'name') return form.dataset.name + ' \u2014 ' + val('meaning') + '\n' + (ayah ? ayah.textContent.trim() : '');
    if (form.dataset.type === 'qawl') return '\u0642\u0627\u0644 ' + val('by') + ' \u0639\u0646 ' + val('about') + ': \u00ab' + val('quote') + '\u00bb';
    return val('text');
  }
  function draw() {
    var shown = dirty ? text() : null, sections = [].slice.call(phone.querySelectorAll('.nsec'));
    if (shown !== null) document.querySelectorAll('[data-live]').forEach(function (e) { e.textContent = shown; e.style.whiteSpace = 'pre-line'; });
    var live = phone.querySelector('[data-live]'), mine = live ? rows(shown === null ? live.innerText : shown) : 0, most = +form.dataset.most;
    var note = form.querySelector('[data-count]');
    if (note) note.textContent = '\u064a\u0623\u062e\u0630 ' + digits(mine) + ' \u0645\u0646 ' + digits(most) + ' \u0623\u0633\u0637\u0631.';
    warn.hidden = mine <= most;
    warn.textContent = '\u0627\u0644\u0633\u0637\u0631 \u0637\u0648\u064a\u0644 \u0639\u0644\u0649 \u0627\u0644\u0625\u0634\u0639\u0627\u0631. \u0627\u062e\u062a\u0635\u0631\u0647 \u062d\u062a\u0649 \u062a\u062e\u062a\u0641\u064a \u0647\u0630\u0647 \u0627\u0644\u0631\u0633\u0627\u0644\u0629.';
    function size() { return sections.reduce(function (n, s) { return n + (s.classList.contains('off') ? 0 : rows(s.querySelector('.ntext').innerText) + heading); }, 0); }
    sections.forEach(function (s) { s.classList.remove('off'); });
    for (var i = sections.length - 1; i >= 0 && size() > room; i--) {
      if (sections[i].dataset.optional && sections.filter(function (s) { return !s.classList.contains('off'); }).length > 3) sections[i].classList.add('off');
    }
    var hidden = sections.filter(function (s) { return s.classList.contains('off'); }).map(function (s) { return s.querySelector('.nlabel').textContent; });
    var room_note = document.querySelector('.roomnote');
    room_note.hidden = !hidden.length; room_note.querySelector('[data-hidden]').textContent = hidden.join('\u060c ');
  }
  form.querySelectorAll('[data-short]').forEach(function (e) {
    var left = e.parentNode.querySelector('[data-left]');
    function count() {
      var t = e.value.trim(), n = letters - Array.from((e.dataset.short + ': ' + t).replace(/[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]/g, '')).length;
      left.className = n < 0 ? 'err' : 'hint';
      left.textContent = n < 0 ? '\u0623\u0637\u0648\u0644 \u0645\u0646 \u0633\u0637\u0631 \u0648\u0627\u062d\u062f \u0628\u0640 ' + digits(-n) + '. \u0627\u062e\u062a\u0635\u0631\u0647.' : '\u0628\u0627\u0642\u064d ' + digits(n) + ' \u062d\u0631\u0641\u064b\u0627.';
      if ('shortLive' in e.dataset) document.querySelectorAll('[data-live-short]').forEach(function (x) { x.textContent = t || '\u2026'; });
    }
    e.addEventListener('input', count); count();
  });
  form.querySelectorAll('[data-live-text]').forEach(function (e) { e.addEventListener('input', function () { dirty = true; draw(); }); });
  var label = form.querySelector('[data-label]');
  if (label) label.addEventListener('change', function () { var b = phone.querySelector('.nsec.edited .nlabel'); if (b) b.textContent = label.selectedOptions[0].text; });
  function only() {
    var type = form.querySelector('[data-linetype]'), origin = form.querySelector('[data-origin]'), review = form.querySelector('[data-review]');
    if (type) form.querySelectorAll('[data-only]').forEach(function (e) { e.hidden = e.dataset.only !== type.value; });
    if (origin) {
      form.querySelectorAll('[data-from]').forEach(function (e) { e.hidden = e.dataset.from !== origin.value; });
      if (review) review.hidden = origin.value === 'own' && type.value !== 'dhikr';
    }
  }
  form.querySelectorAll('[data-linetype],[data-origin]').forEach(function (e) { e.addEventListener('change', only); });

  // ---- an ayah is chosen, never typed: the text comes from the app's own Quran text
  form.querySelectorAll('[data-ayahpick]').forEach(function (box) {
    var surah = box.querySelector('[name=surah]'), number = box.querySelector('[name=ayah]'), parts = box.querySelector('[data-parts]');
    function load() {
      parts.textContent = '';
      if (surah.value === '0' || !number.value.trim()) return;
      fetch('/admin/lines/ayah?surah=' + surah.value + '&ayah=' + encodeURIComponent(number.value.trim()), { credentials: 'same-origin' }).then(function (r) { return r.json(); }).then(function (d) {
        if (d.error) { parts.textContent = d.error; return; }
        var from = document.createElement('select'), to = document.createElement('select');
        from.name = 'from'; to.name = 'to';
        d.parts.forEach(function (p, i) { [from, to].forEach(function (s) { var o = document.createElement('option'); o.value = i; o.textContent = p; s.appendChild(o); }); });
        to.value = d.parts.length - 1;
        function put() {
          if (+to.value < +from.value) to.value = from.value;
          if (ayah) { ayah.textContent = '\ufd3f' + d.parts.slice(+from.value, +to.value + 1).join(' ') + d.end; dirty = true; draw(); }
          else preview.textContent = '\ufd3f' + d.parts.join(' ') + d.end;
        }
        var preview = document.createElement('p'); preview.className = 'ayahnow';
        if (ayah && d.parts.length > 1) {
          [['\u0645\u0646', from], ['\u0625\u0644\u0649', to]].forEach(function (x) { var l = document.createElement('label'); l.textContent = x[0]; l.appendChild(x[1]); parts.appendChild(l); });
          from.addEventListener('change', put); to.addEventListener('change', put);
        } else if (!ayah) { parts.appendChild(preview); }
        put();
      });
    }
    surah.addEventListener('change', load); number.addEventListener('change', load);
  });
  draw();
})();

JS;

    public function __construct(ContentService $content, Auth $auth, MediaService $media, Env $env, ContentLifecycle $lifecycle, ?UploadService $uploads = null, ?Editorial $editorial = null, ?LineBook $lines = null, ?AppReleases $releases = null, ?QuranTexts $quran = null,
        ?TextBook $texts = null, ?Approvals $approvals = null, ?TextEditor $textEditor = null)
    {
        if ($texts !== null && $approvals !== null && $textEditor !== null && $lines !== null) {
            $this->reader = new ReaderDashboard($texts, $approvals, $textEditor, $lines, $auth, $lifecycle->pdo(),
                function (): string { return $this->csrf(); },
                function (): string { return $this->nonce; },
                function (): array { return [$this->videoUploader(), $this->uploads === null ? '' : $this->uploaderScript()]; });
        }
        if ($quran !== null) {
            $this->quranPage = new QuranDashboard($quran,
                function (string $title, string $body, int $status = 200): Response { return $this->page($title, $body, $status, true, false); },
                function (): string { return $this->csrf(); });
        }
        if ($releases !== null) {
            $this->appPage = new AppDashboard($releases,
                function (string $title, string $body, int $status = 200): Response { return $this->page($title, $body, $status, true, false); },
                function (): string { return $this->csrf(); });
        }
        if ($editorial !== null && $lines !== null) {
            $this->lines = new LineDashboard($lines, $editorial, $content, $auth,
                function (string $title, string $body, int $status = 200): Response { return $this->page($title, $body, $status, true, false); },
                function (): string { return $this->csrf(); });
        }
        if ($editorial !== null) {
            $this->editorial = new EditorialDashboard($editorial, $content, $auth, $lifecycle->pdo(),
                function (string $title, string $body, int $status = 200): Response { return $this->page($title, $body, $status, true, false); },
                function (): string { return $this->csrf(); },
                function (): string { return ($this->appPage === null ? '' : $this->appPage->card()) . ($this->quranPage === null ? '' : $this->quranPage->card()); });
        }
        $this->life = $lifecycle;
        $this->uploads = $uploads;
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
            return Response::html(403, 'افتح اللوحة من الرابط الآمن الذي يبدأ بـ https.');
        }
        $this->auth->startSession($req);
        $path = rtrim($req->path, '/');
        $path = $path === '' ? '/admin' : $path;
        $this->nonce = base64_encode(random_bytes(16));
        $asset = $req->method === 'GET' ? ReaderDashboard::asset($req, $path) : null;
        if ($asset !== null) {
            return $asset;
        }
        $csp = "default-src 'none'; font-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; media-src 'self'; connect-src 'self'; "
            . "script-src 'nonce-" . $this->nonce . "'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'";

        try {
            if ($path === '/admin/login') {
                $r = $this->login($req);
            } else {
                $editor = $this->auth->editor();
                if ($editor === null) {
                    return Response::redirect('/admin/login');
                }
                if ($req->method === 'POST' && !$this->auth->verifyCsrf((string) ($req->post['_csrf'] ?? ''))) {
                    return $this->page('خطأ', '<p class="err">انتهت مدة الدخول أو فُتحت الصفحة منذ وقت طويل. لم يُحفظ شيء. حدّث الصفحة وحاول مرة أخرى.</p>', 403);
                }
                $r = $this->auth->mayOpen($path) ? $this->route($req, $path, (int) $editor['id']) : $this->forbidden();
            }
        } catch (ValidationError $e) {
            $r = $this->page('تعذّر الحفظ', '<p class="err">' . self::h($e->getMessage()) . '</p><p class="sub">لم يُحفظ شيء. ارجع بزر الرجوع في المتصفح لتكمل من حيث توقفت.</p><p><a class="btn ghost" href="/admin/start">البداية</a></p>', 422);
        } catch (\Throwable $e) {
            error_log('dashboard error: ' . get_class($e) . ' ' . $e->getMessage());
            $r = $this->page('خطأ', '<p class="err">تعذّر إكمال الطلب. حاول مرة أخرى بعد دقيقة. إن تكرّر ذلك فأخبر المطوّر بما كنت تفعله.</p>', 500);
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
                return Response::redirect('/admin/start');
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
        if ($this->reader !== null) {
            // The dashboard begins with the simple pages. The list of posts that stood here is at /admin/posts, and an old address
            // with a choice in it, such as /admin?status=DRAFT, still opens it.
            if ($path === '/admin' && $req->method === 'GET' && !$req->query) {
                return Response::redirect('/admin/start');
            }
            $r = $this->reader->route($req, $path, $uid);
            if ($r !== null) {
                return $r;
            }
        }
        if ($this->uploads !== null && preg_match('#^/admin/uploads(?:/([0-9a-f-]{36})(/complete)?)?$#', $path, $m)) {
            return $this->uploadRoute($req, $uid, $m[1] ?? '', !empty($m[2]));
        }
        if ($this->lines !== null) {
            $r = $this->lines->route($req, $path, $uid);
            if ($r !== null) {
                return $r;
            }
        }
        if ($this->appPage !== null && ($path === '/admin/app' || strpos($path, '/admin/app/') === 0)) {
            return $this->auth->can('admin') ? $this->appPage->route($req, $path) : $this->forbidden();
        }
        if ($this->quranPage !== null && $path === '/admin/quran') {
            return $this->auth->can('admin') ? $this->quranPage->route($req, $path) : $this->forbidden();
        }
        if (preg_match('#^/admin/(slots|bulk|tasks)$#', $path, $m)) {
            return $this->auth->can('admin') ? $this->libraryPage($m[1], $req, $uid) : $this->forbidden();
        }
        if (($path === '/admin' || $path === '/admin/posts') && $req->method === 'GET') {
            return $this->auth->can('editor') ? $this->postsHome($req) : $this->forbidden();
        }
        if ($this->editorial !== null) {
            $r = $this->editorial->route($req, $path, $uid);
            if ($r !== null) {
                return $r;
            }
        }
        if ($path === '/admin/topics' && $req->method === 'GET') {
            return $this->home($req);
        }
        if ($path === '/admin/logout' && $req->method === 'POST') {
            $this->auth->logout();
            return Response::redirect('/admin/login');
        }
        if ($path === '/admin/topics/new') {
            return $this->topicForm(null, !empty($req->query['first']));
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
            // The topic is an optional internal grouping: preselected when coming from a topic page,
            // otherwise the first topic, changeable in the editor.
            $topic = (string) ($req->query['topic'] ?? '');
            if ($topic === '' || $this->content->topicRow($topic) === null) {
                $topics = array_values(array_filter($this->content->topics(), function ($t) { return $t['topic_id'] !== ContentService::RAMADAN_TOPIC; }));
                if (!$topics) {
                    return Response::redirect('/admin/topics/new?first=1');
                }
                $topic = (string) $topics[0]['topic_id'];
            }
            return $this->postForm(null, $topic);
        }
        if ($path === '/admin/posts' && $req->method === 'POST') {
            $video = $this->uploadedVideo($req, $uid);
            $in = $this->content->simplePostInput($this->chosenTopic($req, $uid, ''), $req->post, null, $video, false);
            $id = $this->content->createPost($in, $uid);
            if (($req->post['action'] ?? '') === 'publish') {
                $this->life->publishPost($id, $uid, 'نشر', false);
            }
            return Response::redirect('/admin/posts/' . $id . '?saved=' . (($req->post['action'] ?? '') === 'publish' ? 'published' : 'draft'));
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})/attachments$#', $path, $m) && $req->method === 'POST') {
            if (!isset($req->files['file']) || !is_array($req->files['file'])) {
                throw new ValidationError('اختر صورة أو ملفًا صوتيًا.');
            }
            $mediaId = $this->media->upload($req->files['file'], $uid);
            $this->content->addAttachment($m[1], $mediaId, $req->post, $uid);
            return Response::redirect('/admin/posts/' . $m[1] . '?saved=attachment#attachments');
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})/attachments/([0-9a-f-]{36})/(save|up|down|primary|remove)$#', $path, $m) && $req->method === 'POST') {
            switch ($m[3]) {
                case 'save':
                    $this->content->updateAttachment($m[1], $m[2], $req->post, $uid);
                    break;
                case 'up':
                case 'down':
                    $this->content->moveAttachment($m[1], $m[2], $m[3] === 'up' ? -1 : 1, $uid);
                    break;
                case 'primary':
                    $this->content->setPrimaryAttachment($m[1], $m[2], $uid);
                    break;
                default:
                    if (empty($req->post['confirm'])) {
                        throw new ValidationError('أكّد إزالة المرفق أولًا.');
                    }
                    $this->content->removeAttachment($m[1], $m[2], $uid);
            }
            return Response::redirect('/admin/posts/' . $m[1] . '?saved=attachment#attachments');
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})$#', $path, $m)) {
            $row = $this->content->postRow($m[1]);
            if ($row === null) {
                return $this->page('غير موجود', '<p>المنشور غير موجود.</p>', 404);
            }
            if ($req->method === 'POST') {
                $video = $this->uploadedVideo($req, $uid);
                $now = $this->merged($row);
                $now['topic_id'] = $this->chosenTopic($req, $uid, (string) $now['topic_id']);
                $in = $this->content->simplePostInput('', $req->post, $now, $video, !empty($req->post['remove_video']));
                $this->content->saveDraft($m[1], $in, $uid);
                $action = (string) ($req->post['action'] ?? '');
                // publish = a silent edit (users already notified keep the post as seen);
                // publish_notify = edit AND send it to users again as a distinct repost event.
                $notify = $action === 'publish_notify' && (int) $row['post_revision'] > 0;
                if ($action === 'publish' || $action === 'publish_notify') {
                    $this->life->publishPost($m[1], $uid, $notify ? 'تعديل مع تنبيه' : 'تعديل', $notify);
                    return Response::redirect('/admin/posts/' . $m[1] . '?saved=' . ($notify ? 'notified' : 'published'));
                }
                return Response::redirect('/admin/posts/' . $m[1] . '?saved=draft');
            }
            return $this->postForm($row, '', (string) ($req->query['saved'] ?? ''));
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})/preview$#', $path, $m)) {
            return $this->preview($this->content->postRow($m[1]));
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})/(publish|archive|repost|schedule|unschedule|unpublish|restore)$#', $path, $m) && $req->method === 'POST') {
            switch ($m[2]) {
                case 'publish':
                    $this->life->publishPost($m[1], $uid, (string) ($req->post['summary'] ?? ''), !empty($req->post['notify']));
                    break;
                case 'unpublish':
                    $this->life->unpublishPost($m[1], $uid);
                    break;
                case 'restore':
                    $this->life->restorePost($m[1], $uid, (string) ($req->post['topic_id'] ?? ''));
                    break;
                case 'archive':
                    $this->content->archivePost($m[1], $uid);
                    break;
                case 'repost':
                    // Sends the post again exactly as it is: no edit, no new revision, a new delivery event.
                    $this->content->repost($m[1], $uid);
                    return ($req->post['back'] ?? '') === 'list'
                        ? Response::redirect('/admin/posts?reposted=1')
                        : Response::redirect('/admin/posts/' . $m[1] . '?saved=reposted');
                case 'unschedule':
                    $this->life->cancelSchedules($m[1]);
                    return Response::redirect('/admin/posts/' . $m[1] . '?saved=unscheduled');
                default:
                    // The field is a Cairo wall clock. The admin API keeps reading a bare time as UTC.
                    $at = CairoTime::toUtc((string) ($req->post['publish_at'] ?? ''), 'وقت النشر');
                    if ($at === null) {
                        throw new ValidationError('اختر اليوم والساعة اللذين يُنشر فيهما المنشور.');
                    }
                    $this->content->transaction(function () use ($m, $at, $req, $uid): void {
                        $this->life->cancelSchedules($m[1]); // one time per post: a new choice replaces the old one
                        $this->content->schedule($m[1], $at, !empty($req->post['notify']), $uid);
                    });
                    return Response::redirect('/admin/posts/' . $m[1] . '?saved=scheduled');
            }
            return Response::redirect('/admin/posts/' . $m[1]);
        }
        $r = $this->lifecycleRoute($req, $path, $uid);
        if ($r !== null) {
            return $r;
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
            return $this->mediaPage((string) ($req->query['done'] ?? ''));
        }
        if ($path === '/admin/audit') {
            return $this->auth->can('admin') ? $this->auditPage() : $this->forbidden();
        }
        return $this->page('غير موجود', '<p>الصفحة غير موجودة.</p>', 404);
    }

    /**
     * Unpublish/archive/restore/permanent delete, media removal and the history views. Destructive
     * actions use a separate confirmation page (the dashboard runs without scripts): GET shows exactly
     * what will be affected, POST performs it only with the explicit confirmation field.
     */
    private function lifecycleRoute(Request $req, string $path, int $uid): ?Response
    {
        $m = [];
        $ack = !empty($req->post['understand']);
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})/delete$#', $path, $m)) {
            $row = $this->content->postRow($m[1]);
            if ($row === null) {
                return $this->page('غير موجود', '<p>المنشور غير موجود أو حُذف.</p>', 404);
            }
            if ($req->method === 'POST') {
                if (!$ack) {
                    throw new ValidationError('أكّد أنك تريد الحذف النهائي.');
                }
                $topic = (string) $row['topic_id'];
                $this->life->deletePost($m[1], $uid);
                return Response::redirect($this->content->topicRow($topic) ? '/admin/topics/' . $topic . '?deleted=1' : '/admin/archived?deleted=1');
            }
            return $this->confirmPostDelete($row);
        }
        if (preg_match('#^/admin/posts/([0-9a-f-]{36})/history$#', $path, $m) && $req->method === 'GET') {
            return $this->historyPage($m[1]);
        }
        if (preg_match('#^/admin/topics/([a-z0-9_]{2,64})/restore$#', $path, $m) && $req->method === 'POST') {
            $this->content->publishTopic($m[1], null, $uid);
            return Response::redirect('/admin/topics/' . $m[1] . '/edit');
        }
        if (preg_match('#^/admin/topics/([a-z0-9_]{2,64})/delete$#', $path, $m)) {
            $topic = $this->content->topicRow($m[1]);
            if ($topic === null) {
                return $this->page('غير موجود', '<p>الموضوع غير موجود أو حُذف.</p>', 404);
            }
            if ($req->method === 'POST') {
                if (!$ack) {
                    throw new ValidationError('أكّد أنك تريد حذف الموضوع نهائيًا.');
                }
                $this->life->deleteTopic($m[1], (string) ($req->post['posts'] ?? ''), $uid);
                return Response::redirect('/admin/posts?deleted=1');
            }
            return $this->confirmTopicDelete($topic);
        }
        if (preg_match('#^/admin/media/([0-9a-f-]{36})/delete$#', $path, $m)) {
            $media = $this->content->mediaRow($m[1]);
            if ($media === null) {
                return $this->page('غير موجود', '<p>الملف غير موجود.</p>', 404);
            }
            if ($req->method === 'POST') {
                if (!$ack) {
                    throw new ValidationError('أكّد أنك تريد حذف الملف نهائيًا.');
                }
                $this->life->deleteMedia($m[1], $uid);
                return Response::redirect('/admin/media?done=deleted');
            }
            $used = $this->life->mediaUsage($m[1]);
            if ($used) {
                $list = '';
                foreach ($used as $u) {
                    $list .= '<li><a href="/admin/posts/' . self::h($u['post_id']) . '">' . self::h($u['title']) . '</a></li>';
                }
                return $this->page('لا يمكن الحذف', '<div class="card"><p>هذا الملف مستخدم في:</p><ul>' . $list . '</ul><p>أزل الفيديو من المنشور أولًا ثم انشره.</p></div>');
            }
            return $this->page('حذف ملف نهائيًا', '<div class="card danger-card"><p>سيُحذف الملف <b>' . self::h($media['original_name']) . '</b> من الخادم نهائيًا '
                . '(ومعه صورة الغلاف والملف الأصلي إن وُجدا). لا يستخدمه أي منشور.</p>'
                . $this->confirmForm('/admin/media/' . self::h($m[1]) . '/delete', 'حذف الملف نهائيًا', '/admin/media') . '</div>');
        }
        if ($path === '/admin/archived' && $req->method === 'GET') {
            return $this->archivedPage((string) ($req->query['deleted'] ?? ''));
        }
        if ($path === '/admin/deleted' && $req->method === 'GET') {
            return $this->auth->can('admin') ? $this->deletedPage() : $this->forbidden();
        }
        return null;
    }

    private function forbidden(): Response
    {
        return $this->page('غير مسموح', '<p>هذه الصفحة للمدير فقط.</p>', 403);
    }

    private function confirmForm(string $action, string $label, string $cancel, string $extra = ''): string
    {
        return '<form method="post" action="' . $action . '">' . $this->csrf() . $extra
            . '<label class="check"><input type="checkbox" name="understand" value="1" required> أفهم أن هذا الإجراء نهائي ولا يمكن التراجع عنه.</label>'
            . '<div class="actions"><button class="dangerfill">' . self::h($label) . '</button><a class="btn ghost" href="' . self::h($cancel) . '">إلغاء</a></div></form>';
    }

    /** @param array<string,mixed> $p */
    private function postActions(array $p): string
    {
        $id = self::h($p['post_id']);
        $status = (string) $p['status'];
        $post = function (string $action, string $label, string $class = 'secondary') use ($id): string {
            return '<form method="post" action="/admin/posts/' . $id . '/' . $action . '">' . $this->csrf() . '<button class="' . $class . '">' . $label . '</button></form>';
        };
        $pending = $this->life->publicationHistory((string) $p['post_id'])['pendingSchedules'];
        $out = '<div class="card"><p>الحالة: <span class="pill ' . self::h(strtolower($status)) . '">' . self::h($this->statusAr($status)) . '</span></p>'
            . ($pending ? '<p class="note">موعد النشر: ' . self::h(CairoTime::show($pending[0]['publish_at'])) . '</p>' : '')
            . '<div class="actbar"><a class="btn ghost" href="/admin/posts/' . $id . '/preview">معاينة</a>'
            . ($status === 'ARCHIVED' ? $post('restore', (int) $p['post_revision'] > 0 ? 'استعادة ونشر' : 'استعادة كمسودة') : $post('archive', 'إخفاء (أرشفة)'))
            . '</div><small class="hint">الأرشفة تخفي المنشور من التطبيق خلال ربع ساعة تقريبًا، ويمكنك إعادته في أي وقت.</small></div>'
            . '<details class="card"><summary>خيارات أخرى</summary>';
        if ($status !== 'ARCHIVED') {
            $out .= '<form method="post" action="/admin/posts/' . $id . '/schedule">' . $this->csrf()
                . '<label>انشره وحده في موعد (بتوقيت القاهرة)<input type="datetime-local" name="publish_at" required></label>'
                . '<label class="check"><input type="checkbox" name="notify" value="1"> أرسل إشعارًا إن كان منشورًا من قبل</label>'
                . '<button class="secondary">احفظ الموعد</button></form>'
                . ($pending ? $post('unschedule', 'إلغاء الموعد') : '');
        }
        return $out . '<div class="actbar">'
            . ($status === 'PUBLISHED' ? $post('repost', 'إعادة إرسال الإشعار الآن') . $post('unpublish', 'إلغاء النشر (يعود مسودة)') : '')
            . '<a class="btn ghost" href="/admin/posts/' . $id . '/history">سجل النشر</a>'
            . '<a class="btn dangerlink" href="/admin/posts/' . $id . '/delete">حذف…</a></div>'
            . '<small class="hint">الحذف نهائي ولا يمكن الرجوع فيه، وستظهر لك صفحة تأكيد قبله.</small></details>';
    }

    /** @param array<string,mixed> $row */
    private function confirmPostDelete(array $row): Response
    {
        $topic = $this->content->topicRow((string) $row['topic_id']);
        $v = $this->merged($row);
        $snippet = mb_substr(preg_replace('/\s+/u', ' ', (string) $v['body']), 0, 200, 'UTF-8');
        $hasVideo = !empty($row['video_media_id']) || !empty($v['video_media_id']);
        $body = '<div class="card danger-card"><p>سيُحذف هذا المنشور نهائيًا:</p>'
            . '<blockquote><b>' . self::h($v['title']) . '</b><br><span class="sub">' . self::h($snippet) . '</span></blockquote>'
            . '<ul><li>الموضوع: ' . self::h($topic ? $topic['title'] : 'موضوع محذوف') . '</li>'
            . '<li>الحالة: ' . self::h($this->statusAr((string) $row['status'])) . '</li>'
            . ($hasVideo ? '<li>الفيديو المرفق يُحذف من الخادم إن لم يستخدمه منشور آخر.</li>' : '')
            . '<li>يختفي من التطبيق خلال ربع ساعة تقريبًا، ولا يعود بعد ذلك.</li>'
            . '<li>يبقى سجل مختصر بالحذف (العنوان والتاريخ ومن حذفه) دون نص المنشور.</li></ul>'
            . '<p class="sub">إن أردت إخفاءه مع إمكانية استعادته لاحقًا فاستخدم «أرشفة» بدلًا من الحذف.</p>'
            . $this->confirmForm('/admin/posts/' . self::h($row['post_id']) . '/delete', 'حذف المنشور نهائيًا', '/admin/posts/' . self::h($row['post_id']))
            . '</div>';
        return $this->page('حذف منشور نهائيًا', $body);
    }

    /** @param array<string,mixed> $topic */
    private function confirmTopicDelete(array $topic): Response
    {
        $i = $this->life->topicImpact((string) $topic['topic_id']);
        $choice = $i['posts'] === 0 ? '<input type="hidden" name="posts" value="archive">'
            : '<fieldset class="choice"><legend>ماذا يحدث لمنشورات الموضوع (' . $i['posts'] . ')؟ اختيار إلزامي:</legend>'
            . '<label class="check"><input type="radio" name="posts" value="archive" required> أرشفتها (تبقى محفوظة ويمكن استعادتها في موضوع آخر)</label>'
            . '<label class="check"><input type="radio" name="posts" value="delete" required> حذفها نهائيًا مع الموضوع</label></fieldset>';
        $body = '<div class="card danger-card"><p>سيُحذف الموضوع <b>' . self::h($topic['title']) . '</b> نهائيًا.</p>'
            . '<ul><li>المنشورات: ' . $i['posts'] . ' (منشورة ' . $i['published'] . '، مسودات ' . $i['drafts'] . '، مؤرشفة ' . $i['archived'] . ')</li>'
            . '<li>الصور والفيديو المرتبطة: ' . $i['media'] . ' (لا يُحذف منها إلا ما لا يستخدمه منشور آخر، وفقط عند اختيار حذف المنشورات)</li></ul>'
            . $this->confirmForm('/admin/topics/' . self::h($topic['topic_id']) . '/delete', 'حذف الموضوع نهائيًا', '/admin/topics/' . self::h($topic['topic_id']) . '/edit', $choice)
            . '</div>';
        return $this->page('حذف موضوع نهائيًا', $body);
    }

    private function historyPage(string $postId): Response
    {
        $h = $this->life->publicationHistory($postId);
        $row = $h['row'];
        $topic = $this->content->topicRow((string) $row['topic_id']);
        $f = '<p class="crumbs"><a href="/admin/posts/' . self::h($postId) . '">' . self::h($row['title']) . '</a> ‹ سجل النشر</p>'
            . '<div class="card"><ul>'
            . '<li>الموضوع: ' . self::h($topic ? $topic['title'] : 'موضوع محذوف') . '</li>'
            . '<li>الحالة: ' . self::h($this->statusAr((string) $row['status'])) . '</li>'
            . '<li>أول نشر: ' . self::h(CairoTime::show($row['published_at'])) . '</li>'
            . '<li>الموعد القادم: ' . ($h['pendingSchedules'] ? self::h(CairoTime::show($h['pendingSchedules'][0]['publish_at'])) : 'لا يوجد') . '</li></ul>'
            . '<p class="hint">لا نعرف من قرأ المنشور ولا كم هاتفًا وصله؛ التطبيق لا يرسل هذه المعلومات.</p></div>'
            . '<h3>مرات النشر والتعديل</h3><div class="table-wrap"><table><tr><th>الوقت</th><th>ماذا تم؟</th><th>أُرسل إشعار؟</th></tr>';
        foreach ($h['revisions'] as $r) {
            $f .= '<tr><td>' . self::h(CairoTime::show($r['created_at'])) . '</td><td>' . self::h(preg_match('/\\p{Arabic}/u', (string) $r['change_summary']) ? $r['change_summary'] : 'نشر') . '</td><td>' . ((int) $r['notify_users'] ? 'نعم' : 'لا') . '</td></tr>';
        }
        $f .= '</table></div><h3>إعادة إرسال الإشعار</h3>';
        if (!$h['reposts']) {
            return $this->page('سجل النشر', $f . '<p class="sub">لم يُعد إرساله من قبل.</p>');
        }
        $f .= '<div class="table-wrap"><table><tr><th>الوقت</th><th>السبب</th></tr>';
        foreach ($h['reposts'] as $r) {
            $f .= '<tr><td>' . self::h(CairoTime::show($r['created_at'])) . '</td><td>' . ($r['reason'] === 'update' ? 'تعديل مع تنبيه الناس' : 'إعادة إرسال') . '</td></tr>';
        }
        return $this->page('سجل النشر', $f . '</table></div>');
    }

    private function archivedPage(string $deleted): Response
    {
        $f = ($deleted !== '' ? '<p class="ok">تم الحذف النهائي.</p>' : '')
            . '<p class="sub">هذا المحتوى لا يظهر للناس، وهو محفوظ كاملًا. «استعادة» تعيده.</p><h3>المواضيع المؤرشفة</h3>';
        $topics = array_filter($this->content->topics(), function ($t) { return $t['status'] === 'ARCHIVED'; });
        $f .= $topics ? '<ul class="posts">' : '<p class="sub">لا توجد مواضيع مؤرشفة.</p>';
        foreach ($topics as $t) {
            $f .= '<li><a href="/admin/topics/' . self::h($t['topic_id']) . '/edit"><div class="ptitle">' . self::h($t['title']) . '</div></a><div class="pmeta">'
                . '<form method="post" action="/admin/topics/' . self::h($t['topic_id']) . '/restore" class="rowform">' . $this->csrf() . '<button class="mini">استعادة</button></form>'
                . '<a class="mini danger" href="/admin/topics/' . self::h($t['topic_id']) . '/delete">حذف</a></div></li>';
        }
        $f .= ($topics ? '</ul>' : '') . '<h3>المنشورات المؤرشفة</h3>';
        $posts = $this->life->archivedPosts();
        $f .= $posts ? '<ul class="posts">' : '<p class="sub">لا توجد منشورات مؤرشفة.</p>';
        foreach ($posts as $p) {
            $id = self::h($p['post_id']);
            $orphan = $p['topic_title'] === null;
            $f .= '<li><a href="/admin/posts/' . $id . '"><div class="ptitle">' . self::h($p['title']) . '</div><div class="psnip">'
                . ($orphan ? 'موضوعه محذوف' : self::h($p['topic_title'])) . '</div></a><div class="pmeta">'
                . '<form method="post" action="/admin/posts/' . $id . '/restore" class="rowform">' . $this->csrf()
                . ($orphan ? $this->topicSelect('topic_id', '', false) : '') . '<button class="mini">استعادة</button></form>'
                . '<a class="mini danger" href="/admin/posts/' . $id . '/delete">حذف</a></div></li>';
        }
        return $this->page('المؤرشف', $f . ($posts ? '</ul>' : ''));
    }

    private function deletedPage(): Response
    {
        $types = ['post' => 'منشور', 'topic' => 'موضوع', 'media' => 'ملف'];
        $f = '<p class="sub">كل ما حُذف نهائيًا. لا يمكن استعادته، ولا نحتفظ بنصه.</p>'
            . '<div class="table-wrap"><table><tr><th>الوقت</th><th>النوع</th><th>العنوان</th><th>من حذفه؟</th></tr>';
        foreach ($this->life->deletionRecords() as $d) {
            $f .= '<tr><td>' . self::h(CairoTime::show($d['deleted_at'])) . '</td><td>' . self::h($types[$d['entity_type']] ?? $d['entity_type']) . '</td><td>' . self::h($d['title'])
                . '</td><td>' . self::h($d['display_name'] ?? 'النظام') . '</td></tr>';
        }
        return $this->page('المحذوف نهائيًا', $f . '</table></div>');
    }

    // ---- pages ----------------------------------------------------------------------------------

    /**
     * The main screen: every post in one list (all topics), with status tabs, search and pagination,
     * and the actions visible on each row. Topics stay an internal grouping («المواضيع»).
     */
    private function postsHome(Request $req): Response
    {
        $status = (string) ($req->query['status'] ?? '');
        if (!in_array($status, ['', 'PUBLISHED', 'DRAFT', 'ARCHIVED'], true)) {
            $status = '';
        }
        $q = trim((string) ($req->query['q'] ?? ''));
        $page = max(1, (int) ($req->query['page'] ?? 1));
        $per = 25;
        $rows = $this->content->posts(null, $status === '' ? null : $status);
        if ($q !== '') {
            $rows = array_values(array_filter($rows, function ($p) use ($q) {
                return mb_stripos((string) $p['title'] . ' ' . (string) $p['body'], $q, 0, 'UTF-8') !== false;
            }));
        }
        $total = count($rows);
        $pages = max(1, (int) ceil($total / $per));
        $page = min($page, $pages);
        $rows = array_slice($rows, ($page - 1) * $per, $per);
        $titles = $this->topicTitles();
        $qs = function (array $over) use ($status, $q, $page): string {
            $p = array_merge(['status' => $status, 'q' => $q, 'page' => $page], $over);
            return '/admin/posts?' . http_build_query(array_filter($p, function ($v) { return $v !== '' && $v !== 1; }));
        };
        $out = (!empty($req->query['deleted']) ? '<p class="ok">تم الحذف النهائي.</p>' : '')
            . (!empty($req->query['reposted']) ? '<p class="ok">تمت إعادة الإرسال. سيظهر الإشعار على الهواتف المتصلة بالإنترنت خلال ربع ساعة تقريبًا.</p>' : '')
            . '<div class="pagehead"><div><h2>المنشورات</h2><p class="sub">اضغط على أي منشور لتعديله.</p></div>'
            . '<a class="btn" href="/admin/posts/new">منشور جديد</a></div>'
            . '<div class="toolbar"><div class="tabs">';
        foreach (['' => 'الكل', 'PUBLISHED' => 'منشور', 'DRAFT' => 'مسودة', 'ARCHIVED' => 'مؤرشف'] as $k => $label) {
            $out .= '<a class="tab' . ($k === $status ? ' on' : '') . '" href="' . self::h($qs(['status' => $k, 'page' => 1])) . '">' . $label . '</a>';
        }
        $out .= '</div><form method="get" class="search"><input type="hidden" name="status" value="' . self::h($status) . '">'
            . '<input type="search" name="q" value="' . self::h($q) . '" placeholder="ابحث في العناوين والنصوص" aria-label="بحث"></form></div>';
        if (!$rows) {
            $out .= '<div class="empty"><p>' . ($q !== '' ? 'لا نتائج مطابقة.' : 'لا توجد منشورات هنا بعد.') . '</p>'
                . '<a class="btn" href="/admin/posts/new">أضف منشورًا</a></div>';
            return $this->page('المنشورات', $out, 200, true, false);
        }
        $out .= '<ul class="posts">';
        foreach ($rows as $p) {
            $id = self::h($p['post_id']);
            $snippet = mb_substr(preg_replace('/\s+/u', ' ', (string) $p['body']), 0, 120, 'UTF-8');
            $out .= '<li><a href="/admin/posts/' . $id . '"><div class="ptitle">' . self::h($p['title'])
                . ($p['video_media_id'] ? ' <span class="pill video">فيديو</span>' : '') . '</div>'
                . '<div class="psnip">' . self::h($titles[(string) $p['topic_id']] ?? 'بدون موضوع') . ' · ' . self::h($snippet) . '</div></a>'
                . '<div class="pmeta"><span class="pill ' . self::h(strtolower((string) $p['status'])) . '">' . self::h($this->statusAr((string) $p['status'])) . '</span>'
                . ($p['draft_payload'] ? '<span class="pill draft">تعديل غير منشور</span>' : '')
                . '<time title="آخر تعديل">' . self::h(CairoTime::show($p['updated_at'])) . '</time>'
                . '<a class="mini" href="/admin/posts/' . $id . '">تحرير</a>'
                . ((string) $p['status'] === 'ARCHIVED'
                    ? '<form method="post" action="/admin/posts/' . $id . '/restore" class="rowform">' . $this->csrf() . '<button class="mini">استعادة</button></form>'
                    : '<form method="post" action="/admin/posts/' . $id . '/archive" class="rowform">' . $this->csrf() . '<button class="mini">إخفاء (أرشفة)</button></form>')
                . '<details class="rowmore"><summary>خيارات أخرى</summary>'
                . ((string) $p['status'] === 'PUBLISHED'
                    ? '<form method="post" action="/admin/posts/' . $id . '/repost" class="rowform">' . $this->csrf()
                        . '<input type="hidden" name="back" value="list"><button class="mini" title="يصل الإشعار مرة أخرى بالنص نفسه">إعادة إرسال الإشعار الآن</button></form>'
                    : '')
                . '<a class="mini danger" href="/admin/posts/' . $id . '/delete">حذف</a></details></div></li>';
        }
        $out .= '</ul>';
        if ($pages > 1) {
            $out .= '<nav class="pager" aria-label="الصفحات">';
            if ($page > 1) {
                $out .= '<a class="tab" href="' . self::h($qs(['page' => $page - 1])) . '">السابق</a>';
            }
            $out .= '<span class="sub">صفحة ' . $page . ' من ' . $pages . ' · ' . $total . ' منشور</span>';
            if ($page < $pages) {
                $out .= '<a class="tab" href="' . self::h($qs(['page' => $page + 1])) . '">التالي</a>';
            }
            $out .= '</nav>';
        }
        return $this->page('المنشورات', $out, 200, true, false);
    }

    private function home(Request $req): Response
    {
        $counts = [];
        foreach ($this->content->posts(null, null) as $p) {
            $tid = (string) $p['topic_id'];
            $counts[$tid] = $counts[$tid] ?? ['PUBLISHED' => 0, 'DRAFT' => 0, 'ARCHIVED' => 0];
            $counts[$tid][(string) $p['status']] = ($counts[$tid][(string) $p['status']] ?? 0) + 1;
        }
        $out = (!empty($req->query['deleted']) ? '<p class="ok">حُذف الموضوع نهائيًا.</p>' : '') . '<div class="pagehead"><div><h2>المواضيع</h2><p class="sub">اختر موضوعًا لعرض منشوراته أو إضافة منشور جديد فيه.</p></div>'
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
        return $this->page('المواضيع', $out, 200, true, false);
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
        $out = (!empty($req->query['deleted']) ? '<p class="ok">حُذف المنشور نهائيًا.</p>' : '') . '<p class="crumbs"><a href="/admin/topics">المواضيع</a> ‹ ' . self::h($topic['title']) . '</p>'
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
                . '<time>' . self::h(CairoTime::show($p['updated_at'])) . '</time>'
                . '<a class="mini" href="/admin/posts/' . self::h($p['post_id']) . '">تحرير</a>'
                . ((string) $p['status'] === 'ARCHIVED'
                    ? '<form method="post" action="/admin/posts/' . self::h($p['post_id']) . '/restore" class="rowform">' . $this->csrf() . '<button class="mini">استعادة</button></form>'
                    : '<form method="post" action="/admin/posts/' . self::h($p['post_id']) . '/archive" class="rowform">' . $this->csrf() . '<button class="mini">أرشفة</button></form>')
                . '<details class="rowmore"><summary>خيارات أخرى</summary><a class="mini danger" href="/admin/posts/' . self::h($p['post_id']) . '/delete">حذف</a></details></div></li>';
        }
        $out .= '</ul>';
        return $this->page($topic['title'], $out, 200, true, false);
    }

    /** @param array<string,mixed>|null $t */
    private function topicForm(?array $t, bool $first = false): Response
    {
        $isNew = $t === null;
        $t = $t ?? ['topic_id' => '', 'title' => '', 'description' => '', 'section' => 'POSTS', 'sort_order' => 0, 'current_version' => '1.0', 'status' => 'DRAFT'];
        $action = $isNew ? '/admin/topics' : '/admin/topics/' . self::h($t['topic_id']);
        $sections = ['POSTS' => 'المنشورات', 'PRAYER_LEARNING' => 'تعلّم الصلاة'];
        $opts = '';
        foreach ($sections as $k => $label) {
            $opts .= '<option value="' . $k . '"' . ((string) $t['section'] === $k ? ' selected' : '') . '>' . $label . '</option>';
        }
        $f = ($first ? '<p class="note">لا توجد مواضيع بعد، وكل منشور يحتاج موضوعًا. اكتب اسم الموضوع واحفظه، ثم اضغط «نشر الموضوع»، وبعدها اكتب منشورك.</p>' : '')
            . ($isNew ? '' : '<p class="crumbs"><a href="/admin/topics">المواضيع</a> ‹ <a href="/admin/topics/' . self::h($t['topic_id']) . '">' . self::h($t['title']) . '</a> ‹ الإعدادات</p>')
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
                . '</div><details class="card"><summary>خيارات أخرى</summary><div class="actbar">'
                . ((string) $t['status'] === 'ARCHIVED'
                    ? '<form method="post" action="/admin/topics/' . self::h($t['topic_id']) . '/restore">' . $this->csrf() . '<button class="secondary">استعادة الموضوع</button></form>'
                    : '<form method="post" action="/admin/topics/' . self::h($t['topic_id']) . '/archive">' . $this->csrf() . '<button class="secondary">أرشفة الموضوع</button></form>')
                . '<a class="btn dangerlink" href="/admin/topics/' . self::h($t['topic_id']) . '/delete">حذف الموضوع…</a></div>'
                . '<small class="hint">الأرشفة تخفي الموضوع عن التطبيق ويمكن التراجع عنها. الحذف نهائي، وستختار قبله مصير منشوراته.</small></details>';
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
        $f = '<p class="crumbs"><a href="/admin/posts">المنشورات</a> ‹ <a href="/admin/topics/' . self::h($v['topic_id']) . '">' . self::h($topicTitle) . '</a> ‹ '
            . ($isNew ? 'منشور جديد' : 'تحرير') . '</p>';
        if ($saved === 'published') {
            $f .= '<p class="ok">تم النشر. سيظهر المنشور في التطبيق خلال ربع ساعة تقريبًا.</p>';
        } elseif ($saved === 'notified') {
            $f .= '<p class="ok">تم نشر التعديل، وسيصل به إشعار جديد خلال ربع ساعة تقريبًا.</p>';
        } elseif ($saved === 'scheduled') {
            $f .= '<p class="ok">حُفظ الموعد. سيُنشر المنشور وحده في وقته، ويظهر في التطبيق خلال ربع ساعة تقريبًا بعده.</p>';
        } elseif ($saved === 'unscheduled') {
            $f .= '<p class="ok">أُلغي الموعد. لن يُنشر المنشور وحده.</p>';
        } elseif ($saved === 'reposted') {
            $f .= '<p class="ok">تمت إعادة الإرسال. سيظهر الإشعار على الهواتف المتصلة بالإنترنت خلال ربع ساعة تقريبًا.</p>';
        } elseif ($saved === 'draft') {
            $f .= '<p class="ok">حُفظت المسودة. لن يراها المستخدمون حتى تنشرها.</p>';
        } elseif ($saved === 'attachment') {
            $f .= '<p class="ok">حُفظت المرفقات. يظهر التغيير في التطبيق خلال ربع ساعة تقريبًا دون إشعار.</p>';
        }
        if (!$isNew && $p['draft_payload']) {
            $f .= '<p class="note">لهذا المنشور تعديل محفوظ لم يُنشر بعد؛ ما زال المستخدمون يرون النسخة المنشورة.</p>';
        }
        $f .= '<div class="editor"><form method="post" action="' . $action . '" enctype="multipart/form-data" class="card">' . $this->csrf()
            . $this->sectionChoice($isNew, (string) $v['topic_id'], $topicId)
            . '<label>عنوان المنشور<input name="title" value="' . self::h($v['title']) . '" required maxlength="300" placeholder="عنوان قصير وواضح"></label>'
            . '<label>نص المنشور<textarea name="body" rows="12" maxlength="20000" placeholder="اكتب نص المنشور هنا">' . self::h($v['body']) . '</textarea></label>'
            . '<div class="field"><span class="flabel">فيديو مرفق (اختياري)</span>';
        if (!empty($v['video_media_id'])) {
            $vid = self::h($v['video_media_id']);
            $poster = !empty($v['thumbnail_media_id']) ? ' poster="/api/v1/media/' . self::h($v['thumbnail_media_id']) . '"' : '';
            $f .= '<video controls preload="metadata" src="/api/v1/media/' . $vid . '"' . $poster . '></video>'
                . '<label class="check"><input type="checkbox" name="remove_video" value="1"> إزالة الفيديو</label>'
                . '<span class="flabel">استبدال الفيديو</span>' . $this->videoUploader();
        } else {
            $f .= $this->videoUploader();
        }
        $f .= '<small class="hint">ارفع ملف الفيديو نفسه. لا تُقبل روابط مواقع أخرى.</small></div>'
            . '<div class="actions"><button name="action" value="publish">' . ($isNew || (int) $p['post_revision'] === 0 ? 'نشر' : 'نشر التعديل') . '</button>'
            . (!$isNew && (int) $p['post_revision'] > 0 ? '<button name="action" value="publish_notify" class="secondary">نشر التعديل وتنبيه المستخدمين</button>' : '')
            . '<button name="action" value="draft" class="secondary">حفظ كمسودة</button></div>'
            . '<small class="hint">' . (!$isNew && (int) $p['post_revision'] > 0 ? '«نشر التعديل» يغيّر النص دون إشعار. «نشر التعديل وتنبيه المستخدمين» يغيّره ويرسل إشعارًا.' : '«نشر» يُظهر المنشور في التطبيق خلال ربع ساعة تقريبًا. «حفظ كمسودة» يحفظه هنا فقط.') . '</small>'
            . '</form>';

        if (!$isNew) {
            $f .= $this->attachmentsCard((string) $p['post_id']);
        }
        $f .= '<aside><div class="card"><h3>المعاينة في التطبيق</h3>' . $this->floatingCard((string) $v['title'], (string) $v['body'], $topicTitle, !empty($v['video_media_id']))
            . '<small class="hint">هكذا يظهر المنشور للناس، والضغط عليه يفتحه كاملًا.</small></div>';
        if (!$isNew) {
            $f .= $this->postActions($p);
            if ($this->editorial !== null) {
                $f .= $this->editorial->postUsage((string) $p['post_id']);
            }
        }
        $f .= '</aside></div>';
        return $this->page($isNew ? 'منشور جديد' : 'تحرير منشور', $f, 200, true, false);
    }

    /** Optional ordered image/audio attachments of a saved post: preview, metadata, order, cover, removal. */
    private function attachmentsCard(string $postId): string
    {
        $base = '/admin/posts/' . self::h($postId) . '/attachments';
        $h = '<details class="card" id="attachments"' . ($this->content->attachments($postId) ? ' open' : '') . '><summary>إضافة صورة أو صوت (اختياري)</summary>'
            . '<small class="hint">«الرئيسي» يظهر على بطاقة المنشور، والبقية تظهر داخله بالترتيب. '
            . 'تغيير المرفقات لا يرسل إشعارًا.</small>';
        $list = $this->content->attachments($postId);
        foreach ($list as $i => $a) {
            $mid = self::h($a['media_id']);
            $src = '/api/v1/media/' . $mid;
            $preview = $a['kind'] === 'IMAGE'
                ? '<img src="' . $src . '" alt="' . self::h($a['alt_text'] ?? '') . '" style="max-width:220px;max-height:160px;border-radius:8px">'
                : '<audio controls preload="none" src="' . $src . '"></audio>'
                    . ($a['duration_sec'] !== null ? '<small> المدة: ' . (int) $a['duration_sec'] . ' ث</small>' : '');
            $btn = function (string $action, string $label, bool $enabled = true) use ($base, $mid): string {
                return '<form method="post" action="' . $base . '/' . $mid . '/' . $action . '" class="inline">' . $this->csrf()
                    . '<button class="mini"' . ($enabled ? '' : ' disabled') . '>' . $label . '</button></form>';
            };
            $h .= '<div class="attach"><div>' . ($a['is_primary'] ? '<b>الرئيسي</b> · ' : '') . ($a['kind'] === 'IMAGE' ? 'صورة' : 'صوت') . '</div>' . $preview
                . '<form method="post" action="' . $base . '/' . $mid . '/save">' . $this->csrf()
                . ($a['kind'] === 'IMAGE' ? '<label>النص البديل (لقارئ الشاشة)<input name="alt_text" maxlength="500" value="' . self::h($a['alt_text'] ?? '') . '"></label>' : '')
                . '<label>تعليق<input name="caption" maxlength="500" value="' . self::h($a['caption'] ?? '') . '"></label>'
                . ($a['kind'] === 'AUDIO' ? '<label>النص المكتوب للمقطع الصوتي<textarea name="transcript" rows="4" maxlength="20000">' . self::h($a['transcript'] ?? '') . '</textarea></label>' : '')
                . '<button class="mini">حفظ</button></form>'
                . '<div class="actions">' . $btn('up', 'أعلى', $i > 0) . $btn('down', 'أسفل', $i < count($list) - 1)
                . ($a['is_primary'] ? '' : $btn('primary', 'اجعله الرئيسي'))
                . '<form method="post" action="' . $base . '/' . $mid . '/remove" class="inline">' . $this->csrf()
                . '<label class="check"><input type="checkbox" name="confirm" value="1" required> تأكيد</label><button class="mini danger">إزالة</button></form></div></div>';
        }
        $h .= '<form method="post" action="' . $base . '" enctype="multipart/form-data">' . $this->csrf()
            . '<label>اختر صورة أو ملفًا صوتيًا<input type="file" name="file" accept="image/jpeg,image/png,image/webp,audio/mpeg,audio/mp4,audio/aac,audio/ogg" required></label>'
            . '<label>النص البديل للصورة<input name="alt_text" maxlength="500"></label>'
            . '<label>تعليق<input name="caption" maxlength="500"></label>'
            . '<label>النص المكتوب (للصوت)<textarea name="transcript" rows="3" maxlength="20000"></textarea></label>'
            . '<button>رفع وإضافة</button></form></details>';
        return $h;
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
        // Normal path: a chunked upload that finished processing in the background.
        $uploadId = trim((string) ($req->post['video_upload_id'] ?? ''));
        if ($uploadId !== '' && $this->uploads !== null) {
            return $this->uploads->readyMediaId($uploadId, $uid);
        }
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

    /**
     * JSON endpoints of the chunked uploader. POST start / complete carry the form CSRF field (checked in
     * handle()); a PUT chunk carries it in the X-CSRF-Token header, checked here.
     */
    private function uploadRoute(Request $req, int $uid, string $id, bool $complete): Response
    {
        try {
            if ($id === '' && $req->method === 'POST') {
                return Response::json(201, $this->uploads->start($uid, (string) ($req->post['name'] ?? ''), (int) ($req->post['size'] ?? 0)));
            }
            if ($id !== '' && $complete && $req->method === 'POST') {
                return Response::json(200, $this->uploads->complete($id, $uid));
            }
            if ($id !== '' && !$complete && $req->method === 'PUT') {
                if (!$this->auth->verifyCsrf($req->header('x-csrf-token'))) {
                    return Response::json(403, ['error' => 'انتهت صلاحية الجلسة. أعد تحميل الصفحة.']);
                }
                $r = $this->uploads->appendChunk($id, $uid, (int) ($req->query['offset'] ?? -1), $req->rawBody);
                return Response::json($r['accepted'] ? 200 : 409, $r);
            }
            if ($id !== '' && !$complete && $req->method === 'GET') {
                return Response::json(200, $this->uploads->status($id, $uid));
            }
            return Response::json(405, ['error' => 'طلب غير مسموح.']);
        } catch (ValidationError $e) {
            return Response::json(422, ['error' => $e->getMessage()]);
        }
    }

    /** The video field of the post editor: chunked upload with progress, resumable, processed on the server. */
    private function videoUploader(): string
    {
        if ($this->uploads === null) {
            return '<label class="file">اختر ملف فيديو (MP4 أو WebM)<input type="file" name="video" accept="video/mp4,video/webm"></label>';
        }
        $max = $this->uploads->maxBytes();
        $this->script = $this->uploaderScript();
        return '<div class="uploader" id="uploader" data-max="' . $max . '" data-csrf="' . self::h($this->auth->csrfToken()) . '">'
            . '<input type="hidden" name="video_upload_id" id="video_upload_id">'
            . '<label class="file">اختر ملف الفيديو<input type="file" id="video_file" accept="video/mp4,video/webm"></label>'
            . '<div class="progress" hidden><div class="bar" id="upload_bar"></div></div>'
            . '<small class="hint" id="upload_status">الحد الأقصى ' . UploadService::mb($max) . ' ميغابايت • MP4 أو WebM • يُرفع على أجزاء، ويُستأنف إن انقطع الاتصال، ثم يُجهَّز للتشغيل على الهواتف.</small>'
            . '</div>';
    }

    private function uploaderScript(): string
    {
        return <<<'JS'
(function () {
  var box = document.getElementById('uploader'); if (!box) return;
  var input = document.getElementById('video_file'), hidden = document.getElementById('video_upload_id');
  var bar = document.getElementById('upload_bar'), status = document.getElementById('upload_status');
  var max = parseInt(box.dataset.max, 10), csrf = box.dataset.csrf;
  var form = box.closest('form'), buttons = form ? form.querySelectorAll('button') : [];
  function lock(on) { for (var i = 0; i < buttons.length; i++) buttons[i].disabled = on; }
  function say(t, bad) { status.textContent = t; status.className = bad ? 'hint err' : 'hint'; }
  function mb(b) { return (b / 1048576).toFixed(1); }
  function post(url, data) {
    var fd = new FormData(); fd.append('_csrf', csrf); for (var k in data) fd.append(k, data[k]);
    return fetch(url, { method: 'POST', body: fd, credentials: 'same-origin' }).then(function (r) {
      return r.json().then(function (j) { if (!r.ok) throw new Error(j.error || 'تعذّر الرفع.'); return j; });
    });
  }
  function getStatus(id) {
    return fetch('/admin/uploads/' + id, { credentials: 'same-origin' }).then(function (r) { return r.json(); });
  }
  function sendFrom(file, id, offset, chunk, tries) {
    if (offset >= file.size) return Promise.resolve();
    var end = Math.min(file.size, offset + chunk);
    return fetch('/admin/uploads/' + id + '?offset=' + offset, {
      method: 'PUT', body: file.slice(offset, end), credentials: 'same-origin',
      headers: { 'X-CSRF-Token': csrf, 'Content-Type': 'application/octet-stream' }
    }).then(function (r) {
      return r.json().then(function (j) {
        if (r.status === 409) return sendFrom(file, id, j.received, chunk, 0); // resume where the server is
        if (!r.ok) throw new Error(j.error || 'تعذّر الرفع.');
        bar.style.width = (100 * j.received / file.size).toFixed(1) + '%';
        say('جارٍ الرفع: ' + mb(j.received) + ' من ' + mb(file.size) + ' ميغابايت');
        return sendFrom(file, id, j.received, chunk, 0);
      });
    }, function () {
      if (tries >= 5) throw new Error('انقطع الاتصال أثناء الرفع. أعد المحاولة.');
      say('انقطع الاتصال، جارٍ الاستئناف…');
      return new Promise(function (ok) { setTimeout(ok, 2000 * (tries + 1)); })
        .then(function () { return getStatus(id); })
        .then(function (s) { return sendFrom(file, id, s.received, chunk, tries + 1); });
    });
  }
  function waitReady(id) {
    return getStatus(id).then(function (s) {
      if (s.status === 'ready') return s;
      if (s.status === 'failed') throw new Error(s.error || 'تعذّر تجهيز الفيديو.');
      say('اكتمل الرفع. جارٍ تجهيز الفيديو للتشغيل على الهواتف…');
      return new Promise(function (ok) { setTimeout(ok, 3000); }).then(function () { return waitReady(id); });
    });
  }
  input.addEventListener('change', function () {
    var file = input.files[0]; if (!file) return;
    hidden.value = '';
    if (!/\.(mp4|webm)$/i.test(file.name)) { say('صيغة غير مدعومة. المسموح: MP4 أو WebM.', true); return; }
    if (file.size > max) { say('حجم الملف ' + mb(file.size) + ' ميغابايت، والحد الأقصى ' + mb(max) + ' ميغابايت.', true); return; }
    lock(true); box.querySelector('.progress').hidden = false; bar.style.width = '0%';
    post('/admin/uploads', { name: file.name, size: file.size })
      .then(function (st) { return sendFrom(file, st.uploadId, 0, st.chunkBytes, 0).then(function () { return st.uploadId; }); })
      .then(function (id) { return post('/admin/uploads/' + id + '/complete', {}).then(function () { return waitReady(id); }); })
      .then(function (s) {
        hidden.value = s.uploadId; bar.style.width = '100%';
        say('الفيديو جاهز ✓ احفظ المنشور أو انشره.');
        if (s.mediaId) {
          var v = document.createElement('video'); v.controls = true; v.preload = 'metadata';
          v.src = '/api/v1/media/' + s.mediaId; if (s.posterId) v.poster = '/api/v1/media/' + s.posterId;
          box.appendChild(v);
        }
      })
      .catch(function (e) { say(e.message, true); hidden.value = ''; })
      .then(function () { lock(false); });
  });
})();
JS;
    }

    private function mediaPage(string $done): Response
    {
        $f = ($done === 'deleted' ? '<p class="ok">حُذف الملف نهائيًا.</p>' : '')
            . '<form method="post" enctype="multipart/form-data" class="card">' . $this->csrf()
            . '<label>رفع صورة<input type="file" name="file" required accept="image/jpeg,image/png,image/webp"></label>'
            . '<small class="hint">حجم الصورة حتى ٢ ميغابايت. الفيديو يُرفع من صفحة المنشور، حتى '
            . ($this->uploads ? UploadService::mb($this->uploads->maxBytes()) : '100') . ' ميغابايت.</small><button>رفع</button></form>'
            . '<p class="sub">الملف المستخدم في منشور لا يمكن حذفه. احذفه من المنشور أولًا.</p>'
            . '<div class="table-wrap"><table><tr><th>الاسم</th><th>النوع</th><th>الحجم</th><th>الاستخدام</th><th>التاريخ</th><th></th></tr>';
        $kinds = ['IMAGE' => 'صورة', 'VIDEO' => 'فيديو', 'SOURCE' => 'الملف الأصلي'];
        foreach ($this->media->list() as $m) {
            $id = self::h($m['media_id']);
            $used = $this->life->mediaUsage((string) $m['media_id']);
            $usage = $used ? self::h(count($used) === 1 ? '«' . $used[0]['title'] . '»' : count($used) . ' منشورات') : '<span class="pill archived">غير مستخدم</span>';
            $f .= '<tr><td><a href="/api/v1/media/' . $id . '" target="_blank" rel="noopener">' . self::h($m['original_name']) . '</a></td><td>' . self::h($kinds[$m['kind']] ?? $m['kind'])
                . '</td><td>' . number_format((int) $m['size_bytes'] / 1048576, 1) . ' م.ب</td><td>' . $usage . '</td><td>' . self::h(CairoTime::show($m['created_at'])) . '</td><td>'
                . ($used ? '' : '<a class="mini danger" href="/admin/media/' . $id . '/delete">حذف</a>') . '</td></tr>';
        }
        return $this->page('الصور والفيديو', $f . '</table></div>');
    }

    private function auditPage(): Response
    {
        $f = '<div class="table-wrap"><table><tr><th>الوقت</th><th>من؟</th><th>ماذا فعل؟</th><th>العنوان</th></tr>';
        foreach ($this->content->auditLog(200) as $a) {
            $f .= '<tr><td>' . self::h(CairoTime::show($a['created_at'])) . '</td><td>' . self::h($a['display_name'] ?? 'النظام') . '</td><td>' . self::h(self::auditAction((string) $a['action'], (string) $a['entity_type']))
                . '</td><td>' . self::h($this->auditTitle((string) $a['entity_type'], (string) $a['entity_id'])) . '</td></tr>';
        }
        return $this->page('سجل التعديلات', $f . '</table></div>');
    }

    private static function auditAction(string $action, string $type): string
    {
        $what = ['post' => 'منشور', 'topic' => 'موضوع', 'hadith' => 'حديث', 'media' => 'ملف', 'account' => 'حساب', 'names' => 'اسم', 'intentions' => 'نية',
            'slots' => 'منشور الصباح أو المساء', 'posts' => 'منشورات', 'line' => 'سطر', 'dhikr' => 'ذكر', 'fasting' => 'كلام عن الصيام', 'other' => 'نص داخل التطبيق'] + array_column(array_map(function ($k, $m) { return [$k, $m['label']]; }, array_keys(EditorialSchema::KINDS), EditorialSchema::KINDS), 1, 0);
        $verbs = ['create' => 'إضافة', 'update' => 'تعديل', 'save' => 'تعديل', 'draft' => 'حفظ مسودة', 'revise' => 'نشر تعديل', 'publish' => 'نشر', 'unpublish' => 'إلغاء نشر',
            'archive' => 'أرشفة', 'restore' => 'استعادة', 'delete' => 'حذف نهائي', 'repost' => 'إعادة إرسال إشعار', 'schedule' => 'تحديد موعد نشر', 'attach' => 'إضافة مرفق', 'attach.edit' => 'تعديل مرفق',
            'detach' => 'إزالة مرفق', 'review' => 'إرسال للمراجعة', 'rollback' => 'استعادة نسخة سابقة', 'import_worship' => 'إضافة من ملف', 'toggle' => 'إيقاف أو تفعيل', 'role' => 'تغيير صلاحية', 'password' => 'كلمة سر جديدة',
            'approved' => 'موافقة', 'mistake' => 'بلاغ عن خطأ', 'undone' => 'تراجع', 'fixed' => 'تم إصلاح خطأ', 'on' => 'إظهار الموافَق عليه فقط', 'off' => 'إظهار كل النصوص'];
        $verb = substr($action, (int) strpos($action, '.') + 1);
        return ($verbs[$verb] ?? 'تعديل') . (isset($what[$type]) ? ': ' . $what[$type] : '');
    }

    /** The present or last known title of a logged item; codes are never shown. */
    private function auditTitle(string $type, string $id): string
    {
        static $known = [];
        if ($id === '') {
            return '—';
        }
        if ($type === 'line') {
            return $this->editorialTitle($id);
        }
        if (in_array($type, ['dhikr', 'fasting', 'other'], true)) {
            return (string) (AppTexts::all()[$type][$id]['title'] ?? '—');
        }
        if (!isset($known[$type . $id])) {
            $sql = ['post' => 'SELECT title FROM posts WHERE post_id = ?', 'topic' => 'SELECT title FROM topics WHERE topic_id = ?',
                'media' => 'SELECT original_name FROM media_assets WHERE media_id = ?', 'account' => 'SELECT display_name FROM editor_accounts WHERE ? IN (id, email)',
                'hadith' => "SELECT CONCAT(collection, ' ', COALESCE(number_text, '')) FROM hadith WHERE hadith_id = ?"][$type]
                ?? (EditorialSchema::isKind($type) ? 'SELECT title FROM editorial_items WHERE item_id = ?' : 'SELECT label FROM worship_library WHERE item_id = ?');
            $title = $type === 'combo' && $this->editorial !== null ? $this->editorial->titleOf($id) : '';
            foreach ([$sql, 'SELECT title FROM deletion_records WHERE entity_id = ? ORDER BY id DESC LIMIT 1'] as $q) {
                if ($title === '') {
                    $st = $this->life->pdo()->prepare($q);
                    $st->execute([$id]);
                    $title = (string) $st->fetchColumn();
                }
            }
            $known[$type . $id] = $title !== '' ? $title : '—';
        }
        return $known[$type . $id];
    }

    private function editorialTitle(string $id): string
    {
        $st = $this->life->pdo()->prepare('SELECT title FROM editorial_items WHERE item_id = ?');
        $st->execute([$id]);
        return (string) ($st->fetchColumn() ?: LineBook::bundled()[$id]['title'] ?? '—');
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
    private function chosenTopic(Request $req, int $uid, string $current): string
    {
        $choice = (string) ($req->post['section_choice'] ?? '');
        if ($choice === 'ramadan') {
            return $this->content->ramadanTopic($uid);
        }
        $topic = (string) ($req->post['topic_id'] ?? '');
        if ($choice === 'posts' && $topic === '') {
            if ($current !== '' && $current !== ContentService::RAMADAN_TOPIC) {
                return $current;
            }
            throw new ValidationError('اختر موضوع المنشور، أو اختر قسم «الاستعداد لرمضان».');
        }
        return $topic !== '' ? $topic : $current;
    }

    /** One simple choice: an ordinary post under its topic, or a fasting and Ramadan post, which the app shows in its own section. */
    private function sectionChoice(bool $isNew, string $current, string $topicId): string
    {
        $ramadan = $current === ContentService::RAMADAN_TOPIC;
        return '<fieldset class="choice"><legend>القسم</legend>'
            . '<label class="check"><input type="radio" name="section_choice" value="posts"' . ($ramadan ? '' : ' checked') . '> المنشورات</label>'
            . '<label class="check"><input type="radio" name="section_choice" value="ramadan"' . ($ramadan ? ' checked' : '') . '> الاستعداد لرمضان</label>'
            . '<span class="hint">منشورات الصيام ورمضان كلها تظهر في قسم «الاستعداد لرمضان»، ولا تختلط ببقية المنشورات.</span></fieldset>'
            . '<label>الموضوع (للمنشورات العادية)' . $this->topicSelect('topic_id', $ramadan ? '' : ($isNew ? $topicId : $current), false) . '</label>';
    }

    private function topicSelect(string $name, string $selected, bool $allowAll): string
    {
        $o = '<select name="' . self::h($name) . '">' . ($allowAll ? '<option value="">كل المواضيع</option>' : '<option value="">— اختر الموضوع —</option>');
        foreach ($this->topicTitles() as $id => $title) {
            if ($id === ContentService::RAMADAN_TOPIC) {
                continue; // chosen as a section, not as a topic
            }
            $o .= '<option value="' . self::h($id) . '"' . ($id === $selected ? ' selected' : '') . '>' . self::h($title) . '</option>';
        }
        return $o . '</select>';
    }

    private function hadithPage(string $collection): Response
    {
        $f = '<div class="pagehead"><h2>الأحاديث</h2><a class="btn" href="/admin/hadith/new">حديث جديد</a></div>'
            . '<form method="get" class="inline toolbar"><select name="collection" aria-label="الكتاب"><option value="">كل الكتب</option>';
        foreach ($this->content->hadithCollections() as $c) {
            $f .= '<option value="' . self::h($c) . '"' . ($c === $collection ? ' selected' : '') . '>' . self::h($c) . '</option>';
        }
        $f .= '</select><button class="secondary">عرض</button></form><div class="picker"><input type="search" data-filter placeholder="ابحث في الأحاديث" aria-label="ابحث في الأحاديث"><ul class="posts">';
        foreach ($this->content->hadithList($collection) as $h) {
            $snippet = mb_substr(TextNormalizer::normalize((string) $h['text']), 0, 90, 'UTF-8') . '…';
            $f .= '<li data-row><a href="/admin/hadith/' . self::h($h['hadith_id']) . '"><div class="ptitle">' . self::h($h['collection'] . ' ' . $h['number_text']) . '</div><div class="psnip">' . self::h($snippet) . '</div></a>'
                . '<div class="pmeta"><span>' . self::h($h['grade']) . '</span><span class="pill ' . self::h(strtolower((string) $h['status'])) . '">' . self::h($this->statusAr((string) $h['status'])) . '</span></div></li>';
        }
        return $this->page('الأحاديث', $f . '</ul></div>', 200, true, false);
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
            . '<label>نص الحديث<textarea name="text" rows="8" required>' . self::h(TextNormalizer::normalize((string) $h['text'])) . '</textarea></label>'
            . '<label>الراوي<input name="narrator" value="' . self::h($h['narrator']) . '" maxlength="300"></label>'
            . '<label>المصدر<input name="source" value="' . self::h($h['source']) . '" maxlength="500"></label>'
            . '<label>الدرجة (من المصدر فقط)<input name="grade" value="' . self::h($h['grade']) . '" maxlength="300"></label>'
            . '<label>الشرح المعتمد (إن وُجد)<textarea name="explanation" rows="4">' . self::h($h['explanation']) . '</textarea></label>'
            . '<label>الموضوع ' . $this->topicSelect('topic_id', (string) $h['topic_id'], false) . '</label>'
            . '<label>الترتيب<input type="number" name="sort_order" value="' . (int) $h['sort_order'] . '"></label>'
            . '<button>حفظ</button></form>';
        if (!$isNew) {
            $id = self::h($h['hadith_id']);
            $f .= '<div class="card"><p>الحالة: <b>' . self::h($this->statusAr((string) $h['status'])) . '</b></p>'
                . '<form method="post" action="/admin/hadith/' . $id . '/publish" class="inline">' . $this->csrf() . '<button>نشر</button></form>'
                . '<form method="post" action="/admin/hadith/' . $id . '/archive">' . $this->csrf() . '<button class="danger">أرشفة</button></form></div>';
        }
        return $this->page($isNew ? 'حديث جديد' : 'تحرير حديث', $f);
    }

    // ---- helpers --------------------------------------------------------------------------------

    private function libraryPage(string $kind, Request $req, int $uid): Response
    {
        $lib = $this->content->worship();
        $title = WorshipLibrary::PAGES[$kind];
        if ($kind === 'bulk') {
            return $this->bulkPage($lib, $req, $uid);
        }
        if ($kind === 'tasks') {
            $snapshot = $lib->snapshot();
            $body = '<section class="card"><h3>المحتوى المنشور الآن</h3>';
            foreach (['names', 'intentions', 'slots', 'hadith'] as $type) {
                $body .= '<p><a href="/admin/' . $type . '">' . (WorshipLibrary::PAGES[$type] ?? 'الأحاديث')
                    . '</a> · ' . count($snapshot[$type]) . '</p>';
            }
            $missing = array_filter($snapshot['hadith'], function ($h) { return empty($h['source']) || empty($h['grade']); });
            return $this->page($title, $body . '<p>أحاديث ينقصها المصدر أو الدرجة · ' . count($missing)
                . '</p><p>اكتمال الحقول لا يثبت صحة الحديث.</p></section><section class="card"><h3>قبل إصدار Google Play</h3>'
                . '<ol><li>مراجعة مصادر النصوص وحقوق الصوت والصور.</li><li>اعتماد الخصوصية وأمان البيانات وتصريحات الأذونات.</li>'
                . '<li>اختبار المزامنة والتذكيرات على هاتف فعلي.</li><li>تأكيد مفتاح الرفع ورقم النسخة واختبار الحزمة الموقّعة.</li></ol></section>');
        }
        return $this->slotsPage($lib, $req, $uid);
    }

    /** Two cards, one per daily post time. Nothing ticked means the app chooses by itself. */
    private function slotsPage(WorshipLibrary $lib, Request $req, int $uid): Response
    {
        if ($req->method === 'POST') {
            $ids = $req->post['posts'] ?? [];
            $lib->saveSlot((string) ($req->post['context'] ?? ''), is_array($ids) ? array_values($ids) : [], (string) ($req->post['seen'] ?? ''), $uid);
            return Response::redirect('/admin/slots?saved=1');
        }
        $posts = array_filter($lib->publishedPosts(), function ($p) { return (int) $p['notification_eligible'] === 1; });
        $body = (isset($req->query['saved']) ? '<p class="ok">تم الحفظ. يصل اختيارك إلى الهواتف خلال ربع ساعة تقريبًا.</p>' : '')
            . '<p class="sub">يصل للناس منشور واحد في الصباح ومنشور واحد في المساء. اختر المنشورات التي تريدها لكل وقت.</p>';
        if (!$posts) {
            $body .= '<p class="note">لا توجد منشورات ظاهرة لتختار منها. اكتب منشورًا وانشره أولًا، ثم ارجع إلى هنا.</p>';
        }
        $body .= '<div class="topics">';
        foreach (WorshipLibrary::SLOTS as $time => $name) {
            $chosen = $lib->slotTitles($time);
            $rows = [];
            foreach ([true, false] as $on) {
                foreach ($posts as $p) {
                    if (isset($chosen[$p['post_id']]) === $on) {
                        $rows[] = ['value' => (string) $p['post_id'], 'label' => (string) $p['title'], 'on' => $on];
                    }
                }
            }
            $body .= '<form method="post" class="card" action="/admin/slots">' . $this->csrf() . '<h3>' . $name . '</h3><input type="hidden" name="context" value="' . $time . '">'
                . '<input type="hidden" name="seen" value="' . $lib->slotStamp($time) . '">'
                . '<p class="hint">' . ($chosen ? 'اخترت ' . TemplateRenderer::digits(count($chosen)) . '. إن اخترت أكثر من منشور تبدّلت بينها الأيام.' : 'لم تختر شيئًا، فيختار التطبيق منشورًا بنفسه.') . '</p>'
                . ($rows ? EditorialForms::checklist('posts[]', $rows) . '<small class="hint">إن أزلت كل الاختيارات عاد التطبيق يختار بنفسه.</small><div class="actions"><button>حفظ ' . $name . '</button></div>' : '') . '</form>';
        }
        return $this->page('منشور الصباح والمساء', $body . '</div>');
    }

    private function bulkPage(WorshipLibrary $lib, Request $req, int $uid): Response
    {
        $kind = Validation::oneOf($req->query['type'] ?? 'posts', ['posts', 'hadith'], 'القسم');
        if ($req->method === 'POST') {
            $selected = json_decode((string) ($req->post['selection'] ?? ''), true);
            $lib->archive($kind, is_array($selected) ? $selected : [], (int) ($req->post['number'] ?? 0), $uid);
            return Response::redirect('/admin/bulk?type=' . $kind . '&saved=1');
        }
        $html = '<p><a href="?type=posts">المنشورات</a> · <a href="?type=hadith">الأحاديث</a></p>'
            . (isset($req->query['saved']) ? '<p>تمت الأرشفة.</p>' : '')
            . '<form id="bulk" method="post" class="card">' . $this->csrf()
            . '<label>بحث فوري في ' . ($kind === 'posts' ? 'المنشورات' : 'الأحاديث') . '<input type="search" id="filter"></label>'
            . '<label><input type="checkbox" id="all"> تحديد كل نتائج البحث</label><p id="counter" aria-live="polite"></p>';
        foreach ($lib->cards($kind) as $row) {
            $id = self::h($row['id']);
            $html .= '<div data-row><label><input type="checkbox" data-id="' . $id . '" value="' . $row['stamp'] . '"> '
                . self::h($row['label']) . ' · ' . self::h($this->statusAr($row['status'])) . '</label> '
                . '<a href="/admin/' . $kind . '/' . $id . '">تعديل</a><details><summary>عرض النص</summary>'
                . self::h($row['text']) . '</details></div>';
        }
        $this->script .= <<<'JS'
;(() => {
  const root = document.querySelector('#bulk');
  const rows = [...root.querySelectorAll('[data-row]')];
  const all = root.querySelector('#all'), filter = root.querySelector('#filter');
  const box = r => r.querySelector('[data-id]');
  const normalize = s => s.normalize('NFD').replace(/[\u0640\u064b-\u065f\u0670]/g,'').toLowerCase().trim();
  const refresh = () => {
    const visible = rows.filter(r => !r.hidden);
    const selected = visible.filter(r => box(r).checked);
    all.checked = visible.length > 0 && visible.length === selected.length;
    all.indeterminate = selected.length > 0 && selected.length < visible.length;
    root.querySelector('#counter').textContent = 'المحدد ' + selected.length + ' من ' + visible.length;
    root.elements.selection.value = JSON.stringify(Object.fromEntries(selected.map(r => [box(r).dataset.id, box(r).value])));
    root.querySelector('button').disabled = !selected.length || Number(root.elements.number.value) !== selected.length;
  };
  filter.oninput = () => {
    rows.forEach(r => { r.hidden = !normalize(r.textContent).includes(normalize(filter.value)); if (r.hidden) box(r).checked = false; });
    root.elements.number.value = '';
    refresh();
  };
  all.onchange = () => { rows.forEach(r => box(r).checked = !r.hidden && all.checked); refresh(); };
  root.addEventListener('change', refresh);
  root.elements.number.oninput = refresh;
  refresh();
})();
JS;
        return $this->page('أرشفة عدة عناصر معًا', $html . '<input type="hidden" name="selection">'
            . '<label>ستختفي العناصر من التطبيق خلال ربع ساعة تقريبًا، ويمكنك استعادتها. اكتب عددها للتأكيد'
            . '<input name="number" type="number" min="1" required></label><button disabled>أرشفة المحدد</button></form>');
    }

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
        if ($nav && $this->auth->can('editor')) { // «مراجع شرعي» may open none of these
            $admin = $this->auth->editor() !== null && $this->auth->can('admin');
            $links = ['/admin/home' => 'الرئيسية', '/admin/lines' => 'سطور الإشعارات', '/admin/names' => 'أسماء الله الحسنى', '/admin/intentions' => 'النوايا', '/admin/posts' => 'المنشورات']
                + ($admin ? ['/admin/slots' => 'منشور الصباح والمساء'] : []) + ['/admin/hadith' => 'الأحاديث', '/admin/more' => 'المزيد'];
            foreach ($links as $href => $label) {
                $menu .= '<a href="' . $href . '">' . $label . '</a>';
            }
            $menu = '<nav aria-label="القائمة">' . $menu . '</nav>';
            $this->script = self::FORM_SCRIPT . $this->script;
        }
        // The colours and the letters of the new pages (assets/reader.css).
        $css = '@font-face{font-family:Plex;src:url(/admin/assets/ibm_plex_sans_arabic_regular.ttf);font-weight:400;font-display:swap}@font-face{font-family:Plex;src:url(/admin/assets/ibm_plex_sans_arabic_medium.ttf);font-weight:500 900;font-display:swap}'
            . ':root{--navy:#0E6B5E;--navy2:#0B554B;--accent:#0E6B5E;--accent2:#0E6B5E;--bg:#F6F5F1;--card:#fff;--line:#E3E0D8;--text:#1D2528;--muted:#5E686B;--danger:#9C2F22}'
            . '*{box-sizing:border-box}body{font-family:Plex,Tahoma,sans-serif;background:var(--bg);color:var(--text);margin:0;line-height:1.6}'
            . 'header{background:var(--navy);color:#fff;padding:14px 24px;display:flex;align-items:center;gap:12px}header h1{margin:0;font-size:1.05rem;font-weight:500}header .brand{color:#fff}header .home{margin-inline-start:auto;color:#fff}'
            . 'nav{display:flex;flex-wrap:wrap;gap:4px;align-items:center;padding:0 16px;background:#fff;border-bottom:1px solid var(--line);overflow-x:auto}'
            . 'nav a{color:var(--muted);text-decoration:none;padding:12px 14px;border-bottom:2px solid transparent;white-space:nowrap}nav a:hover{color:var(--navy);border-bottom-color:var(--accent)}'
            . 'nav .logout{margin-inline-start:auto}main{max-width:1120px;margin:0 auto;padding:24px 20px 48px}'
            . 'h2{margin:0 0 4px;font-size:1.35rem}h3{margin:0 0 6px;font-size:1.05rem}.sub{margin:0;color:var(--muted)}'
            . '.pagehead{display:flex;justify-content:space-between;align-items:flex-end;gap:16px;margin:0 0 20px;flex-wrap:wrap}'
            . '.crumbs{color:var(--muted);font-size:.85rem;margin:0 0 10px}.crumbs a{color:var(--muted)}'
            . '.card{background:var(--card);border:1px solid var(--line);border-radius:16px;padding:18px;margin:0 0 16px;}'
            . '.card.narrow{max-width:400px;margin:40px auto}'
            . '.topics{display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:16px}'
            . '.topic{background:var(--card);border:1px solid var(--line);border-radius:18px;display:flex;flex-direction:column;overflow:hidden;transition:box-shadow .15s,transform .15s}'
            . '.topic:hover{box-shadow:0 8px 24px #0a2a3a1a;transform:translateY(-2px)}.topic-main{display:block;padding:20px 20px 12px;color:inherit;text-decoration:none;flex:1;border-top:4px solid var(--accent)}'
            . '.topic-main p{color:var(--muted);margin:0 0 10px;font-size:.92rem}.stats{display:flex;gap:14px;align-items:center;color:var(--muted);font-size:.88rem}.stats b{color:var(--navy);font-size:1.1rem}'
            . '.topic-actions{display:flex;justify-content:space-between;align-items:center;padding:12px 20px;border-top:1px solid var(--line);background:#fafcfd}'
            . 'label{display:block;margin:0 0 16px;font-weight:500;font-size:.92rem}.flabel{display:block;font-weight:500;font-size:.92rem;margin-bottom:8px}'
            . 'input,select,textarea{display:block;width:100%;padding:11px 12px;border:1px solid #c4d3dc;border-radius:10px;font:inherit;font-weight:400;margin-top:6px;background:#fff;color:var(--text)}'
            . 'textarea{resize:vertical;min-height:220px;line-height:1.8}input:focus,textarea:focus,select:focus{outline:2px solid var(--accent);border-color:var(--accent2)}'
            . 'label.check{display:flex;gap:8px;align-items:center;font-weight:400}label.check input{width:auto;margin:0}label.file input{padding:9px;background:#f7fafb}'
            . '.hint{display:block;color:var(--muted);font-size:.8rem;margin-top:4px}'
            . 'button,.btn{background:var(--navy);color:#fff;border:0;border-radius:10px;padding:10px 20px;font:inherit;font-weight:500;cursor:pointer;text-decoration:none;display:inline-block}'
            . 'button:hover,.btn:hover{background:var(--navy2)}.btn.small{padding:7px 14px;font-size:.88rem}.btn.ghost,button.secondary{background:#fff;color:var(--navy);border:1px solid #c4d3dc}'
            . 'button.danger{background:#fff;color:var(--danger);border:1px solid #e7b9b5}'
            . 'button.dangerfill{background:var(--danger)}button.dangerfill:hover{background:#8f1d17}.btn.dangerlink{background:#fff;color:var(--danger);border:1px solid #e7b9b5}'
            . '.actbar{display:flex;gap:8px;flex-wrap:wrap;align-items:center;margin:6px 0}.actbar form{margin:0}.danger-card{border-color:#e7b9b5}'
            . 'blockquote{margin:10px 0;padding:10px 14px;background:#fafcfd;border-inline-start:3px solid var(--danger);border-radius:8px}'
            . '.mini{background:none;border:0;padding:2px 6px;color:var(--navy);font-size:.8rem;font-weight:500;text-decoration:none;cursor:pointer}.mini:hover{background:none;text-decoration:underline}'
            . '.mini.danger{color:var(--danger)}form.rowform{display:inline-flex;gap:4px;margin:0;align-items:center}form.rowform select{margin:0;padding:3px;width:auto;font-size:.8rem}'
            . '.pager{display:flex;gap:10px;align-items:center;justify-content:center;margin:16px 0}@media (max-width:640px){.posts li{flex-direction:column;align-items:stretch}.pmeta{flex-wrap:wrap;white-space:normal}.search input{min-width:0;width:100%}.toolbar{flex-direction:column;align-items:stretch}}'
            . '.progress{height:8px;background:#e6edf1;border-radius:999px;overflow:hidden;margin:8px 0}.progress .bar{height:100%;width:0;background:var(--accent2);transition:width .2s}'
            . '.uploader video{margin-top:10px}.hint.err{color:var(--danger)}'
            . 'fieldset.choice{border:1px solid var(--line);border-radius:10px;margin:12px 0;padding:10px 14px}fieldset.choice legend{font-weight:500}button.link{background:none;color:var(--muted);padding:12px 8px}'
            . 'a.quiet{color:var(--muted);font-size:.85rem;text-decoration:none}a.quiet:hover{color:var(--navy)}'
            . '.actions{display:flex;gap:10px;margin-top:20px;flex-wrap:wrap}.editor{display:grid;grid-template-columns:minmax(0,1fr) 360px;gap:20px;align-items:start}'
            . '@media (max-width:900px){.editor{grid-template-columns:1fr}}details summary{cursor:pointer;color:var(--muted);margin-bottom:10px}details form{margin:8px 0}'
            . 'video{width:100%;max-height:360px;border-radius:12px;background:#000;margin-bottom:10px}'
            . '.toolbar{display:flex;justify-content:space-between;gap:12px;align-items:center;margin:0 0 14px;flex-wrap:wrap}.tabs{display:flex;gap:6px;flex-wrap:wrap}'
            . '.tab{padding:7px 14px;border-radius:999px;background:#fff;border:1px solid var(--line);color:var(--muted);text-decoration:none;font-size:.88rem}.tab.on{background:var(--navy);border-color:var(--navy);color:#fff}'
            . '.search input{margin:0;min-width:260px;border-radius:999px}'
            . '.posts{list-style:none;margin:0;padding:0;background:#fff;border:1px solid var(--line);border-radius:16px;overflow:hidden}'
            . '.posts li{display:flex;justify-content:space-between;gap:16px;padding:14px 18px;border-top:1px solid var(--line);align-items:center}.posts li:first-child{border-top:0}'
            . '.posts li>a{color:inherit;text-decoration:none;flex:1;min-width:0}.ptitle{font-weight:500}.psnip{color:var(--muted);font-size:.88rem;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}'
            . '.pmeta{display:flex;gap:8px;align-items:center;color:var(--muted);font-size:.8rem;white-space:nowrap}'
            . '.pill{display:inline-block;border-radius:999px;padding:2px 10px;font-size:.75rem;font-weight:500;background:#eef3f6;color:var(--muted)}'
            . '.pill.published{background:#e3f6f1;color:#1c7a68}.pill.draft{background:#fff4d9;color:#8a6200}.pill.archived{background:#eceff1;color:#6b7c86}.pill.video{background:#e7eefc;color:#2b4f9e}'
            . '.empty{text-align:center;padding:48px 16px;background:#fff;border:1px dashed #c4d3dc;border-radius:16px;color:var(--muted)}'
            . '.table-wrap{overflow-x:auto;background:#fff;border:1px solid var(--line);border-radius:16px}table{border-collapse:collapse;width:100%}'
            . 'th,td{border-bottom:1px solid var(--line);padding:10px 14px;text-align:right;font-size:.88rem}th{background:#fafcfd;color:var(--muted);font-weight:500}'
            . '.err{color:var(--danger);background:#fdeceb;border:1px solid #f3c9c5;padding:10px 14px;border-radius:10px}.ok{color:#1c7a68;background:#e3f6f1;border:1px solid #bfe7dc;padding:10px 14px;border-radius:10px}'
            . '.note{background:#fff7e0;border:1px solid #ecd994;padding:10px 14px;border-radius:10px}form.inline{display:flex;gap:8px;align-items:center;flex-wrap:wrap}form.inline input,form.inline select{width:auto;margin:0}'
            . '.fcard{display:flex;flex-direction:column;gap:6px;background:var(--navy);color:#fff;border-radius:20px;padding:14px 16px;box-shadow:0 10px 30px #01395640}'
            . '.fhead{display:flex;justify-content:space-between;align-items:center}.fhead small{color:#fff;font-weight:500}.fhead .x{display:inline-flex;width:30px;height:30px;border-radius:50%;background:#ffffff24;align-items:center;justify-content:center}'
            . '.fvideo{height:150px;border-radius:12px;background:#000;display:flex;align-items:center;justify-content:center;font-size:2rem}'
            . '.fcard b{font-size:1.05rem}.fcard span{color:#e6eef2;font-size:.92rem;white-space:pre-line}.fact{display:flex;gap:8px;margin-top:6px}'
            . '.fact a{background:#fff;color:var(--navy);border-radius:999px;padding:6px 14px;font-weight:500;font-size:.85rem}.fact a.muted{background:none;color:#fff;border:1px solid #b8c7d1}code{font-size:.8rem;word-break:break-all}'
            . '.kpis{display:grid;grid-template-columns:repeat(auto-fill,minmax(160px,1fr));gap:12px;margin:8px 0 22px}.kpi{display:flex;flex-direction:column;gap:2px;background:#fff;border:1px solid var(--line);border-radius:14px;padding:14px 16px;color:inherit;text-decoration:none}'
            . 'a.kpi:hover{border-color:var(--accent2)}.klabel{color:var(--muted);font-size:.85rem}.kval{font-size:1.6rem;color:var(--navy)}.ksub{color:var(--muted);font-size:.75rem}'
            . '.chips{display:flex;flex-wrap:wrap;gap:6px}.chip{border:1px solid var(--line);border-radius:999px;padding:4px 12px;margin:0;font-size:.85rem;background:#fafcfd}.chip:has(input:checked){background:#e3f6f1;border-color:#bfe7dc}'
            . '.pill.review{background:#fde8d7;color:#9a4a10}.req{color:var(--danger)}details.slots{font-weight:400;margin-top:6px}details.slots ul{margin:0;padding-inline-start:18px;font-size:.85rem}'
            . '.notif{background:#f1f4f6;border-radius:18px;padding:12px 14px;margin:10px 0;border:1px solid var(--line)}.nhead{display:flex;gap:6px;color:var(--muted);font-size:.8rem}.napp{color:var(--navy);font-weight:500}'
            . '.notif b{display:block;margin-top:4px}.nbody{margin:2px 0;white-space:pre-line}.nexp{margin:6px 0 0;color:var(--muted);white-space:pre-line;font-size:.9rem}.nact{display:flex;gap:16px;margin-top:8px;color:var(--accent2);font-weight:500;font-size:.85rem}'
            . '[hidden]{display:none!important}header .logout{margin-inline-start:0}header button.link{color:#fff;padding:6px 8px}'
            . '.bigactions{display:flex;gap:12px;flex-wrap:wrap;margin:0 0 24px}.bigactions .btn{flex:1 1 240px;text-align:center;padding:18px 16px;font-size:1.1rem;border-radius:16px}'
            . '.today{list-style:none;padding:4px 18px}.today li{display:flex;gap:4px 14px;padding:12px 0;border-top:1px solid var(--line);flex-wrap:wrap}.today li:first-child{border-top:0}.today b{min-width:110px}.today span{flex:1 1 200px;color:var(--muted)}'
            . '.morecard .btn{min-width:120px;text-align:center}.picker input[type=search]{margin:0 0 8px}.picklist{max-height:340px;overflow-y:auto;border:1px solid var(--line);border-radius:10px;padding:4px 12px;background:#fff}'
            . '.picklist label.check{margin:0;padding:10px 0;border-top:1px solid var(--line)}.picklist label.check:first-child{border-top:0}label.check input[type=checkbox],label.check input[type=radio]{width:20px;height:20px;flex:none}'
            . '.inserts{display:flex;flex-wrap:wrap;gap:6px;align-items:center;margin:-8px 0 16px}button.chip{color:var(--navy);background:#eef6f8;padding:6px 12px;font-weight:400}.rowcard{border:1px solid var(--line);border-radius:10px;padding:10px 12px;margin:0 0 10px;background:#fafcfd}'
            . '.rowcard summary{margin:0;color:var(--text);font-weight:500}.rowcard[open] summary{margin-bottom:12px}.rowcard.add summary{color:var(--accent2)}fieldset{min-width:0}'
            . '.rowmore summary{margin:0;font-size:.8rem;padding:6px}.rowmore form,.rowmore a{display:inline-flex}details.card>summary{margin:0;font-weight:500;padding:4px 0}details.card[open]>summary{margin-bottom:12px}'
            . '@media (max-width:640px){header{padding:10px 14px}main{padding:16px 12px 40px}nav{padding:4px 8px;justify-content:center;overflow:visible}nav a{padding:10px 9px;font-size:.92rem}.card{padding:14px}'
            . '.actions button,.actbar .btn,.actbar button{min-height:46px}.actions button{flex:1 1 100%}.mini{padding:10px 8px;font-size:.88rem}.psnip{white-space:normal}.posts li{padding:14px 12px;gap:8px}.toolbar .search{width:100%}.topics{grid-template-columns:minmax(0,1fr)}}'
            . '.bigchips{display:flex;flex-wrap:wrap;gap:10px;margin:8px 0 18px}.bigchip{flex:1 1 auto;min-width:92px;min-height:52px;display:flex;align-items:center;justify-content:center;padding:10px 16px;border-radius:14px;background:#fff;border:2px solid var(--line);color:var(--navy);font-weight:500;text-decoration:none}.bigchip.on{background:var(--navy);border-color:var(--navy);color:#fff}'
            . '.big{min-height:52px;font-size:1.02rem;display:inline-flex;align-items:center;justify-content:center}.twopics{display:grid;grid-template-columns:repeat(auto-fit,minmax(300px,1fr));gap:20px;align-items:start}.findline{display:flex;gap:12px;align-items:flex-end;flex-wrap:wrap}.findline label{flex:1 1 220px;margin:0}'
            . '.notif.phone{max-width:430px;background:#fff;box-shadow:0 6px 22px #0a2a3a1f}.phone .ntitle,.readwin .ntitle{font-size:1.02rem;margin:4px 0 6px;display:block}.nsec{display:block;color:inherit;text-decoration:none;padding:5px 8px;margin:0 -8px;border-radius:10px;border:1px solid transparent}a.nsec:hover,a.nsec:focus{background:#eef6f8;border-color:var(--accent)}.nsec.off{display:none}'
            . '.notif .nlabel{font-size:.82rem;margin:0;color:var(--navy)}.notif .nlabel.inline{display:inline}.nrow{display:block;color:inherit;text-decoration:none;padding:3px 8px;margin:0 -8px;border-radius:10px}.nrow.edited{background:#fff4d9}[data-formview][hidden]{display:none}[data-left]{display:block;margin:6px 0}button.bigchip.on{background:var(--navy);color:#fff}.ntext{font-size:.95rem;line-height:1.75}.nsec.edited,.wsec.edited{background:#fff4d9;border:1px solid #e9c46a}.readwin{max-width:430px;background:#fff;border:1px solid var(--line);border-radius:22px;padding:18px;box-shadow:0 10px 30px #0a2a3a26;max-height:620px;overflow-y:auto}'
            . '.wsec{padding:8px;margin:8px -8px;border-radius:10px;border:1px solid transparent;line-height:1.9}.wsec b{display:block;color:var(--accent2)}.wsec small,.readwin small{display:block;color:var(--muted);font-size:.75rem}.readwin h4{margin:16px 0 6px}.readwin details div{line-height:1.9}'
            . '.orderrow{display:flex;gap:8px;align-items:center;border:1px solid var(--line);border-radius:12px;padding:8px 12px;margin:0 0 8px;background:#fafcfd}.orderrow label{flex:1;margin:0}.orderrow button{min-width:48px;min-height:48px;padding:6px}'
            . '.lineeditor{display:grid;grid-template-columns:minmax(0,1fr) 400px;gap:20px;align-items:start}.lineeditor .sticky{position:sticky;top:12px}.lineform textarea{min-height:0}.lineform .linetext{font-size:1.08rem;line-height:1.9}.ayahnow{font-size:1.15rem;line-height:2;margin:8px 0}.ptitle.wrap,.psnip.wrap{white-space:normal;overflow:visible}.why{color:#8a6200;font-size:.85rem;margin-top:4px}'
            . '@media (max-width:900px){.lineeditor{grid-template-columns:minmax(0,1fr)}.lineeditor aside{order:-1}.lineeditor .sticky{position:static}}@media (max-width:640px){.bigchip{flex:1 1 28%}.chip{padding:10px 14px}.lineform .actions{position:sticky;bottom:0;background:#fff;padding:10px 0;margin:0}}'
            . '.posts li label.check{margin:0}.bulkbar{margin-top:12px}aside .card ul{padding-inline-start:18px;margin:6px 0}.ed textarea{min-height:0}'
            . 'b,strong,h1,h2,h3,h4{font-weight:500}'
            // The pages that everybody can meet: signing in, and what went wrong. As large as the new pages.
            . 'body.plain,.plain *{font-size:1.125rem}.plain h2{font-size:1.5rem}.plain button,.plain .btn,.plain main input{min-height:56px}.plain header button,.plain header a{min-height:44px;display:inline-flex;align-items:center}';
        $plain = !$nav || $status >= 400;
        return Response::html($status,
            '<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
            . '<meta name="robots" content="noindex,nofollow"><title>' . self::h($title) . ' — وَذَكِّر</title><link rel="icon" href="' . self::MARK . '"><style>' . $css . '</style></head><body' . ($plain ? ' class="plain"' : '') . '>'
            . '<header><img src="' . self::MARK . '" alt="" width="32" height="32" style="border-radius:8px"><h1><span class="brand">وَذَكِّر</span> · إدارة المحتوى</h1>'
            . ($nav ? '<a class="home" href="/admin/start">البداية</a><form method="post" action="/admin/logout" class="logout">' . $this->csrf() . '<button class="link">خروج</button></form>' : '') . '</header>' . $menu . '<main>' . ($heading ? '<h2>' . self::h($title) . '</h2>' : '') . $body . '</main>'
            . ($this->script !== '' ? '<script nonce="' . self::h($this->nonce) . '">' . $this->script . '</script>' : '')
            . '</body></html>');
    }
}
