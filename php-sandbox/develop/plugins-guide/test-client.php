<?php
declare(strict_types=1);

// Runs the Client code from the Plugins guide against a fake Temporal Service,
// without the grpc extension. A fake gRPC stub stands in for the connection,
// and an interceptor records each request the SDK sends and returns a canned
// response. Run from php-sandbox/:
//   php develop/plugins-guide/test-client.php

use App\BestPractices\DataHandling\DataConversion\Converters;
use App\BestPractices\DataHandling\DataConversion\Money;
use App\Develop\PluginsGuide\ClientExamples;
use App\Develop\PluginsGuide\ConverterPlugin;
use Temporal\Api\Workflowservice\V1 as WS;
use Temporal\Client\GRPC\ContextInterface;
use Temporal\Client\GRPC\ServiceClient;
use Temporal\Client\WorkflowClient;
use Temporal\Client\WorkflowOptions;
use Temporal\Interceptor\GrpcClientInterceptor;
use Temporal\Internal\Interceptor\Pipeline;
use Temporal\Plugin\PluginRegistry;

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

$options = WorkflowOptions::new()->withTaskQueue('my-task-queue');

// InterceptorPlugin adds SomeClientInterceptor to the Client
$client = (new ClientExamples())->createClient($serviceClient);
ob_start();
$client->start($client->newUntypedWorkflowStub('HelloWorkflow', $options), 'World');
check('client interceptor', "SomeClientInterceptor: start HelloWorkflow\n", ob_get_clean());

// ConverterPlugin sets the Client's Data Converter
$client = WorkflowClient::create(
    serviceClient: $serviceClient,
    pluginRegistry: new PluginRegistry([new ConverterPlugin(Converters::dataConverter())]),
);
$client->start($client->newUntypedWorkflowStub('HelloWorkflow', $options), new Money('12.34', 'USD'));
$input = $fake->requests['StartWorkflowExecution']->getInput()->getPayloads()[0];
check('client converter', '"12.34 USD"', $input->getData());

// Two plugins with the same name
try {
    new PluginRegistry([new ConverterPlugin(Converters::dataConverter()), new ConverterPlugin(Converters::dataConverter())]);
    check('duplicate name', 'RuntimeException', 'none');
} catch (\RuntimeException $e) {
    check('duplicate name', 'Duplicate plugin "organization.ConverterPlugin": a plugin with this name is already registered.', $e->getMessage());
}

exit($failures > 0 ? 1 : 0);
