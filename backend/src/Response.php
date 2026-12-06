<?php
declare(strict_types=1);

namespace Wadhakkir;

final class Response
{
    /** @var int */
    public $status;
    /** @var array<string,string> */
    public $headers;
    /** @var string */
    public $body;
    /** @var resource|null streamed body (media); $body is ignored when set */
    public $stream = null;
    /** @var int|null */
    public $streamLength = null;

    /** @param array<string,string> $headers */
    public function __construct(int $status, array $headers = [], string $body = '')
    {
        $this->status = $status;
        $this->headers = $headers;
        $this->body = $body;
    }

    /** @param mixed $data @param array<string,string> $headers */
    public static function json(int $status, $data, array $headers = []): self
    {
        $headers['Content-Type'] = 'application/json; charset=utf-8';
        return new self($status, $headers, (string) json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES));
    }

    public static function html(int $status, string $html): self
    {
        return new self($status, ['Content-Type' => 'text/html; charset=utf-8'], $html);
    }

    public static function redirect(string $to): self
    {
        return new self(303, ['Location' => $to], '');
    }

    /**
     * Conditional GET: when the client's If-None-Match matches [etag] respond 304 with no body.
     */
    public function withEtag(string $etag, ?Request $req): self
    {
        $this->headers['ETag'] = $etag;
        $this->headers['Cache-Control'] = 'no-cache';
        if ($req !== null && $req->method === 'GET') {
            $inm = $req->header('if-none-match');
            if ($inm !== null) {
                foreach (explode(',', $inm) as $candidate) {
                    $c = trim($candidate);
                    if ($c === '*' || ltrim($c, 'W/') === ltrim($etag, 'W/')) {
                        $this->status = 304;
                        $this->body = '';
                        $this->stream = null;
                        unset($this->headers['Content-Type']);
                        break;
                    }
                }
            }
        }
        return $this;
    }

    public function send(): void
    {
        http_response_code($this->status);
        header_remove('X-Powered-By');
        header('X-Content-Type-Options: nosniff');
        header('Referrer-Policy: no-referrer');
        foreach ($this->headers as $k => $v) {
            header($k . ': ' . $v);
        }
        if ($this->stream !== null) {
            fpassthru($this->stream);
            fclose($this->stream);
            return;
        }
        echo $this->body;
    }
}
