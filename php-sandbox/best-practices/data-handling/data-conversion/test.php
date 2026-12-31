<?php
declare(strict_types=1);

// Checks the Payload Converter and DTO samples from the Payload conversion page
// without a Temporal Service. Run from php-sandbox/:
//   php best-practices/data-handling/data-conversion/test.php

use App\BestPractices\DataHandling\DataConversion\Converters;
use App\BestPractices\DataHandling\DataConversion\Customer;
use App\BestPractices\DataHandling\DataConversion\Money;
use App\BestPractices\DataHandling\DataConversion\PromotedCustomer;
use Temporal\DataConverter\DataConverter;
use Temporal\DataConverter\EncodingKeys;
use Temporal\DataConverter\Type;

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

$converter = Converters::dataConverter();

// Money is written as a JSON string and read back.
$payload = $converter->toPayload(new Money('12.34', 'USD'));
check('money-encoding', EncodingKeys::METADATA_ENCODING_JSON, $payload->getMetadata()[EncodingKeys::METADATA_ENCODING_KEY]);
check('money-data', '"12.34 USD"', $payload->getData());
$money = $converter->fromPayload($payload, Money::class);
check('money-round-trip', '12.34 USD', (string) $money);

// A typed array of Money goes through the default JSON converter.
$payload = $converter->toPayload([new Money('12.34', 'USD')]);
$list = $converter->fromPayload($payload, Type::arrayOf(Money::class));
check('money-array-round-trip', ['12.34 USD'], array_map(strval(...), $list));

// Other values still go through the default JSON converter.
$payload = $converter->toPayload(['id' => 7]);
check('other-values-json', '{"id":7}', $payload->getData());
check('other-values-round-trip', ['id' => 7], $converter->fromPayload($payload, 'array'));

// A payload written before the tier field existed.
$old = DataConverter::createDefault()->toPayload(['name' => 'Ana']);

$customer = DataConverter::createDefault()->fromPayload($old, Customer::class);
check('property-default-applied', 'standard', $customer->tier);

$promoted = DataConverter::createDefault()->fromPayload($old, PromotedCustomer::class);
check('promoted-default-not-applied', false, (new ReflectionProperty(PromotedCustomer::class, 'tier'))->isInitialized($promoted));

exit($failures > 0 ? 1 : 0);
