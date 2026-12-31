<?php
declare(strict_types=1);

namespace App\Develop\TaskQueuePriorityFairness;

final class MyChildWorkflow implements MyChildWorkflowInterface
{
    public function run(): string
    {
        return 'child done';
    }
}
