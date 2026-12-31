<?php
declare(strict_types=1);

// Runs the Workflows from the Task Queue Priority and Fairness page. The
// parents run on my-task-queue and the Child Workflow on child-task-queue.

use App\Develop\TaskQueuePriorityFairness;
use Temporal\WorkerFactory;

ini_set('display_errors', 'stderr');
require __DIR__ . '/../../vendor/autoload.php';

$factory = WorkerFactory::create();
$worker = $factory->newWorker('my-task-queue');
$worker->registerWorkflowTypes(
    TaskQueuePriorityFairness\ChargeCustomerWorkflow::class,
    TaskQueuePriorityFairness\FairChargeCustomerWorkflow::class,
);
$worker->registerActivity(TaskQueuePriorityFairness\MyActivity::class);
$factory->newWorker('child-task-queue')->registerWorkflowTypes(TaskQueuePriorityFairness\MyChildWorkflow::class);
$factory->run();
