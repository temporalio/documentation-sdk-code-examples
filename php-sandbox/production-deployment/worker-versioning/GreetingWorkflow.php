<?php
declare(strict_types=1);

namespace App\ProductionDeployment\WorkerVersioning;

// Sets no Versioning Behavior, so it gets the Worker's default.
final class GreetingWorkflow implements GreetingWorkflowInterface
{
    public function greet(): string
    {
        return 'Hello!';
    }
}
