<?php
declare(strict_types=1);

namespace App\Develop\TaskQueuePriorityFairness;

final class MyActivity implements MyActivityInterface
{
    public function doWork(): string
    {
        return 'done';
    }
}
