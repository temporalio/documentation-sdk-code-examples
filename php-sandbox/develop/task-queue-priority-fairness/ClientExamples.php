<?php
declare(strict_types=1);

namespace App\Develop\TaskQueuePriorityFairness;

use Temporal\Client\WorkflowClientInterface;
use Temporal\Client\WorkflowOptions;
use Temporal\Common\Priority;

// Client code from the Task Queue Priority and Fairness page. Each method holds
// one example; its parameter is the Client the example uses.
final class ClientExamples
{
    public function startWithPriority(WorkflowClientInterface $workflowClient): void
    {
        // @@@SNIPSTART php-priority-workflow
        $workflow = $workflowClient->newWorkflowStub(
            ChargeCustomerWorkflowInterface::class,
            WorkflowOptions::new()
                ->withWorkflowId('my-workflow-id')
                ->withTaskQueue('my-task-queue')
                ->withPriority(Priority::new(5)),
        );
        $workflowClient->start($workflow, '12345');
        // @@@SNIPEND
    }

    public function startWithFairness(WorkflowClientInterface $workflowClient): void
    {
        // @@@SNIPSTART php-fairness-workflow
        $workflow = $workflowClient->newWorkflowStub(
            ChargeCustomerWorkflowInterface::class,
            WorkflowOptions::new()
                ->withWorkflowId('my-workflow-id')
                ->withTaskQueue('my-task-queue')
                ->withPriority(
                    Priority::new()
                        ->withPriorityKey(1)
                        ->withFairnessKey('a-key')
                        ->withFairnessWeight(3.14),
                ),
        );
        $workflowClient->start($workflow, '12345');
        // @@@SNIPEND
    }
}
