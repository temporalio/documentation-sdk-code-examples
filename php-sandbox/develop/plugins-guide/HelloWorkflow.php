<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\Workflow\WorkflowInterface;
use Temporal\Workflow\WorkflowMethod;

#[WorkflowInterface]
final class HelloWorkflow
{
    #[WorkflowMethod(name: 'HelloWorkflow')]
    public function run(string $name): string
    {
        return "Hello, {$name}!";
    }
}
