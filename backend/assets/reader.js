(function () {
  'use strict';
  var doc = document;
  function all(q, in_) { return [].slice.call((in_ || doc).querySelectorAll(q)); }
  function digits(n) { return String(n).replace(/[0-9]/g, function (d) { return '٠١٢٣٤٥٦٧٨٩'[d]; }); }
  function plain(s) { return s.replace(/[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]/g, '').trim(); }

  // ---- «اشرح لي»
  var help = doc.getElementById('help');
  if (help && help.showModal) {
    all('[data-help]').forEach(function (b) { b.addEventListener('click', function (e) { e.preventDefault(); help.showModal(); help.scrollTop = 0; }); });
    all('[data-close]', help).forEach(function (b) { b.addEventListener('click', function (e) { e.preventDefault(); help.close(); }); });
    if (help.dataset.first) help.showModal();
  }

  // ---- «أوافق» works only with all three
  var checks = doc.querySelector('[data-checks]');
  if (checks) {
    var boxes = all('input[type=checkbox]', checks), ok = doc.querySelector('[data-approve]'), why = doc.querySelector('[data-why]');
    var see = function () {
      var full = boxes.every(function (b) { return b.checked; });
      ok.disabled = !full; if (why) why.style.visibility = full ? 'hidden' : 'visible';
    };
    boxes.forEach(function (b) { b.checked = false; b.addEventListener('change', see); }); see();
  }

  // ---- the practice page keeps nothing
  var practice = doc.querySelector('[data-practice]');
  if (practice) practice.addEventListener('submit', function (e) { e.preventDefault(); doc.querySelector('[data-practice-done]').hidden = false; practice.hidden = true; doc.querySelector('[data-practice-done]').focus(); });

  // ---- what is written is not lost
  var form = doc.querySelector('form[data-keep]');
  if (form) {
    var bring = null, key = 'wdk:' + form.dataset.keep, sent = false, box = doc.querySelector('[data-kept]'), saved = null;
    var fields = function () { return all('textarea[name],input[name]:not([type=hidden]):not([type=file]),select[name]', form); };
    var pack = function () { return fields().map(function (f) { return [f.name, f.type === 'checkbox' || f.type === 'radio' ? (f.checked ? f.value : null) : f.value, f.type, f.value]; }); };
    var first = JSON.stringify(pack());
    try { saved = localStorage.getItem(key); } catch (e) {}
    if (saved && saved !== first && box) {
      box.hidden = false;
      box.querySelector('[data-bring]').addEventListener('click', function () {
        JSON.parse(saved).forEach(function (s) {
          fields().forEach(function (f) {
            if (f.name !== s[0]) return;
            if (f.type === 'checkbox' || f.type === 'radio') { if (f.value === s[3]) f.checked = s[1] !== null; } else f.value = s[1];
          });
        });
        box.hidden = true; form.dispatchEvent(new Event('input', { bubbles: true })); all('[name=origin]:checked', form).forEach(function (r) { r.dispatchEvent(new Event('change')); }); all('[data-ayahpick]', form).forEach(function (p) { p.dispatchEvent(new Event('brought')); });
      });
      box.querySelector('[data-drop]').addEventListener('click', function () { box.hidden = true; try { localStorage.removeItem(key); } catch (e) {} });
    }
    if (saved && box && !box.hidden && /[?&]again=1/.test(location.search)) bring = function () { box.querySelector('[data-bring]').click(); };
    var keep = function () { if (sent) return; var now = JSON.stringify(pack()); try { if (now === first) localStorage.removeItem(key); else localStorage.setItem(key, now); } catch (e) {} };
    form.addEventListener('input', keep); form.addEventListener('change', keep);
  }
  // A page that says the work is saved takes the kept copy away.
  all('[data-saved]').forEach(function (e) { try { localStorage.removeItem('wdk:' + e.dataset.saved); } catch (x) {} });

  // ---- the length, and the picture of the notification
  all('[data-most]').forEach(function (t) {
    var note = t.parentNode.querySelector('.len') || doc.getElementById(t.getAttribute('aria-describedby'));
    var most = +t.dataset.most;
    function draw() {
      var text = plain(t.value), over = Array.from(text).length - most;
      if (note) {
        var words = Math.max(1, Math.ceil(over / 6));
        note.className = 'len' + (over > 0 ? ' over' : '');
        note.textContent = text === '' ? '' : over > 0 ? 'أطول من اللازم بحوالي ' + (words === 1 ? 'كلمة' : words === 2 ? 'كلمتين' : digits(words) + (words < 11 ? ' كلمات' : ' كلمة')) : 'الطول مناسب للإشعار';
      }
      all('[data-live="' + t.dataset.livekey + '"]').forEach(function (p) { p.textContent = t.value.trim() || '…'; });
    }
    t.addEventListener('input', draw); draw();
    if (form) form.addEventListener('input', draw);
  });

  // ---- an ayah is chosen from the Mushaf
  all('[data-ayahpick]').forEach(function (pick) {
    var surah = pick.querySelector('[name=surah]'), number = pick.querySelector('[name=ayah]'), from = pick.querySelector('[name=from]'), to = pick.querySelector('[name=to]');
    var show = pick.querySelector('[data-ayahshow]'), box = pick.querySelector('[data-ayahbox]'), range = pick.querySelector('[data-range]'), err = pick.querySelector('[data-ayaherr]'), parts = [];
    function put() {
      if (+to.value < +from.value) to.value = from.value;
      var p = doc.createElement('p'); p.className = 'w'; p.textContent = (range.disabled ? parts : parts.slice(+from.value, +to.value + 1)).join(' ');
      show.textContent = ''; show.appendChild(p); box.hidden = false;
    }
    function load() {
      if (surah.value === '' || number.value.trim() === '') return;
      fetch('/admin/quran-words?s=' + encodeURIComponent(surah.value) + '&a=' + encodeURIComponent(number.value.trim()), { credentials: 'same-origin' }).then(function (r) { return r.json(); }).then(function (d) {
        range.hidden = range.disabled = true;
        if (d.error) { box.hidden = true; err.textContent = d.error; return; }
        err.textContent = ''; parts = d.parts;
        [from, to].forEach(function (s) { s.textContent = ''; parts.forEach(function (w, i) { var o = doc.createElement('option'); o.value = i; o.textContent = digits(i + 1) + ' · ' + w; s.appendChild(o); }); });
        to.value = parts.length - 1;
        if ('part' in pick.dataset && parts.length > 1) range.hidden = range.disabled = false;
        put();
      }).catch(function () { err.textContent = 'لم نستطع فتح الآية الآن. حاول مرة أخرى بعد قليل.'; });
    }
    surah.addEventListener('change', load); number.addEventListener('change', load);
    from.addEventListener('change', put); to.addEventListener('change', put);
    pick.addEventListener('brought', load);
  });
  all('[data-open]').forEach(function (b) { b.addEventListener('click', function () { var t = doc.getElementById(b.dataset.open); t.hidden = t.disabled = false; b.hidden = true; var f = t.querySelector('select,input'); if (f) f.focus(); }); });

  // ---- a hadith is chosen by its book and number
  all('[data-hadithpick]').forEach(function (hadith) {
    var got = hadith.querySelector('[data-hadithgot]'), err = hadith.querySelector('[data-haditherr]'), yes = hadith.querySelector('[data-hadithyes]'), sure = hadith.querySelector('[name=h_ok]');
    var again = function () { sure.value = ''; got.hidden = true; yes.disabled = false; yes.textContent = 'نعم، هذا هو'; };
    var find = function () {
      var book = hadith.querySelector('[name=h_book]:checked'), no = hadith.querySelector('[name=h_number]').value.trim();
      again();
      if (!book || !no) { err.textContent = 'اختر الكتاب، واكتب رقم الحديث.'; return; }
      err.className = 'len'; err.textContent = 'نبحث عنه الآن…';
      fetch('/admin/hadith-text?book=' + encodeURIComponent(book.value) + '&number=' + encodeURIComponent(no), { credentials: 'same-origin' }).then(function (r) { return r.json(); }).then(function (d) {
        err.className = 'len over';
        if (d.error) { err.textContent = d.error; return; }
        err.textContent = ''; got.hidden = false;
        got.querySelector('[data-ht]').textContent = d.text; got.querySelector('[data-hn]').textContent = d.about;
        yes.focus();
      }).catch(function () { err.className = 'len over'; err.textContent = 'الموقع لا يرد الآن. ما كتبته باقٍ. حاول مرة أخرى بعد قليل.'; });
    };
    hadith.querySelector('[data-hadithfind]').addEventListener('click', find);
    hadith.querySelector('[name=h_number]').addEventListener('keydown', function (e) { if (e.key === 'Enter') { e.preventDefault(); find(); } });
    all('[name=h_book],[name=h_number]', hadith).forEach(function (f) { f.addEventListener('input', again); });
    yes.addEventListener('click', function () { sure.value = '1'; yes.textContent = 'اخترت هذا الحديث'; yes.disabled = true; });
  });

  // ---- where a new text comes from
  var origin = function () { all('[name=origin]').forEach(function (r) { all('[data-origin="' + r.value + '"]').forEach(function (d) { d.hidden = d.disabled = !r.checked; }); }); };
  all('[name=origin]').forEach(function (r) { r.addEventListener('change', origin); }); origin();

  // ---- a benefit comes before the prayer, a dhikr after it: choosing from one side leaves the other
  all('[data-apart]').forEach(function (box) {
    box.addEventListener('change', function (e) {
      var side = function (f) { return f.value === 'before' || f.value === 'at'; };
      if (e.target.checked) all('input', box).forEach(function (f) { if (side(f) !== side(e.target)) f.checked = false; });
    });
  });

  // ---- the same words inside the post follow the correction
  var words = doc.querySelector('[data-inpost]'), post = doc.querySelector('[name=full_post]');
  if (words && post) {
    var last = words.value.trim();
    words.addEventListener('input', function () {
      var now = words.value.trim();
      if (now.length > 2 && last.length > 2 && post.value.indexOf(last) >= 0) { post.value = post.value.replace(last, function () { return now; }); last = now; doc.querySelector('[data-inpostsaid]').hidden = false; }
    });
  }

  // ---- one question on a page
  var steps = all('.step');
  if (steps.length > 1) {
    var at = 0;
    var go = function (n, focus) {
      at = Math.max(0, Math.min(steps.length - 1, n));
      steps.forEach(function (s, i) { s.hidden = i !== at; });
      all('[data-stepno]').forEach(function (e) { e.textContent = 'السؤال ' + digits(at + 1) + ' من ' + digits(steps.length); });
      if (focus) { var h = steps[at].querySelector('h2'); if (h) h.focus(); window.scrollTo(0, 0); }
    };
    all('[data-next]').forEach(function (b) {
      b.hidden = false;
      b.addEventListener('click', function () {
        var need = all('[data-need]', steps[at]).filter(function (f) { return !f.closest('[hidden]') && f.value.trim() === ''; })[0], e = steps[at].querySelector('[data-steperr]');
        if (need) { e.textContent = need.dataset.need; need.focus(); return; }
        var shown = function (q) { return all(q, steps[at]).filter(function (f) { return !f.closest('[hidden]'); }); };
        if (shown('[name=h_ok]').some(function (f) { return f.value !== '1'; })) { e.textContent = 'اختر الكتاب والرقم، ثم اضغط «اعرض الحديث»، ثم «نعم، هذا هو».'; return; }
        if (shown('[name=surah]').length && !shown('[data-ayahshow]').length) { e.textContent = 'اختر السورة، واكتب رقم الآية.'; return; }
        if (shown('[name="moments[]"]').length && !shown('[name="moments[]"]:checked').length) { e.textContent = 'اختر وقتًا واحدًا على الأقل.'; return; }
        e.textContent = '';
        var words = steps[at].querySelector('[data-similar]');
        if (words && words.value.trim() !== words.dataset.asked) {
          words.dataset.asked = words.value.trim();
          fetch('/admin/similar?q=' + encodeURIComponent(words.value.trim()), { credentials: 'same-origin' }).then(function (r) { return r.json(); }).then(function (d) {
            var box = doc.querySelector('[data-similarbox]');
            if (!d.length) { go(at + 1, true); return; }
            box.hidden = false; var list = box.querySelector('[data-similarlist]'); list.textContent = '';
            d.forEach(function (x) { var p = doc.createElement('p'); p.className = 'read post'; p.textContent = x; list.appendChild(p); });
            box.scrollIntoView({ block: 'nearest' });
          }).catch(function () { go(at + 1, true); });
          return;
        }
        go(at + 1, true);
      });
    });
    // Enter in a field goes to the next question; it does not send an unfinished form.
    all('.step input').forEach(function (f) { f.addEventListener('keydown', function (e) { if (e.key !== 'Enter' || e.defaultPrevented) return; e.preventDefault(); var n = f.closest('.step').querySelector('[data-next]'); if (n) n.click(); }); });
    all('[data-prev]').forEach(function (b) { b.hidden = false; b.addEventListener('click', function () { go(at - 1, true); }); });
    go(0, false);
  }
  if (form && bring) bring();
  // A field is as high as its words.
  all('textarea').forEach(function (t) {
    var fit = function () { if (!t.offsetParent) return; t.style.height = 'auto'; t.style.height = t.scrollHeight + 4 + 'px'; };
    t.addEventListener('input', fit); fit(); if (t.closest('details')) t.closest('details').addEventListener('toggle', fit);
  });
  all('[data-file]').forEach(function (f) { f.addEventListener('change', function () { doc.querySelector('[data-filename]').textContent = f.files.length ? 'اخترت الصورة' : ''; }); });
  all('[data-print]').forEach(function (b) { b.addEventListener('click', function () { window.print(); }); });
  // A choice among the questions leaves the page where it stands.
  var asked = doc.querySelector('[data-questions]');
  if (asked) {
    try { var y = sessionStorage.getItem('wdk-y'); sessionStorage.removeItem('wdk-y'); if (y !== null && !location.hash) window.scrollTo(0, +y); } catch (e) {}
    asked.addEventListener('click', function (e) { if (e.target.closest('a')) try { sessionStorage.setItem('wdk-y', String(window.scrollY)); } catch (x) {} });
  }
  // A card that was opened from a list is in the same place on the way back.
  if (location.hash.indexOf('#c-') === 0) { var c = doc.getElementById(location.hash.slice(1)); if (c) c.focus(); }
})();
