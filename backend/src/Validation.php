<?php
declare(strict_types=1);

namespace Wadhakkir;

/** Server-side validation. Nothing from a client is trusted, whatever the dashboard form already checked. */
final class Validation
{
    public const SECTIONS = ['POSTS', 'CHARACTER', 'INTENTION', 'PRAYER_LEARNING'];

    /** One Posts system: the former CHARACTER and INTENTION sections are topics inside POSTS. */
    public static function section($v): string
    {
        $s = self::oneOf(is_string($v) ? $v : null, self::SECTIONS, 'القسم');
        return in_array($s, ['CHARACTER', 'INTENTION'], true) ? 'POSTS' : $s;
    }
    public const TYPES = ['ARTICLE', 'QURAN_EXPLANATION', 'HADITH_EXPLANATION', 'VIDEO'];
    public const CATEGORIES = ['adhkar', 'prayer', 'hereafter', 'work_rizq', 'intention'];

    public static function topicId(string $v): string
    {
        $v = trim($v);
        if (!preg_match('/^[a-z0-9][a-z0-9_]{1,62}$/', $v)) {
            throw new ValidationError('اسم الموضوع الداخلي غير صالح. أعد فتح الصفحة وحاول مرة أخرى.');
        }
        return $v;
    }

    public static function text(?string $v, string $label, int $min, int $max): string
    {
        $v = trim((string) $v);
        $len = mb_strlen($v, 'UTF-8');
        if ($len < $min || $len > $max) {
            throw new ValidationError("$label: الطول يجب أن يكون بين $min و $max.");
        }
        if (preg_match('/[\x00-\x08\x0B\x0C\x0E-\x1F]/', $v)) {
            throw new ValidationError("$label: يحتوي على رموز غير مسموحة.");
        }
        return $v;
    }

    public static function optionalText(?string $v, string $label, int $max): ?string
    {
        $v = trim((string) $v);
        return $v === '' ? null : self::text($v, $label, 1, $max);
    }

    public static function oneOf(?string $v, array $allowed, string $label): string
    {
        $v = (string) $v;
        if (!in_array($v, $allowed, true)) {
            throw new ValidationError("$label: قيمة غير مسموحة.");
        }
        return $v;
    }

    public static function version(string $v): string
    {
        $v = trim($v);
        if (!preg_match('/^\d{1,3}\.\d{1,3}$/', $v)) {
            throw new ValidationError('رقم إصدار الموضوع بصيغة 1.0 أو 2.1.');
        }
        return $v;
    }

    /** @return string|null UTC "Y-m-d H:i:s" or null when empty */
    public static function optionalDate(?string $v, string $label): ?string
    {
        $v = trim((string) $v);
        if ($v === '') {
            return null;
        }
        $ts = strtotime($v . (preg_match('/(Z|[+-]\d{2}:?\d{2})$/', $v) ? '' : ' UTC'));
        if ($ts === false) {
            throw new ValidationError("$label: تاريخ غير صالح.");
        }
        return gmdate('Y-m-d H:i:s', $ts);
    }

    public static function optionalUrl(?string $v, string $label): ?string
    {
        $v = trim((string) $v);
        if ($v === '') {
            return null;
        }
        if (strlen($v) > 500 || !preg_match('#^https://[^\s]+$#i', $v) || filter_var($v, FILTER_VALIDATE_URL) === false) {
            throw new ValidationError("$label: يجب أن يكون رابط https صالحًا.");
        }
        return $v;
    }

    public static function email(string $v): string
    {
        $v = strtolower(trim($v));
        if (strlen($v) > 190 || filter_var($v, FILTER_VALIDATE_EMAIL) === false) {
            throw new ValidationError('بريد إلكتروني غير صالح.');
        }
        return $v;
    }

    public static function password(string $v): string
    {
        if (strlen($v) < 12) {
            throw new ValidationError('كلمة المرور يجب ألا تقل عن 12 حرفًا.');
        }
        return $v;
    }
}
