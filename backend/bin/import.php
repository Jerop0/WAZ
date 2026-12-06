<?php
declare(strict_types=1);

// Imports an export produced by export.php into an EMPTY store. Usage: php bin/import.php export.json
require __DIR__ . '/../src/bootstrap.php';

use Wadhakkir\App;
use Wadhakkir\Env;
use Wadhakkir\Portability;

if ($argc < 2 || !is_file($argv[1])) {
    fwrite(STDERR, "usage: import.php EXPORT.json\n");
    exit(2);
}
$data = json_decode((string) file_get_contents($argv[1]), true);
if (!is_array($data)) {
    fwrite(STDERR, "not valid JSON\n");
    exit(2);
}
$app = App::build(Env::load());
fwrite(STDOUT, 'imported ' . (new Portability($app->pdo))->import($data) . " rows\n");
