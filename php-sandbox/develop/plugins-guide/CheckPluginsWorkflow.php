<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use App\BestPractices\DataHandling\DataConversion\Money;
use Temporal\Activity\ActivityOptions;
use Temporal\Workflow;
use Temporal\Workflow\WorkflowInterface;
use Temporal\Workflow\WorkflowMethod;

// Calls the Activity that ActivityPlugin registers, and returns a Money value
// that only the Data Converter from ConverterPlugin writes as "12.34 USD".
#[WorkflowInterface]
final class CheckPluginsWorkflow
{
    #[WorkflowMethod(name: 'CheckPluginsWorkflow')]
    public function run()
    {
        $activity = Workflow::newActivityStub(
            SomeActivity::class,
            ActivityOptions::new()->withStartToCloseTimeout('1 minute'),
        );
        yield $activity->someActivity();

        return new Money('12.34', 'USD');
    }
}
