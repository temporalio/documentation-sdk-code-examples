<?php
declare(strict_types=1);

// Tests the code from the Environment Configuration page without a Temporal
// Service. Checks the profile each example loads, including that environment
// variables override the TOML file. Then runs each example. Without the grpc
// extension, WorkflowClient::create() throws once the profile has loaded, so
// the test accepts that error in place of a client. Run from php-sandbox/:
//   php develop/environment-configuration/test.php

use App\Develop\EnvironmentConfiguration\EnvConfigExamples;
use Temporal\Client\WorkflowClientInterface;
use Temporal\Common\EnvConfig\ConfigClient;

require __DIR__ . '/../../vendor/autoload.php';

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

/** Runs an example; returns "client" when it got as far as creating the client. */
function connect(callable $example): string
{
    try {
        return $example() instanceof WorkflowClientInterface ? 'client' : 'no client';
    } catch (\RuntimeException $e) {
        // Without the grpc extension, the SDK throws here, after the profile has loaded.
        return !\extension_loaded('grpc') && \str_contains($e->getMessage(), 'gRPC extension') ? 'client' : $e->getMessage();
    }
}

$configFile = __DIR__ . '/config.toml';
$examples = new EnvConfigExamples();
foreach (['TEMPORAL_ADDRESS', 'TEMPORAL_NAMESPACE', 'TEMPORAL_PROFILE', 'TEMPORAL_API_KEY'] as $name) {
    \putenv($name);
}

// The default profile, from the file that TEMPORAL_CONFIG_FILE names
\putenv("TEMPORAL_CONFIG_FILE={$configFile}");
$profile = ConfigClient::load();
check('default-address', 'localhost:7233', $profile->address);
check('default-namespace', 'default', $profile->namespace);
check('default-client-namespace', 'default', $profile->toClientOptions()->namespace);
check('load-default-example', 'client', connect($examples->loadDefaultProfile(...)));

// The staging profile from a custom path
\putenv('TEMPORAL_CONFIG_FILE');
$profile = ConfigClient::load(profileName: 'staging', configFile: $configFile);
check('staging-address', 'staging.example.com:7233', $profile->address);
check('staging-namespace', 'staging', $profile->namespace);
check('load-from-file-example', 'client', connect($examples->loadProfileFromFile(...)));

// Environment variables override the file
\putenv('TEMPORAL_ADDRESS=127.0.0.1:7299');
$profile = ConfigClient::load(profileName: 'staging', configFile: $configFile);
check('env-overrides-address', '127.0.0.1:7299', $profile->address);
check('env-keeps-file-namespace', 'staging', $profile->namespace);
\putenv('TEMPORAL_ADDRESS');

exit($failures > 0 ? 1 : 0);
