<?php
declare(strict_types=1);

namespace App\ProductionDeployment\WorkerVersioning;

use Temporal\Workflow\WorkflowInterface;
use Temporal\Workflow\WorkflowMethod;

// @@@SNIPSTART php-worker-versioning-pinned-interface
#[WorkflowInterface]
interface HelloWorldInterface
{
    #[WorkflowMethod(name: 'HelloWorld')]
    public function hello(): string;
}
// @@@SNIPEND
