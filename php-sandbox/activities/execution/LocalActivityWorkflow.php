<?php
declare(strict_types=1);

namespace App\Activities\Execution;

use Temporal\Activity\LocalActivityOptions;
use Temporal\Workflow;

#[Workflow\WorkflowInterface]
class LocalActivityWorkflow
{
    #[Workflow\WorkflowMethod]
    #[Workflow\ReturnType('string')]
    public function greet(string $name)
    {
        // @@@SNIPSTART php-activity-execution-local-activity
        $greetingActivity = Workflow::newActivityStub(
            GreetingLocalActivityInterface::class,
            LocalActivityOptions::new()->withStartToCloseTimeout('5 seconds'),
        );

        return yield $greetingActivity->formatGreeting('Hello', $name);
        // @@@SNIPEND
    }
}
