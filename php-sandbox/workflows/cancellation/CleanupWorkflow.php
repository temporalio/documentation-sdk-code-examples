<?php
declare(strict_types=1);

namespace App\Workflows\Cancellation;

use Temporal\Activity\ActivityOptions;
use Temporal\Exception\Failure\CanceledFailure;
use Temporal\Workflow;

#[Workflow\WorkflowInterface]
class CleanupWorkflow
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

        // @@@SNIPSTART php-cancellation-cleanup
        try {
            return yield $activity->processItems(60);
        } catch (CanceledFailure $e) {
            // The Workflow's scope is canceled, so an Activity started here would
            // fail at once. Run the cleanup in a detached scope instead.
            yield Workflow::asyncDetached(function () use ($cleanup) {
                yield $cleanup->releaseResources();
            });

            // Rethrow so that the Workflow Execution ends as canceled.
            throw $e;
        }
        // @@@SNIPEND
    }
}
