<?php
declare(strict_types=1);

// Checks EncryptingDataConverter and a Client that uses it, against a fake
// Temporal Service: an interceptor records each request and returns a canned
// response, so the grpc extension isn't needed. With a file argument, also
// decrypts the Workflow result in that `temporal workflow show --output json`
// history. Needs ENCRYPTION_KEYS and ENCRYPTION_ACTIVE_KEY_ID. test.sh runs it.

use App\BestPractices\DataHandling\DataEncryption\EncryptingDataConverter;
use App\BestPractices\DataHandling\DataEncryption\GreetingWorkflowInterface;
use App\BestPractices\DataHandling\DataEncryption\Keys;
use Temporal\Api\Common\V1\Payload;
use Temporal\Api\Workflowservice\V1 as WS;
use Temporal\Client\GRPC\ContextInterface;
use Temporal\Client\GRPC\ServiceClient;
use Temporal\Client\WorkflowClient;
use Temporal\Client\WorkflowOptions;
use Temporal\Common\SearchAttributes\SearchAttributeKey;
use Temporal\Common\TypedSearchAttributes;
use Temporal\DataConverter\DataConverter;
use Temporal\DataConverter\EncodingKeys;
use Temporal\DataConverter\RawValue;
use Temporal\Interceptor\GrpcClientInterceptor;
use Temporal\Internal\Interceptor\Pipeline;

require __DIR__ . '/../../../vendor/autoload.php';

$failures = 0;
function check(string $name, mixed $expected, mixed $actual): void
{
    global $failures;
    if ($expected === $actual) {
        echo "ok   $name\n";
        return;
    }
    echo "FAIL $name: expected " . var_export($expected, true) . ', got ' . var_export($actual, true) . "\n";
    $failures++;
}
function encoding(Payload $payload): string
{
    return $payload->getMetadata()[EncodingKeys::METADATA_ENCODING_KEY];
}

$converter = Keys::converter();

// Round trip.
$payload = $converter->toPayload(['name' => 'Ana']);
check('encrypted-encoding', 'binary/encrypted', encoding($payload));
check('ciphertext-hides-value', false, str_contains($payload->getData(), 'Ana'));
check('round-trip', ['name' => 'Ana'], $converter->fromPayload($payload, 'array'));

// Payloads the converter didn't encrypt pass through.
check('plain-payload-passes', 'Ana', $converter->fromPayload(DataConverter::createDefault()->toPayload('Ana'), 'string'));

// RawValue Payloads stay unencrypted.
$raw = DataConverter::createDefault()->toPayload(['TaskQueue' => 'q']);
check('raw-value-unencrypted', 'json/plain', encoding($converter->toPayload(new RawValue($raw))));

// After key rotation, Payloads encrypted with the old key still decrypt.
$old = new EncryptingDataConverter(DataConverter::createDefault(), ['old' => random_bytes(32)], 'old');
$oldPayload = $old->toPayload('before rotation');
$keys = (new ReflectionProperty(EncryptingDataConverter::class, 'keys'))->getValue($old);
$rotated = new EncryptingDataConverter(DataConverter::createDefault(), $keys + ['new' => random_bytes(32)], 'new');
check('rotated-key-id', 'new', $rotated->toPayload('after')->getMetadata()['encryption-key-id']);
check('old-key-still-decrypts', 'before rotation', $rotated->fromPayload($oldPayload, 'string'));

// Keys of the wrong length are rejected, including inactive ones.
foreach (['short' => 16, 'long' => 64] as $id => $length) {
    $message = null;
    try {
        new EncryptingDataConverter(
            DataConverter::createDefault(),
            ['active' => random_bytes(32), $id => random_bytes($length)],
            'active',
        );
    } catch (InvalidArgumentException $e) {
        $message = $e->getMessage();
    }
    check("$id-key-rejected", "Key $id must be 32 bytes", $message);
}

// A Client with the converter encrypts the Workflow input and the Search
// Attributes it sets at start. The Temporal Service can't read encrypted
// Search Attributes, so set them from Workflow code instead.
$fake = new class implements GrpcClientInterceptor {
    public ?WS\StartWorkflowExecutionRequest $start = null;

    public function interceptCall(string $method, object $arg, ContextInterface $ctx, callable $next): object
    {
        $this->start = $arg;
        return (new WS\StartWorkflowExecutionResponse())->setRunId('run-id')->setStarted(true);
    }
};
$serviceClient = (new ServiceClient(static fn() => new class extends \Grpc\BaseStub {
    public function __construct() {}

    public function close(): void {}
}))->withInterceptorPipeline(Pipeline::prepare([$fake]));
$client = new WorkflowClient($serviceClient, converter: $converter);
$client->start(
    $client->newWorkflowStub(
        GreetingWorkflowInterface::class,
        WorkflowOptions::new()
            ->withTaskQueue('data-encryption')
            ->withTypedSearchAttributes(
                TypedSearchAttributes::empty()->withValue(SearchAttributeKey::forKeyword('CustomerId'), 'c-1'),
            ),
    ),
    'Ana',
    'c-1',
);
check('client-input-encrypted', 'binary/encrypted', encoding($fake->start->getInput()->getPayloads()[0]));
check('client-search-attribute-encrypted', 'binary/encrypted',
    encoding($fake->start->getSearchAttributes()->getIndexedFields()['CustomerId']));

// The Workflow result in a real history.
if (isset($argv[1])) {
    $history = json_decode(file_get_contents($argv[1]), true);
    foreach ($history['events'] as $event) {
        if ($event['eventType'] !== 'EVENT_TYPE_WORKFLOW_EXECUTION_COMPLETED') {
            continue;
        }
        $json = $event['workflowExecutionCompletedEventAttributes']['result']['payloads'][0];
        $result = new Payload();
        $result->setMetadata(array_map('base64_decode', $json['metadata']));
        $result->setData(base64_decode($json['data']));
        check('history-result-encrypted', 'binary/encrypted', encoding($result));
        check('history-result-decrypts', 'Hello, Ana', $converter->fromPayload($result, 'string'));
    }
}

exit($failures > 0 ? 1 : 0);
