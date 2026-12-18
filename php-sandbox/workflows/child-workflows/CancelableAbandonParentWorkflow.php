<?php
declare(strict_types=1);

namespace App\Workflows\ChildWorkflows;

use DateInterval;
use Temporal\Workflow;
use Temporal\Workflow\ChildWorkflowOptions;
use Temporal\Workflow\ParentClosePolicy;

// Starts an Abandon child, then waits until the test cancels it. test.sh uses
// it to show what canceling the parent does to the child, with and without
// FeatureFlags::$cancelAbandonedChildWorkflows.
#[Workflow\WorkflowInterface]
class CancelableAbandonParentWorkflow
{
    #[Workflow\WorkflowMethod]
    public function run()
    {
        $child = Workflow::newUntypedChildWorkflowStub(
            'child-workflow',
            ChildWorkflowOptions::new()
                ->withParentClosePolicy(ParentClosePolicy::POLICY_ABANDON)
        );

        yield $child->start();

        // Wait on a Timer, not on the child: with the flag off, a parent that
        // awaits only the child can miss its own cancellation.
        yield Workflow::timer(DateInterval::createFromDateString('1 hour'));
    }
}
