<?php
declare(strict_types=1);

namespace App\Activities\Execution;

use Temporal\Activity\ActivityMethod;
use Temporal\Activity\LocalActivityInterface;

// @@@SNIPSTART php-activity-execution-local-activity-interface
#[LocalActivityInterface]
interface GreetingLocalActivityInterface
{
    #[ActivityMethod]
    public function formatGreeting(string $greeting, string $name): string;
}
// @@@SNIPEND
