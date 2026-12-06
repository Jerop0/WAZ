<?php
declare(strict_types=1);

namespace Wadhakkir;

/** Immutable view of an HTTP request. Built from PHP globals in production and by hand in tests. */
final class Request
{
    /** @var string */
    public $method;
    /** @var string */
    public $path;
    /** @var array<string,string> */
    public $query;
    /** @var array<string,string> lower-case header names */
    public $headers;
    /** @var array<string,mixed> */
    public $post;
    /** @var array<string,mixed> */
    public $files;
    /** @var string */
    public $rawBody;
    /** @var string */
    public $ip;
    /** @var bool */
    public $https;

    /**
     * @param array<string,string> $query @param array<string,string> $headers
     * @param array<string,mixed> $post @param array<string,mixed> $files
     */
    public function __construct(string $method, string $path, array $query = [], array $headers = [], array $post = [], array $files = [], string $rawBody = '', string $ip = '0.0.0.0', bool $https = true)
    {
        $this->method = strtoupper($method);
        $this->path = $path;
        $this->query = $query;
        $this->headers = array_change_key_case($headers, CASE_LOWER);
        $this->post = $post;
        $this->files = $files;
        $this->rawBody = $rawBody;
        $this->ip = $ip;
        $this->https = $https;
    }

    public static function fromGlobals(): self
    {
        $headers = [];
        foreach ($_SERVER as $k => $v) {
            if (strpos((string) $k, 'HTTP_') === 0) {
                $headers[strtolower(str_replace('_', '-', substr((string) $k, 5)))] = (string) $v;
            }
        }
        if (isset($_SERVER['CONTENT_TYPE'])) {
            $headers['content-type'] = (string) $_SERVER['CONTENT_TYPE'];
        }
        $uri = (string) ($_SERVER['REQUEST_URI'] ?? '/');
        $path = (string) parse_url($uri, PHP_URL_PATH);
        $https = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off')
            || (($headers['x-forwarded-proto'] ?? '') === 'https');
        return new self(
            (string) ($_SERVER['REQUEST_METHOD'] ?? 'GET'),
            $path === '' ? '/' : $path,
            array_map('strval', array_filter($_GET, 'is_scalar')),
            $headers,
            $_POST,
            $_FILES,
            (string) file_get_contents('php://input'),
            (string) ($_SERVER['REMOTE_ADDR'] ?? '0.0.0.0'),
            $https
        );
    }

    public function header(string $name): ?string
    {
        return $this->headers[strtolower($name)] ?? null;
    }

    /** @return array<string,mixed>|null decoded JSON body, or null when absent/invalid */
    public function json(): ?array
    {
        if ($this->rawBody === '') {
            return null;
        }
        $data = json_decode($this->rawBody, true);
        return is_array($data) ? $data : null;
    }
}
