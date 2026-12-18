<?php
declare(strict_types=1);

// Runs the cancellable Abandon parent with Abandon children kept running when
// the parent is canceled. Serves the child-workflows-keep-abandoned Task Queue.

use App\Workflows\ChildWorkflows;
use Temporal\Worker\FeatureFlags;
use Temporal\WorkerFactory;

ini_set('display_errors', 'stderr');
require __DIR__ . '/../../vendor/autoload.php';

// @@@SNIPSTART php-child-workflows-keep-abandoned-children
// Set this before you create the WorkerFactory.
FeatureFlags::$cancelAbandonedChildWorkflows = false;
// @@@SNIPEND

$factory = WorkerFactory::create();

$factory->newWorker('child-workflows-keep-abandoned')->registerWorkflowTypes(
    ChildWorkflows\CancelableAbandonParentWorkflow::class,
    ChildWorkflows\LongRunningChildWorkflow::class,
);

$factory->run();
