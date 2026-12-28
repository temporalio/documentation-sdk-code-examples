<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataEncryption;

use Temporal\Client\GRPC\ServiceClient;
use Temporal\Client\WorkflowClient;
use Temporal\Client\WorkflowClientInterface;
use Temporal\DataConverter\DataConverterInterface;

final class Clients
{
    public static function create(string $address, DataConverterInterface $converter): WorkflowClientInterface
    {
        // @@@SNIPSTART php-data-encryption-set-client-converter
        $client = WorkflowClient::create(
            serviceClient: ServiceClient::create($address),
            converter: $converter,
        );
        // @@@SNIPEND
        return $client;
    }
}
