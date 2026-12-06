<?php
declare(strict_types=1);

// Creates an editor account. The password is read from the terminal (hidden) or from a file, never from argv.
// Usage: php bin/create-editor.php editor@example.org "Display Name" admin|editor [--password-file=/path]
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;

if ($argc < 4) {
    fwrite(STDERR, "usage: create-editor.php EMAIL NAME admin|editor [--password-file=PATH]\n");
    exit(2);
}
$password = null;
foreach (array_slice($argv, 4) as $arg) {
    if (strpos($arg, '--password-file=') === 0) {
        $password = rtrim((string) file_get_contents(substr($arg, 16)), "\r\n");
    }
}
if ($password === null) {
    fwrite(STDOUT, 'Password (min 12 chars): ');
    system('stty -echo');
    $password = rtrim((string) fgets(STDIN), "\r\n");
    system('stty echo');
    fwrite(STDOUT, "\n");
}
try {
    $app = App::build(Env::load());
    $id = $app->auth->createEditor($argv[1], $argv[2], $password, $argv[3]);
    fwrite(STDOUT, "created editor #$id\n");
} catch (Throwable $e) {
    fwrite(STDERR, 'failed: ' . $e->getMessage() . "\n");
    exit(1);
}
