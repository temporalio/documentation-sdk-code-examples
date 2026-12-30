<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataConversion;

use Temporal\Client\GRPC\ServiceClient;
use Temporal\Client\WorkflowClient;
use Temporal\Client\WorkflowClientInterface;
use Temporal\DataConverter\BinaryConverter;
use Temporal\DataConverter\DataConverter;
use Temporal\DataConverter\DataConverterInterface;
use Temporal\DataConverter\NullConverter;
use Temporal\DataConverter\ProtoConverter;
use Temporal\DataConverter\ProtoJsonConverter;
use Temporal\WorkerFactory;

final class Converters
{
    public static function dataConverter(): DataConverterInterface
    {
        // @@@SNIPSTART php-data-conversion-create-converter
        // The same Payload Converters as DataConverter::createDefault(), with
        // MoneyPayloadConverter in place of the default JsonConverter.
        $converter = new DataConverter(
            new NullConverter(),
            new BinaryConverter(),
            new ProtoJsonConverter(),
            new ProtoConverter(),
            new MoneyPayloadConverter(),
        );
        // @@@SNIPEND
        return $converter;
    }

    public static function workerFactory(DataConverterInterface $converter): WorkerFactory
    {
        // @@@SNIPSTART php-data-conversion-set-worker-converter
        $factory = WorkerFactory::create(converter: $converter);
        // @@@SNIPEND
        return $factory;
    }

    public static function client(string $address, DataConverterInterface $converter): WorkflowClientInterface
    {
        // @@@SNIPSTART php-data-conversion-set-client-converter
        $client = WorkflowClient::create(
            serviceClient: ServiceClient::create($address),
            converter: $converter,
        );
        // @@@SNIPEND
        return $client;
    }
}
