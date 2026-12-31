<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataEncryption;

use Temporal\Api\Common\V1\Payload;
use Temporal\DataConverter\DataConverterInterface;
use Temporal\DataConverter\RawValue;

/**
 * A Data Converter that also encrypts RawValue Payloads, which
 * EncryptingDataConverter leaves alone. test.sh runs a Worker with it to show
 * that RoadRunner can't read an encrypted startup handshake.
 */
final class EncryptRawValuesDataConverter implements DataConverterInterface
{
    public function __construct(private readonly DataConverterInterface $converter) {}

    public function toPayload(mixed $value): Payload
    {
        if ($value instanceof RawValue) {
            $value = \json_decode($value->getPayload()->getData(), true);
        }
        return $this->converter->toPayload($value);
    }

    public function fromPayload(Payload $payload, mixed $type)
    {
        return $this->converter->fromPayload($payload, $type);
    }
}
