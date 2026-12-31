<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\Interceptor\Trait\WorkflowClientCallsInterceptorTrait;
use Temporal\Interceptor\WorkflowClient\StartInput;
use Temporal\Interceptor\WorkflowClientCallsInterceptor;
use Temporal\Workflow\WorkflowExecution;

// Writes a line each time the Client starts a Workflow.
final class SomeClientInterceptor implements WorkflowClientCallsInterceptor
{
    use WorkflowClientCallsInterceptorTrait;

    public function start(StartInput $input, callable $next): WorkflowExecution
    {
        echo "SomeClientInterceptor: start {$input->workflowType}\n";
        return $next($input);
    }
}
