<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\Client\GRPC\ServiceClientInterface;
use Temporal\Client\WorkflowClient;
use Temporal\Client\WorkflowClientInterface;
use Temporal\Plugin\PluginRegistry;

// Client code from the Plugins guide.
final class ClientExamples
{
    public function createClient(ServiceClientInterface $serviceClient): WorkflowClientInterface
    {
        // @@@SNIPSTART php-plugin-register-client
        $client = WorkflowClient::create(
            serviceClient: $serviceClient,
            pluginRegistry: new PluginRegistry([
                new InterceptorPlugin(),
            ]),
        );
        // @@@SNIPEND

        return $client;
    }
}
