<?php
declare(strict_types=1);

// Runs a versioned Worker on my-task-queue for the Worker Versioning pages.
// The Build ID comes from the MY_BUILD_ID environment variable.

use App\ProductionDeployment\WorkerVersioning\GreetingWorkflow;
use App\ProductionDeployment\WorkerVersioning\HelloWorld;
use Temporal\Common\Versioning\VersioningBehavior;
use Temporal\Common\Versioning\WorkerDeploymentVersion;
use Temporal\Worker\WorkerDeploymentOptions;
use Temporal\Worker\WorkerOptions;
use Temporal\WorkerFactory;

ini_set('display_errors', 'stderr');
require __DIR__ . '/../../vendor/autoload.php';

$factory = WorkerFactory::create();

// @@@SNIPSTART php-worker-versioning-configure-worker
$buildId = \getenv('MY_BUILD_ID') ?: throw new \RuntimeException('Set MY_BUILD_ID');
$worker = $factory->newWorker(
    'my-task-queue',
    WorkerOptions::new()->withDeploymentOptions(
        WorkerDeploymentOptions::new()
            ->withUseVersioning(true)
            ->withVersion(WorkerDeploymentVersion::new('llm_srv', $buildId))
            ->withDefaultVersioningBehavior(VersioningBehavior::AutoUpgrade),
    ),
);
// @@@SNIPEND

$worker->registerWorkflowTypes(HelloWorld::class, GreetingWorkflow::class);
$factory->run();
