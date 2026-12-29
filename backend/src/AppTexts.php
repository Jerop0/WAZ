<?php
declare(strict_types=1);

namespace Wadhakkir;

/**
 * The texts that are only inside the app: the chapters of the adhkar, the lessons of fasting and a few more. The files of
 * data/app are the app's own (bin/copy-app-texts.php). The server cannot change them on the phones; a correction is kept as a
 * proposal for the next version of the app.
 */
final class AppTexts
{
    /** @var array<string,array<string,array<string,mixed>>>|null */
    private static $all;

    private static function file(string $name): array
    {
        return json_decode((string) file_get_contents(__DIR__ . '/../data/app/' . $name), true) ?: [];
    }

    /** @return array<string,array<string,array<string,mixed>>> type => id => {title, parts: list of {key, label, kind, text, reference}, sources} */
    public static function all(): array
    {
        if (self::$all === null) {
            self::$all = ['dhikr' => self::chapters(), 'fasting' => self::lessons(), 'other' => self::others()];
        }
        return self::$all;
    }

    private static function part(string $key, string $label, string $kind, string $text, string $reference = ''): array
    {
        return ['key' => $key, 'label' => $label, 'kind' => $kind, 'text' => $text, 'reference' => $reference];
    }

    private static function chapters(): array
    {
        $meanings = [];
        foreach (self::file('adhkar_meanings.json')['items'] as $m) {
            $meanings[(int) $m['ref']] = (string) $m['meaningAr'];
        }
        $virtues = [];
        foreach (self::file('adhkar_benefits.json') as $b) {
            $virtues[(int) substr((string) $b['adhkarId'], 5)][(string) $b['benefitAr'] . '|' . $b['sourceAr']] = $b;
        }
        // The daily lists of the app write some adhkar a little differently from the book: both are read by people.
        $daily = [];
        foreach (self::file('adhkar_adhkar.json') as $section) {
            foreach ($section['items'] as $i) {
                $daily[(int) $i['ref']][] = [(string) $section['title'], $i];
            }
        }
        $out = [];
        foreach (self::file('adhkar_hisn_full.json') as $c) {
            $parts = [];
            $sources = [['kind' => 'scholar', 'text' => '', 'reference' => 'حصن المسلم', 'grade' => '', 'link' => '', 'book' => 'حصن المسلم', 'page' => '', 'number' => (string) $c['hisnId']]];
            foreach ([['occasion', 'وقته', 'occasionAr', ''], ['meaning', 'معنى الباب', 'meaningAr', 'meaningSource']] as [$key, $label, $from, $ref]) {
                if (trim((string) ($c[$from] ?? '')) !== '') {
                    $parts[] = self::part($key, $label, 'plain', (string) $c[$from], $ref === '' ? '' : (string) ($c[$ref] ?? ''));
                }
            }
            foreach ($c['items'] as $i) {
                $n = (int) $i['ref'];
                $no = TemplateRenderer::digits($n);
                $said = function (array $x): string { return (int) $x['count'] > 1 ? 'يُقال ' . TemplateRenderer::digits((int) $x['count']) . ' مرات' : ''; };
                $note = function (array $x) use ($said): string { return implode(' · ', array_filter([$said($x), trim((string) ($x['countNote'] ?? ''))])); };
                $parts[] = self::part("dhikr_$n", "الذكر $no", 'plain', (string) $i['text'], $note($i));
                foreach ($daily[$n] ?? [] as $k => [$list, $d]) {
                    if ($d['text'] !== $i['text'] || $note($d) !== $note($i)) {
                        $parts[] = self::part("daily_{$n}_$k", "الذكر $no كما يظهر في «{$list}»", 'plain', (string) $d['text'], $note($d));
                    }
                }
                if (isset($meanings[$n])) {
                    $parts[] = self::part("means_$n", "معنى الذكر $no", 'plain', $meanings[$n]);
                }
                $k = 0;
                foreach ($virtues[$n] ?? [] as $b) {
                    $parts[] = self::part("virtue_{$n}_" . $k++, "فضل الذكر $no", 'hadith', (string) $b['benefitAr'], $b['sourceAr'] . ' · ' . $b['narratorAr'] . ' · ' . $b['gradingAr']);
                    $sources[] = ['kind' => 'hadith', 'text' => (string) $b['benefitAr'], 'reference' => (string) $b['sourceAr'], 'grade' => (string) $b['gradingAr'], 'link' => '',
                        'book' => (string) $b['collectionAr'], 'page' => '', 'number' => (string) $b['hadithNumber'], 'narrator' => (string) $b['narratorAr']];
                }
            }
            $out[(string) $c['id']] = ['title' => (string) $c['title'], 'parts' => $parts, 'sources' => $sources, 'when' => 'في الأذكار'];
        }
        return $out;
    }

    private static function lessons(): array
    {
        $out = [];
        $guide = self::file('fasting_guide.json');
        foreach (['secrets' => ['secret', 'أسرار الصيام'], 'rules' => ['rule', 'قواعد الصيام']] as $list => [$name, $where]) {
            foreach ($guide[$list] as $i => $l) {
                $e = $l['evidence'];
                $quran = $e['type'] === 'quran';
                $out[$name . '_' . ($i + 1)] = [
                    'title' => (string) $l['titleAr'], 'when' => 'في الصيام: ' . $where,
                    'parts' => [self::part('text', 'النص', 'plain', (string) $l['textAr']),
                        self::part('evidence', 'الدليل', $quran ? 'ayah' : 'hadith', (string) $e['textAr'], (string) $e['citationAr'])],
                    'sources' => [self::cited($quran ? 'quran' : 'hadith', (string) $e['textAr'], (string) $e['citationAr'])],
                ];
            }
        }
        return $out;
    }

    private static function cited(string $kind, string $text, string $citation, string $grade = ''): array
    {
        $digits = strtr($citation, array_combine(['٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'], range(0, 9)));
        preg_match('/^(.+?)[،:]\s*(?:رقم\s*)?(\d+)/u', $digits, $m);
        return ['kind' => $kind, 'text' => $text, 'reference' => $citation, 'grade' => $grade, 'link' => '', 'book' => $kind === 'hadith' ? trim($m[1] ?? '') : '', 'page' => '', 'number' => $m[2] ?? ''];
    }

    /** What stands in none of the groups the owner named: the narrations of the fasting page, the kinds of hadith, the lessons of prayer. */
    private static function others(): array
    {
        $out = [];
        $guide = self::file('fasting_guide.json');
        $out['fasting_note'] = ['title' => 'تنبيه في آخر قواعد الصيام', 'when' => 'في الصيام', 'parts' => [self::part('text', 'النص', 'plain', (string) $guide['noteAr'])], 'sources' => []];
        foreach (self::file('fasting_sources.json')['records'] as $r) {
            $ref = $r['collectionAr'] . '، رقم ' . TemplateRenderer::digits((int) $r['number']);
            $out['fasting_' . $r['id']] = ['title' => 'حديث في الصيام: ' . $ref, 'when' => 'في الصيام',
                'parts' => [self::part('text', 'الحديث', 'hadith', (string) $r['quoteAr'], $ref . ' · ' . $r['narratorAr'] . ' · ' . $r['gradeAr'])],
                'sources' => [['narrator' => (string) $r['narratorAr']] + self::cited('hadith', (string) $r['quoteAr'], $ref, (string) $r['gradeAr'])]];
        }
        $types = self::file('hadith_types.json');
        $out['hadith_types_note'] = ['title' => 'مقدمة «أنواع الحديث»', 'when' => 'في الأحاديث', 'parts' => [self::part('text', 'النص', 'plain', (string) $types['noteAr'])], 'sources' => []];
        foreach ($types['types'] as $i => $t) {
            $out['hadith_type_' . ($i + 1)] = ['title' => 'أنواع الحديث: ' . $t['type'], 'when' => 'في الأحاديث',
                'parts' => [self::part('text', 'بكلام بسيط', 'plain', (string) $t['plainAr']), self::part('quote', 'نص الكتاب', 'quote', (string) $t['quoteAr'], (string) $t['source'])],
                'sources' => [['kind' => 'scholar', 'text' => (string) $t['quoteAr'], 'reference' => (string) $t['source'], 'grade' => '', 'link' => '', 'book' => (string) $t['source'], 'page' => '', 'number' => '']]];
        }
        foreach (self::file('prayer_learning_lessons.json') as $l) {
            $parts = [self::part('note', 'المقدمة', 'plain', (string) $l['note'], (string) $l['school'])];
            foreach ($l['items'] as $i => $item) {
                $parts[] = self::part("item_$i", 'البند ' . TemplateRenderer::digits($i + 1), 'plain', (string) $item);
            }
            $out[(string) $l['id']] = ['title' => (string) $l['title'], 'when' => 'في تعلّم الصلاة', 'parts' => $parts,
                'sources' => [['kind' => 'scholar', 'text' => '', 'reference' => (string) $l['source'], 'grade' => '', 'link' => '', 'book' => '', 'page' => '', 'number' => '']]];
        }
        return $out;
    }
}
