<?php
declare(strict_types=1);

// Runs the Client code from the Task Queue Priority and Fairness page against
// a fake Temporal Service, without the grpc extension. A fake gRPC stub stands in for the
// connection, and an interceptor records each request the SDK sends and
// returns a canned response. Run from php-sandbox/:
//   php develop/task-queue-priority-fairness/test-client.php

use App\Develop\TaskQueuePriorityFairness\ClientExamples;
use Temporal\Api\Workflowservice\V1 as WS;
use Temporal\Client\GRPC\ContextInterface;
use Temporal\Client\GRPC\ServiceClient;
use Temporal\Client\WorkflowClient;
use Temporal\Interceptor\GrpcClientInterceptor;
use Temporal\Internal\Interceptor\Pipeline;

require __DIR__ . '/../../vendor/autoload.php';

$fake = new class implements GrpcClientInterceptor {
    /** @var array<string, object> Last request per RPC method */
    public array $requests = [];

    public function interceptCall(string $method, object $arg, ContextInterface $ctx, callable $next): object
    {
        $this->requests[$method] = $arg;
        return match ($method) {
            'StartWorkflowExecution' => (new WS\StartWorkflowExecutionResponse())->setRunId('run-id')->setStarted(true),
            default => new ("Temporal\\Api\\Workflowservice\\V1\\{$method}Response")(),
        };
    }
};
$serviceClient = (new ServiceClient(static fn() => new class extends \Grpc\BaseStub {
    public function __construct() {}

    public function close(): void {}
}))->withInterceptorPipeline(Pipeline::prepare([$fake]));
$client = new WorkflowClient($serviceClient);
$examples = new ClientExamples();

$failures = 0;
function check(string $name, mixed $expected, mixed $actual): void
{
    global $failures;
    if ($expected === $actual) {
        echo "ok   {$name}\n";
    } else {
        echo "FAIL {$name}: expected " . var_export($expected, true) . ', got ' . var_export($actual, true) . "\n";
        $failures++;
    }
}

/** @return array{string, string, string, int, string, float} */
function started(object $fake): array
{
    $request = $fake->requests['StartWorkflowExecution'];
    $priority = $request->getPriority();
    return [
        $request->getWorkflowId(),
        $request->getTaskQueue()->getName(),
        $request->getWorkflowType()->getName(),
        $priority?->getPriorityKey(),
        $priority?->getFairnessKey(),
        $priority?->getFairnessWeight(),
    ];
}

$examples->startWithPriority($client);
check('priority start', ['my-workflow-id', 'my-task-queue', 'ChargeCustomer', 5, '', 0.0], started($fake));

$examples->startWithFairness($client);
check('fairness start', ['my-workflow-id', 'my-task-queue', 'ChargeCustomer', 1, 'a-key', 3.14], started($fake));

exit($failures > 0 ? 1 : 0);
