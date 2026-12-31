<?php
declare(strict_types=1);

namespace App\Activities\Execution;

use Temporal\Activity\ActivityOptions;
use Temporal\Workflow;

// Not on the docs page. Creates a Local Activity stub with ActivityOptions
// instead of LocalActivityOptions, so test.sh can check that the SDK rejects it.
#[Workflow\WorkflowInterface]
class LocalActivityWrongOptionsWorkflow
{
    #[Workflow\WorkflowMethod]
    #[Workflow\ReturnType('string')]
    public function greet(string $name)
    {
        $greetingActivity = Workflow::newActivityStub(
            GreetingLocalActivityInterface::class,
            ActivityOptions::new()->withStartToCloseTimeout('5 seconds'),
        );

        return yield $greetingActivity->formatGreeting('Hello', $name);
    }
}
