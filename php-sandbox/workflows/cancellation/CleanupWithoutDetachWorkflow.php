<?php
declare(strict_types=1);

namespace App\Workflows\Cancellation;

use Temporal\Activity\ActivityOptions;
use Temporal\Exception\Failure\CanceledFailure;
use Temporal\Workflow;

// Not on the docs page. Calls the cleanup Activity directly after the Workflow
// is canceled, so test.sh can check that the Activity is never scheduled.
#[Workflow\WorkflowInterface]
class CleanupWithoutDetachWorkflow
{
    #[Workflow\WorkflowMethod]
    #[Workflow\ReturnType('string')]
    public function run()
    {
        $activity = Workflow::newActivityStub(
            MyActivityInterface::class,
            ActivityOptions::new()
                ->withStartToCloseTimeout('1 minute')
                ->withHeartbeatTimeout('5 seconds'),
        );
        $cleanup = Workflow::newActivityStub(
            CleanupActivityInterface::class,
            ActivityOptions::new()->withStartToCloseTimeout('30 seconds'),
        );

        try {
            return yield $activity->processItems(60);
        } catch (CanceledFailure $e) {
            yield $cleanup->releaseResources();
            throw $e;
        }
    }
}
