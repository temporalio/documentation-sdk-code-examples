<?php
declare(strict_types=1);

namespace App\Develop\TaskQueuePriorityFairness;

use Temporal\Activity\ActivityOptions;
use Temporal\Common\Priority;
use Temporal\Workflow;
use Temporal\Workflow\ChildWorkflowOptions;

// Calls an Activity and a Child Workflow with a priority key.
final class ChargeCustomerWorkflow implements ChargeCustomerWorkflowInterface
{
    public function run(string $customerId)
    {
        // @@@SNIPSTART php-priority-activity
        $activity = Workflow::newActivityStub(
            MyActivityInterface::class,
            ActivityOptions::new()
                ->withStartToCloseTimeout('1 minute')
                ->withPriority(Priority::new(3)),
        );
        yield $activity->doWork();
        // @@@SNIPEND

        // @@@SNIPSTART php-priority-child-workflow
        $child = Workflow::newChildWorkflowStub(
            MyChildWorkflowInterface::class,
            ChildWorkflowOptions::new()
                ->withTaskQueue('child-task-queue')
                ->withPriority(Priority::new(1)),
        );
        yield $child->run();
        // @@@SNIPEND

        return "charged {$customerId}";
    }
}
