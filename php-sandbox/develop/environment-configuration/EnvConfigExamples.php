<?php
declare(strict_types=1);

namespace App\Develop\EnvironmentConfiguration;

use Temporal\Client\WorkflowClient;
use Temporal\Client\WorkflowClientInterface;
use Temporal\Common\EnvConfig\ConfigClient;

// Client code from the Environment Configuration page. Each method holds one
// example.
final class EnvConfigExamples
{
    public function loadDefaultProfile(): WorkflowClientInterface
    {
        // @@@SNIPSTART php-envconfig-load-default
        // Load the "default" profile from the default location and the environment variables.
        $profile = ConfigClient::load();

        $client = WorkflowClient::create($profile->toServiceClient(), $profile->toClientOptions());
        // @@@SNIPEND

        return $client;
    }

    public function loadProfileFromFile(): WorkflowClientInterface
    {
        // @@@SNIPSTART php-envconfig-load-from-file
        // Load the "staging" profile from a config.toml file next to this script.
        // Environment variables still take precedence over the file.
        $profile = ConfigClient::load(
            profileName: 'staging',
            configFile: __DIR__ . '/config.toml',
        );

        $client = WorkflowClient::create($profile->toServiceClient(), $profile->toClientOptions());
        // @@@SNIPEND

        return $client;
    }
}
