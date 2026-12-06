<?php
declare(strict_types=1);

namespace Wadhakkir;

/** Reads KEY=VALUE configuration from a file kept outside the repository. Never logs values. */
final class Env
{
    /** @var array<string,string> */
    private $values;

    /** @param array<string,string> $values */
    public function __construct(array $values)
    {
        $this->values = $values;
    }

    public static function load(?string $path = null): self
    {
        $path = $path ?? (getenv('WADHAKKIR_ENV') ?: dirname(__DIR__, 2) . '/.env');
        if (!is_file($path) || !is_readable($path)) {
            throw new \RuntimeException('Configuration file not found. Set WADHAKKIR_ENV to the .env path.');
        }
        $values = [];
        foreach (file($path, FILE_IGNORE_NEW_LINES | FILE_SKIP_EMPTY_LINES) ?: [] as $line) {
            $line = trim($line);
            if ($line === '' || $line[0] === '#') {
                continue;
            }
            $eq = strpos($line, '=');
            if ($eq === false) {
                continue;
            }
            $key = trim(substr($line, 0, $eq));
            $val = trim(substr($line, $eq + 1));
            // Allow trailing "# comment" on unquoted values.
            if ($val !== '' && $val[0] !== '"' && $val[0] !== "'") {
                $hash = strpos($val, ' #');
                if ($hash !== false) {
                    $val = rtrim(substr($val, 0, $hash));
                }
            } elseif ($val !== '' && ($val[0] === '"' || $val[0] === "'") && substr($val, -1) === $val[0]) {
                $val = substr($val, 1, -1);
            }
            $values[$key] = $val;
        }
        return new self($values);
    }

    public function get(string $key, ?string $default = null): string
    {
        if (array_key_exists($key, $this->values)) {
            return $this->values[$key];
        }
        if ($default !== null) {
            return $default;
        }
        throw new \RuntimeException("Missing configuration key: $key");
    }

    public function int(string $key, int $default): int
    {
        return array_key_exists($key, $this->values) ? (int) $this->values[$key] : $default;
    }

    public function isLocal(): bool
    {
        return $this->get('APP_ENV', 'production') === 'local';
    }
}
