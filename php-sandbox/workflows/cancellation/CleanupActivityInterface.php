<?php
declare(strict_types=1);

namespace App\Workflows\Cancellation;

use Temporal\Activity\ActivityInterface;
use Temporal\Activity\ActivityMethod;

#[ActivityInterface]
interface CleanupActivityInterface
{
    #[ActivityMethod]
    public function releaseResources(): void;
}
