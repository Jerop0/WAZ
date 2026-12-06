<?php
declare(strict_types=1);

namespace Wadhakkir;

/** Raised for rejected input; the message is safe to show to an editor. */
final class ValidationError extends \RuntimeException
{
}
