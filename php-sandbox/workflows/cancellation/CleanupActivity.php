<?php
declare(strict_types=1);

namespace App\Workflows\Cancellation;

class CleanupActivity implements CleanupActivityInterface
{
    public function releaseResources(): void
    {
        \error_log('releaseResources ran');
    }
}
