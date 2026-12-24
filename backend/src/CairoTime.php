<?php
declare(strict_types=1);

namespace Wadhakkir;

use DateTimeImmutable;
use DateTimeZone;

/**
 * Dashboard times. The database and the API stay in UTC; the owner reads and types Cairo time.
 * The zone database decides between UTC+2 and UTC+3, so Egypt's summer time needs no code here.
 */
final class CairoTime
{
    private const DAYS = ['الأحد', 'الاثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة', 'السبت'];
    private const MONTHS = ['يناير', 'فبراير', 'مارس', 'أبريل', 'مايو', 'يونيو', 'يوليو', 'أغسطس', 'سبتمبر', 'أكتوبر', 'نوفمبر', 'ديسمبر'];

    private static function zone(): DateTimeZone
    {
        return new DateTimeZone('Africa/Cairo');
    }

    /** «اليوم ٩:٤٥ م», «أمس ٩:٤٥ م», «غدًا ٩:٤٥ م», otherwise «الخميس ٢٤ ديسمبر، ٩:٤٥ م» (with the year when it is another one). */
    public static function show(?string $utc, ?int $now = null): string
    {
        $utc = str_replace(['T', 'Z'], [' ', ''], trim((string) $utc));
        if ($utc === '' || ($ts = strtotime($utc . ' UTC')) === false) {
            return '—';
        }
        $at = (new DateTimeImmutable('@' . $ts))->setTimezone(self::zone());
        $today = (new DateTimeImmutable('@' . ($now ?? time())))->setTimezone(self::zone());
        $time = TemplateRenderer::digits((int) $at->format('g')) . ':' . self::digits($at->format('i')) . ($at->format('a') === 'am' ? ' ص' : ' م');
        foreach (['اليوم' => 'today', 'أمس' => '-1 day', 'غدًا' => '+1 day'] as $word => $shift) {
            if ($at->format('Y-m-d') === $today->modify($shift)->format('Y-m-d')) {
                return $word . ' ' . $time;
            }
        }
        return self::DAYS[(int) $at->format('w')] . ' ' . self::digits($at->format('j')) . ' ' . self::MONTHS[(int) $at->format('n') - 1]
            . ($at->format('Y') === $today->format('Y') ? '' : ' ' . self::digits($at->format('Y'))) . '، ' . $time;
    }

    /** A dashboard date-time field (Cairo wall clock) as UTC "Y-m-d H:i:s"; null when empty. */
    public static function toUtc(?string $local, string $label): ?string
    {
        $local = str_replace('T', ' ', trim((string) $local));
        if ($local === '') {
            return null;
        }
        $format = preg_match('/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/', $local) ? '!Y-m-d H:i' : '!Y-m-d H:i:s';
        $at = DateTimeImmutable::createFromFormat($format, $local, self::zone());
        $errors = DateTimeImmutable::getLastErrors();
        if ($at === false || ($errors && ($errors['warning_count'] || $errors['error_count']))) {
            throw new ValidationError("$label: اختر اليوم والساعة من الخانة.");
        }
        return $at->setTimezone(new DateTimeZone('UTC'))->format('Y-m-d H:i:s');
    }

    private static function digits(string $s): string
    {
        return strtr($s, ['0' => '٠', '1' => '١', '2' => '٢', '3' => '٣', '4' => '٤', '5' => '٥', '6' => '٦', '7' => '٧', '8' => '٨', '9' => '٩']);
    }
}
