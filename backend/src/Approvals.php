<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * Who approved which text, and what was reported as wrong. An approval is one press by one signed-in person on the one text he
 * has in front of him: nothing in this class approves more than one, and nothing calls it but the page of that text.
 *
 * Rows are only added. A decision is bound to the fingerprint of everything people read of the text, so any later change, also
 * one by an import or an update of the app, makes the text «لم توافق بعد» again.
 */
final class Approvals
{
    public const CHECKS = ['read' => 'قرأته كاملًا', 'source' => 'المصدر صحيح', 'wording' => 'الصياغة سليمة'];
    public const NO_SOURCE_CHECK = 'ليس فيه آية أو حديث أو قول بلا مصدر';
    public const WRONG = ['words' => 'في الكلام خطأ', 'source' => 'في المصدر خطأ', 'meaning' => 'المعنى غير صحيح', 'place' => 'لا يناسب وقته أو مكانه', 'other' => 'شيء آخر'];
    public const NEEDS_SCHOLAR = 'حُفظت موافقتك. ولأن فيه آية أو حديثًا، يظهر التعديل للناس بعد موافقة المراجع الشرعي.';
    private const SWITCH = 'only_approved';

    /** @var PDO */
    private $pdo;
    /** @var TextBook */
    private $book;
    /** @var LineBook */
    private $lines;
    /** @var Editorial */
    private $ed;
    /** @var ContentService */
    private $content;
    /** @var ContentLifecycle */
    private $life;
    /** @var DashboardState */
    private $state;

    public function __construct(PDO $pdo, TextBook $book, LineBook $lines, Editorial $ed, ContentService $content, ContentLifecycle $life)
    {
        $this->pdo = $pdo;
        $this->book = $book;
        $this->lines = $lines;
        $this->ed = $ed;
        $this->content = $content;
        $this->life = $life;
        $this->state = new DashboardState($pdo);
    }

    // ---- deciding -------------------------------------------------------------------------------

    /**
     * Approves the text whose fingerprint the person had on his page. A corrected text becomes public in the same step, unless it
     * changed an ayah, a hadith or a scholar's words and the person is not the scholar. A hidden text stays hidden.
     *
     * @param array<int|string,mixed> $checks the three of [CHECKS], as names or as name => value
     * @return array{result:string,message:string} ok | changed | needs_scholar
     */
    public function approve(string $type, string $id, string $fingerprint, array $checks, int $account): array
    {
        $who = $this->person($account, ['admin', 'scholar'], 'الموافقة للمدير والمراجع الشرعي فقط.');
        $given = [];
        foreach ($checks as $k => $v) {
            $given[] = is_int($k) ? (string) $v : ($v ? (string) $k : '');
        }
        if (array_diff(array_keys(self::CHECKS), $given)) {
            throw new ValidationError('ضع العلامات الثلاث أولًا: بعد أن تقرأ الكلام كاملًا، وترى مصدره، وتطمئن إلى صياغته.');
        }
        return $this->content->transaction(function () use ($type, $id, $fingerprint, $who): array {
            $t = $this->locked($type, $id);
            if (!hash_equals($t['fingerprint'], $fingerprint)) {
                return ['result' => 'changed', 'message' => 'تغيّر هذا الكلام بعد أن فتحته. اقرأ الكلام الجديد، ثم وافق عليه.'];
            }
            $scholar = $who['role'] === 'scholar';
            $waits = !$this->makePublic($t, $who, $scholar);
            $this->add($t, 'approved', $who, ['checks' => implode(',', array_keys(self::CHECKS)), 'waits' => $waits ? 1 : 0]);
            return $waits ? ['result' => 'needs_scholar', 'message' => self::NEEDS_SCHOLAR] : ['result' => 'ok', 'message' => 'وافقت عليه'];
        });
    }

    /** «فيه خطأ». With [hide] the text is taken away from people at once, where the server can do that. @return array{hidden:bool} */
    public function mistake(string $type, string $id, string $wrong, string $note, bool $hide, int $account): array
    {
        $who = $this->person($account, ['admin', 'scholar', 'editor'], 'هذا الحساب لا يراجع النصوص.');
        $wrong = Validation::oneOf($wrong, array_keys(self::WRONG), 'ما الخطأ؟');
        $note = Validation::text($note, 'الملاحظة', 0, 2000);
        return $this->content->transaction(function () use ($type, $id, $wrong, $note, $hide, $who): array {
            $t = $this->locked($type, $id);
            $hidden = $hide && $t['shown'] && self::canHide($t);
            if ($hidden) {
                if ($who['role'] === 'editor') {
                    throw new ValidationError('إيقاف ظهور نص للمدير والمراجع الشرعي فقط. أرسل الخطأ دون إيقافه.');
                }
                $this->setShown($t, false, (int) $who['id']);
            }
            $this->add($t, 'mistake', $who, ['wrong' => $wrong, 'note' => $note, 'hid' => $hidden ? 1 : 0]);
            return ['hidden' => $hidden];
        });
    }

    /** «تراجع» and «ألغِ الموافقة»: the text is «لم توافق بعد» again. What became public stays public. */
    public function undo(string $type, string $id, int $account): void
    {
        $who = $this->person($account, ['admin', 'scholar', 'editor'], 'هذا الحساب لا يراجع النصوص.');
        $this->content->transaction(function () use ($type, $id, $who): void {
            $t = $this->locked($type, $id);
            $last = $this->last($type, $id);
            if ($last === null || !in_array($last['state'], ['approved', 'mistake'], true)) {
                return;
            }
            if ($last['state'] === 'approved' && $who['role'] === 'editor') {
                throw new ValidationError('إلغاء الموافقة للمدير والمراجع الشرعي فقط.');
            }
            $this->add($t, 'undone', $who);
        });
    }

    /** «تم إصلاحه», in the owner's list of mistakes. */
    public function fixed(string $type, string $id, int $account): void
    {
        $who = $this->person($account, ['admin'], 'هذه القائمة لصاحب التطبيق.');
        $this->content->transaction(function () use ($type, $id, $who): void {
            $t = $this->locked($type, $id);
            $last = $this->last($type, $id);
            if ($last !== null && $last['state'] === 'mistake') {
                $this->add($t, 'fixed', $who);
            }
        });
    }

    // ---- reading --------------------------------------------------------------------------------

    /** Every reported mistake that is not marked as fixed, newest first, also when the text was corrected since. @return array<int,array<string,mixed>> */
    public function mistakes(): array
    {
        $out = [];
        $rows = $this->pdo->query("SELECT a.* FROM text_approvals a JOIN (SELECT MAX(id) id FROM text_approvals GROUP BY text_type, text_id) m ON m.id = a.id WHERE a.state = 'mistake' ORDER BY a.id DESC")->fetchAll();
        foreach ($rows as $r) {
            $t = $this->book->get($r['text_type'], $r['text_id']);
            if ($t !== null) {
                $out[] = ['text' => $t, 'wrong' => $r['wrong'], 'wrongLabel' => self::WRONG[$r['wrong']] ?? '', 'note' => $r['note'], 'hidden' => (bool) $r['hid'],
                    'by' => $r['account_name'], 'at' => $r['created_at'], 'corrected' => $r['fingerprint'] !== $t['fingerprint']];
            }
        }
        return $out;
    }

    /** How many texts the account approved since midnight in Cairo and did not take back. */
    public function today(int $account): int
    {
        $midnight = (new \DateTimeImmutable('now', new \DateTimeZone('Africa/Cairo')))->setTime(0, 0)->setTimezone(new \DateTimeZone('UTC'))->format('Y-m-d H:i:s');
        $st = $this->pdo->prepare("SELECT COUNT(*) FROM text_approvals a JOIN (SELECT MAX(id) id FROM text_approvals GROUP BY text_type, text_id) m ON m.id = a.id
            WHERE a.state = 'approved' AND a.account_id = ? AND a.created_at >= ?");
        $st->execute([$account, $midnight]);
        return (int) $st->fetchColumn();
    }

    /** @return array<int,array<string,mixed>> newest first */
    public function history(string $type, string $id): array
    {
        $st = $this->pdo->prepare('SELECT state, fingerprint, checks, wrong, note, hid, waits, account_name, account_role, created_at FROM text_approvals WHERE text_type = ? AND text_id = ? ORDER BY id DESC');
        $st->execute([$type, $id]);
        return $st->fetchAll();
    }

    // ---- showing and hiding ---------------------------------------------------------------------

    /** The server decides whether people see lines, posts of the dashboard and hadiths; not the long posts and texts inside the app. */
    public static function canHide(array $t): bool
    {
        return $t['type'] === 'line' ? $t['lineType'] !== '' : ($t['type'] === 'post' || ($t['type'] === 'hadith' && $t['editable']));
    }

    /** Needs no approval, except for a text that people never had. */
    public function show(string $type, string $id, bool $on, int $account): void
    {
        $who = $this->person($account, ['admin', 'scholar'], 'الإظهار والإيقاف للمدير والمراجع الشرعي فقط.');
        $this->content->transaction(function () use ($type, $id, $on, $who): void {
            $t = $this->locked($type, $id);
            if (!self::canHide($t)) {
                throw new ValidationError('هذا الكلام داخل التطبيق نفسه، ولا يُوقف من هنا. اكتب «فيه خطأ» ليصلحه صاحب التطبيق.');
            }
            if ($on && $t['isNew']) {
                throw new ValidationError('هذا كلام جديد. يظهر للناس بعد أن توافق عليه.');
            }
            if ($t['shown'] !== $on) {
                $this->setShown($t, $on, (int) $who['id']);
            }
        });
    }

    private function setShown(array $t, bool $on, int $uid): void
    {
        if ($t['type'] === 'line') {
            $this->lines->switchLine($t['id'], $on, $uid);
        } elseif ($t['type'] === 'post') {
            if ($on && $t['pending'] && $t['state'] !== 'approved') {
                throw new ValidationError('عُدّل هذا الكلام وهو متوقف. وافق على الكلام الجديد أولًا، ثم أظهره.');
            }
            $on ? $this->life->publishPost($t['id'], $uid, 'إظهار', false) : $this->life->unpublishPost($t['id'], $uid);
        } else {
            if ($on && $t['pending'] && $t['state'] !== 'approved') {
                throw new ValidationError('عُدّل هذا الكلام وهو متوقف. وافق على الكلام الجديد أولًا، ثم أظهره.');
            }
            $on ? $this->content->publishHadith($t['id'], $uid) : $this->content->archiveHadith($t['id'], $uid);
        }
        $this->book->forget();
    }

    // ---- «أظهر للناس ما وافقت عليه فقط» -----------------------------------------------------------

    public function onlyApproved(): bool
    {
        return $this->state->get(0, self::SWITCH) === '1';
    }

    /**
     * What the switch would do: how many texts would go from each group, and why it is refused, if it is. Posts and hadiths reach
     * the phones through their log of changes, which cannot be filtered without breaking it, so the switch covers the lines only.
     *
     * @return array{gone:array<string,array{label:string,count:int}>,refused:array<int,string>,covers:string}
     */
    public function onlyApprovedPreview(): array
    {
        $ok = $this->approvedPrints();
        $gone = [];
        foreach ($this->book->all() as $t) {
            $lines = $t['type'] === 'line' && $t['lineType'] !== '';
            $gone[$t['group']] = $gone[$t['group']] ?? ['label' => $t['groupLabel'], 'count' => 0];
            if ($lines && $t['shown'] && !$this->allowed($ok, $t['id'], $this->lines->all()[$t['id']]['live'])) {
                $gone[$t['group']]['count']++;
            }
        }
        $refused = [];
        foreach (array_keys(LineBook::MOMENTS) as $m) {
            foreach (in_array($m, ['morning', 'evening'], true) ? [''] : array_keys(EditorialSchema::PRAYERS) as $p) {
                foreach (['niyyah', 'faidah', 'name'] as $s) {
                    $left = count(array_filter($this->lines->candidates($s, $m, $p), function ($l) use ($ok) { return $this->allowed($ok, $l['id'], $l['live']); }));
                    if ($left < 2) {
                        $refused[] = LineBook::title($m, $p) . ': «' . LineBook::SECTIONS[$s] . '» يبقى له ' . TemplateRenderer::digits($left) . '، ولا بد من ٢ على الأقل.';
                    }
                }
            }
        }
        return ['gone' => $gone, 'refused' => $refused, 'covers' => 'يشمل هذا سطور الإشعارات. المنشورات والأحاديث تبقى كما هي.'];
    }

    public function setOnlyApproved(bool $on, int $account): void
    {
        $who = $this->person($account, ['admin'], 'هذا الاختيار لصاحب التطبيق فقط.');
        if ($on) {
            $refused = $this->onlyApprovedPreview()['refused'];
            if ($refused) {
                throw new ValidationError('لا يمكن تشغيله الآن، لأن أوقاتًا ستبقى بلا نصوص كافية. ' . implode(' ', array_slice($refused, 0, 3)));
            }
        }
        // The phones ask for the lines by the fingerprint of the answer, so no revision moves: off again means the same bytes as before.
        $this->content->transaction(function () use ($on, $who): void {
            $this->state->set(0, self::SWITCH, $on ? '1' : '0');
            $this->content->audit((int) $who['id'], $on ? 'approved_only.on' : 'approved_only.off', 'worship', '', null);
        });
        $this->applySwitch();
    }

    /** Called once for each request, before the lines are read for the phones. With the switch off nothing at all is different. */
    public function applySwitch(?LineBook $lines = null): void
    {
        $prints = null;
        ($lines ?? $this->lines)->limitTo(!$this->onlyApproved() ? null : function (string $id, array $live) use (&$prints): bool {
            $prints = $prints ?? $this->approvedPrints();
            return $this->allowed($prints, $id, $live);
        });
    }

    /** @return array<string,string> line id => the fingerprint that is approved now */
    private function approvedPrints(): array
    {
        return $this->pdo->query("SELECT a.text_id, a.fingerprint FROM text_approvals a JOIN (SELECT MAX(id) id FROM text_approvals WHERE text_type = 'line' GROUP BY text_id) m ON m.id = a.id WHERE a.state = 'approved'")
            ->fetchAll(PDO::FETCH_KEY_PAIR);
    }

    /** @param array<string,mixed>|null $live */
    private function allowed(array $prints, string $id, ?array $live): bool
    {
        return $live !== null && isset($prints[$id]) && $prints[$id] === TextBook::lineFingerprint($live);
    }

    // ---- internals ------------------------------------------------------------------------------

    /** @param array<int,string> $roles @return array<string,mixed> */
    private function person(int $account, array $roles, string $refusal): array
    {
        $st = $this->pdo->prepare('SELECT id, display_name, role, active FROM editor_accounts WHERE id = ?');
        $st->execute([$account]);
        $r = $st->fetch();
        if (!$r || !(int) $r['active'] || !in_array($r['role'], $roles, true)) {
            throw new ValidationError($refusal);
        }
        return $r;
    }

    /** The text as it is now, with its row locked so that nobody changes it before the decision is written. */
    private function locked(string $type, string $id): array
    {
        $type === 'line' ? $this->ed->row($id, true) : ($type === 'post' ? $this->content->postRow($id, true) : ($type === 'hadith' ? $this->content->hadithRow($id, true) : null));
        $this->book->forget();
        $t = $this->book->get($type, $id);
        if ($t === null) {
            throw new ValidationError('هذا الكلام لم يعد موجودًا.');
        }
        return $t;
    }

    /** @return array<string,mixed>|null */
    private function last(string $type, string $id): ?array
    {
        return $this->history($type, $id)[0] ?? null;
    }

    /** @param array<string,mixed> $more */
    private function add(array $t, string $state, array $who, array $more = []): void
    {
        $more += ['checks' => '', 'wrong' => '', 'note' => '', 'hid' => 0, 'waits' => 0];
        $this->pdo->prepare('INSERT INTO text_approvals (text_type, text_id, state, fingerprint, checks, wrong, note, waits, hid, account_id, account_name, account_role, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)')
            ->execute([$t['type'], $t['id'], $state, $t['fingerprint'], $more['checks'], $more['wrong'], $more['note'], $more['waits'], $more['hid'], $who['id'], $who['display_name'], $who['role'], gmdate('Y-m-d H:i:s')]);
        $this->content->audit((int) $who['id'], 'text.' . $state, $t['type'], $t['id'], mb_substr($t['title'], 0, 120, 'UTF-8'));
        $this->book->forget();
    }

    /** Gives people the text that is being approved. @return bool false when it must wait for the scholar */
    private function makePublic(array $t, array $who, bool $scholar): bool
    {
        if ($t['type'] === 'line') {
            return $this->lineToPublic($t, $who, $scholar);
        }
        if (!$t['pending'] || $t['nextVersionOnly'] || !in_array($t['type'], ['post', 'hadith'], true)) {
            return true;
        }
        $sacred = $t['type'] === 'post' ? $this->postTouchesSacred($t['id']) : $this->hadithTouchesSacred($t['id']);
        if ($sacred && !$scholar) {
            return false;
        }
        if ($t['shown'] || $t['isNew']) {
            $t['type'] === 'post' ? $this->life->publishPost($t['id'], (int) $who['id'], 'موافقة', false) : $this->content->publishHadith($t['id'], (int) $who['id']);
        }
        return true;
    }

    private function lineToPublic(array $t, array $who, bool $scholar): bool
    {
        $row = $this->ed->row($t['id']);
        if ($row === null) {
            return true; // a line that is only in the app's file: people have exactly this text
        }
        $l = $this->lines->all()[$t['id']];
        $data = $row['data'];
        $may = $scholar || Editorial::isReviewed($data) || ($this->lines->ownerMayPublish($l) && !self::evidenceChanged($l));
        // The name of the account, never a name typed into a field.
        if ($scholar || !Editorial::isReviewed($data)) {
            $data['review_state'] = $scholar ? 'scholar_reviewed' : 'editor_checked';
            $data['reviewer'] = (string) $who['display_name'];
            $data['reviewed_at'] = gmdate('Y-m-d');
            $this->ed->save($t['id'], $data, (int) $who['id'], (int) $row['version']);
        }
        if (!$t['pending']) {
            return true;
        }
        if (!$may) {
            return false;
        }
        $off = $t['isNew'] ? $this->state->get(0, 'start_hidden:' . $t['id']) === '1' : !$t['shown'];
        if ($t['lineType'] === '') {
            $this->ed->publishLine($t['id'], (int) $who['id']);
        } else {
            $this->lines->publish($t['id'], (int) $who['id']);
            if ($off) {
                $this->lines->switchLine($t['id'], false, (int) $who['id']); // publishing a line switches it on
            }
        }
        return true;
    }

    /** A line in our own words may still stand on an ayah or a hadith, named among its sources and quoted in its post. */
    private static function evidenceChanged(array $l): bool
    {
        $of = function (?array $item): array { return $item === null ? [[], []] : [array_map(function ($s) { return [$s['citation'] ?? '', $s['grade'] ?? '']; }, $item['sources']), self::quoted($item['fullPost'])]; };
        return $of($l['live']) !== $of($l['work']);
    }

    /** The quoted words of a text: what stands between ﴿ ﴾ or « ». @return array<int,string> */
    public static function quoted(string $text): array
    {
        preg_match_all('/﴿[^﴾]*﴾|«[^»]*»/u', $text, $m);
        return $m[0];
    }

    private function postTouchesSacred(string $id): bool
    {
        $work = TextBook::postWork($this->content->postRow($id));
        $of = function (array $p): array { return [self::quoted($p['title'] . "\n" . $p['body']), (string) $p['source'], (string) $p['author'], (string) $p['reference_text'], (string) $p['grade']]; };
        $live = TextBook::livePosts($this->pdo, $id)[$id] ?? null;
        return $of($work) !== ($live === null ? [[], '', '', '', ''] : $of($live));
    }

    /** Only our own explanation may change without the scholar. */
    private function hadithTouchesSacred(string $id): bool
    {
        $h = $this->content->hadithRow($id);
        $st = $this->pdo->prepare("SELECT payload FROM content_changes WHERE entity_type = 'hadith' AND entity_id = ? AND operation = 'upsert' ORDER BY revision DESC LIMIT 1");
        $st->execute([$id]);
        $p = json_decode((string) $st->fetchColumn(), true);
        return !is_array($p) || [$p['collection'], (string) $p['number'], $p['text'], (string) $p['grade'], (string) $p['narrator']] !== [$h['collection'], (string) $h['number_text'], $h['text'], (string) $h['grade'], (string) $h['narrator']]
            || self::quoted((string) $p['explanation']) !== self::quoted((string) $h['explanation']);
    }
}
