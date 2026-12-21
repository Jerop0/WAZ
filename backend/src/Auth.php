<?php
declare(strict_types=1);

namespace Wadhakkir;

use PDO;

/**
 * Editor authentication: password hashing, server-side sessions, CSRF tokens, login throttling and
 * account lockout. No credentials or privileged secrets are ever exposed to public pages or the app.
 */
final class Auth
{
    private const IDLE_TIMEOUT = 7200;      // 2 hours without activity
    private const ABSOLUTE_TIMEOUT = 43200; // 12 hours maximum session age
    private const MAX_FAILED = 8;
    private const LOCK_SECONDS = 900;

    /** @var PDO */
    private $pdo;
    /** @var Env */
    private $env;
    /** @var RateLimiter */
    private $limiter;
    /** @var array<string,mixed>|null */
    private $editor = null;

    public function __construct(PDO $pdo, Env $env, ?RateLimiter $limiter = null)
    {
        $this->pdo = $pdo;
        $this->env = $env;
        $this->limiter = $limiter ?? new RateLimiter($pdo);
    }

    public function startSession(Request $req): void
    {
        if (session_status() === PHP_SESSION_ACTIVE) {
            return;
        }
        $dir = $this->env->get('SESSION_DIR', '');
        if ($dir !== '') {
            if (!is_dir($dir)) {
                mkdir($dir, 0700, true);
            }
            session_save_path($dir);
        }
        session_name('wdk_admin');
        session_set_cookie_params([
            'lifetime' => 0,
            'path' => '/',
            'secure' => !$this->env->isLocal(),
            'httponly' => true,
            'samesite' => 'Strict',
        ]);
        ini_set('session.use_strict_mode', '1');
        ini_set('session.use_only_cookies', '1');
        session_start();
    }

    /** @return array<string,mixed>|null the signed-in, still-active editor */
    public function editor(): ?array
    {
        if ($this->editor !== null) {
            return $this->editor;
        }
        if (empty($_SESSION['editor_id'])) {
            return null;
        }
        $now = time();
        if ($now - (int) ($_SESSION['last_seen'] ?? 0) > self::IDLE_TIMEOUT || $now - (int) ($_SESSION['started'] ?? 0) > self::ABSOLUTE_TIMEOUT) {
            $this->logout();
            return null;
        }
        $stmt = $this->pdo->prepare('SELECT id, email, display_name, role, active FROM editor_accounts WHERE id = ?');
        $stmt->execute([(int) $_SESSION['editor_id']]);
        $row = $stmt->fetch();
        if ($row === false || !(int) $row['active']) {
            $this->logout();
            return null;
        }
        $_SESSION['last_seen'] = $now;
        $this->editor = $row;
        return $row;
    }

    /**
     * @return array{ok:bool,error:?string} Generic failure message on purpose (no account enumeration).
     */
    public function login(string $email, string $password, string $ip): array
    {
        $email = strtolower(trim($email));
        $generic = ['ok' => false, 'error' => 'بيانات الدخول غير صحيحة.'];
        if (!$this->limiter->allow('login-ip|' . $ip, 20, 900) || !$this->limiter->allow('login-mail|' . $email, 10, 900)) {
            return ['ok' => false, 'error' => 'محاولات كثيرة. حاول لاحقًا.'];
        }
        $stmt = $this->pdo->prepare('SELECT * FROM editor_accounts WHERE email = ?');
        $stmt->execute([$email]);
        $row = $stmt->fetch();

        // Always verify against some hash so timing does not reveal whether the account exists.
        $hash = $row !== false ? (string) $row['password_hash'] : '$2y$10$usesomesillystringfore7hnbRJHxXVLeakoG8K30oukPsA.ztMG';
        $valid = password_verify($password, $hash);

        if ($row === false || !(int) $row['active']) {
            return $generic;
        }
        if ($row['locked_until'] !== null && strtotime($row['locked_until'] . ' UTC') > time()) {
            return ['ok' => false, 'error' => 'الحساب مقفل مؤقتًا. حاول لاحقًا.'];
        }
        if (!$valid) {
            $failed = (int) $row['failed_logins'] + 1;
            $lock = $failed >= self::MAX_FAILED ? gmdate('Y-m-d H:i:s', time() + self::LOCK_SECONDS) : null;
            $this->pdo->prepare('UPDATE editor_accounts SET failed_logins = ?, locked_until = ? WHERE id = ?')
                ->execute([$lock !== null ? 0 : $failed, $lock, $row['id']]);
            return $generic;
        }
        if (password_needs_rehash($hash, PASSWORD_DEFAULT)) {
            $this->pdo->prepare('UPDATE editor_accounts SET password_hash = ? WHERE id = ?')
                ->execute([password_hash($password, PASSWORD_DEFAULT), $row['id']]);
        }
        $this->pdo->prepare('UPDATE editor_accounts SET failed_logins = 0, locked_until = NULL, last_login_at = ? WHERE id = ?')
            ->execute([gmdate('Y-m-d H:i:s'), $row['id']]);
        session_regenerate_id(true); // defeat session fixation
        $_SESSION['editor_id'] = (int) $row['id'];
        $_SESSION['started'] = time();
        $_SESSION['last_seen'] = time();
        $_SESSION['csrf'] = bin2hex(random_bytes(32));
        $this->editor = null;
        return ['ok' => true, 'error' => null];
    }

    public function logout(): void
    {
        $this->editor = null;
        $_SESSION = [];
        if (session_status() === PHP_SESSION_ACTIVE) {
            session_regenerate_id(true);
            session_destroy();
        }
    }

    public function csrfToken(): string
    {
        if (empty($_SESSION['csrf'])) {
            $_SESSION['csrf'] = bin2hex(random_bytes(32));
        }
        return (string) $_SESSION['csrf'];
    }

    public function verifyCsrf(?string $token): bool
    {
        return $token !== null && $token !== '' && !empty($_SESSION['csrf']) && hash_equals((string) $_SESSION['csrf'], $token);
    }

    /** Roles: admin > editor. Returns true when the signed-in editor may perform an action needing [role]. */
    public function can(string $role): bool
    {
        $e = $this->editor();
        if ($e === null) {
            return false;
        }
        return $role === 'editor' ? in_array($e['role'], ['editor', 'admin'], true) : $e['role'] === 'admin';
    }

    public function createEditor(string $email, string $name, string $password, string $role): int
    {
        $email = Validation::email($email);
        $name = Validation::text($name, 'الاسم', 2, 120);
        Validation::password($password);
        $role = Validation::oneOf($role, ['admin', 'editor'], 'الدور');
        $this->pdo->prepare(
            'INSERT INTO editor_accounts (email, display_name, password_hash, role, active, created_at) VALUES (?, ?, ?, ?, 1, ?)'
        )->execute([$email, $name, password_hash($password, PASSWORD_DEFAULT), $role, gmdate('Y-m-d H:i:s')]);
        return (int) $this->pdo->lastInsertId();
    }
}
