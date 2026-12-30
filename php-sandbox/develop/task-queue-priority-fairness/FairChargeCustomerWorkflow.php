<?php
declare(strict_types=1);

namespace App\Develop\TaskQueuePriorityFairness;

use Temporal\Activity\ActivityOptions;
use Temporal\Common\Priority;
use Temporal\Workflow;
use Temporal\Workflow\ChildWorkflowOptions;

// Calls an Activity and a Child Workflow with a priority key, a fairness key,
// and a fairness weight.
final class FairChargeCustomerWorkflow implements FairChargeCustomerWorkflowInterface
{
    public function run(string $customerId)
    {
        // @@@SNIPSTART php-fairness-activity
        $activity = Workflow::newActivityStub(
            MyActivityInterface::class,
            ActivityOptions::new()
                ->withStartToCloseTimeout('1 minute')
                ->withPriority(
                    Priority::new()
                        ->withPriorityKey(1)
                        ->withFairnessKey('a-key')
                        ->withFairnessWeight(3.14),
                ),
        );
        yield $activity->doWork();
        // @@@SNIPEND

        // @@@SNIPSTART php-fairness-child-workflow
        $child = Workflow::newChildWorkflowStub(
            MyChildWorkflowInterface::class,
            ChildWorkflowOptions::new()
                ->withTaskQueue('child-task-queue')
                ->withPriority(
                    Priority::new()
                        ->withPriorityKey(1)
                        ->withFairnessKey('a-key')
                        ->withFairnessWeight(3.14),
                ),
        );
        yield $child->run();
        // @@@SNIPEND

        return "charged {$customerId}";
    }
}
