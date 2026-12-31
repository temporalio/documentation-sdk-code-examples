<?php
declare(strict_types=1);

namespace App\Develop\TaskQueuePriorityFairness;

use Temporal\Workflow\WorkflowInterface;
use Temporal\Workflow\WorkflowMethod;

#[WorkflowInterface]
interface MyChildWorkflowInterface
{
    #[WorkflowMethod(name: 'MyChildWorkflow')]
    public function run(): string;
}
