<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataConversion;

use Temporal\Api\Common\V1\Payload;
use Temporal\DataConverter\EncodingKeys;
use Temporal\DataConverter\JsonConverter;
use Temporal\DataConverter\PayloadConverterInterface;
use Temporal\DataConverter\Type;

// @@@SNIPSTART php-data-conversion-custom-payload-converter
/** Payload Converter that writes Money as a JSON string such as "12.34 USD". */
final class MoneyPayloadConverter implements PayloadConverterInterface
{
    // This converter replaces the default "json/plain" converter, so it
    // delegates every other value to the default JSON converter.
    private readonly JsonConverter $json;

    public function __construct()
    {
        $this->json = new JsonConverter();
    }

    public function getEncodingType(): string
    {
        return EncodingKeys::METADATA_ENCODING_JSON;
    }

    public function toPayload($value): ?Payload
    {
        if (!$value instanceof Money) {
            return $this->json->toPayload($value);
        }
        return $this->json->toPayload((string) $value);
    }

    public function fromPayload(Payload $payload, Type $type)
    {
        // For Type::arrayOf(Money::class), getName() also returns Money.
        if ($type->isArrayOf() || $type->getName() !== Money::class) {
            return $this->json->fromPayload($payload, $type);
        }
        return Money::parse($this->json->fromPayload($payload, Type::create(Type::TYPE_STRING)));
    }
}
// @@@SNIPEND
