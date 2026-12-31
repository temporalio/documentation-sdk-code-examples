<?php
declare(strict_types=1);

// Runs a Worker on my-task-queue with the plugins from the Plugins guide. The
// plugins register HelloWorkflow and SomeActivity; CheckPluginsWorkflow is
// registered here to call the Activity.

use App\BestPractices\DataHandling\DataConversion\Converters;
use App\Develop\PluginsGuide;
use Temporal\Plugin\PluginRegistry;
use Temporal\WorkerFactory;

ini_set('display_errors', 'stderr');
require __DIR__ . '/../../vendor/autoload.php';

$myConverter = Converters::dataConverter();

// @@@SNIPSTART php-plugin-register-worker
$factory = WorkerFactory::create(
    pluginRegistry: new PluginRegistry([
        new PluginsGuide\ActivityPlugin(),
        new PluginsGuide\WorkflowPlugin(),
        new PluginsGuide\ConverterPlugin($myConverter),
        new PluginsGuide\InterceptorPlugin(),
    ]),
);
$worker = $factory->newWorker('my-task-queue');
// @@@SNIPEND

$worker->registerWorkflowTypes(PluginsGuide\CheckPluginsWorkflow::class);
$factory->run();
