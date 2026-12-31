<?php
declare(strict_types=1);

namespace App\ProductionDeployment\WorkerVersioning;

use Temporal\Common\Versioning\VersioningBehavior;
use Temporal\Workflow\WorkflowVersioningBehavior;

// @@@SNIPSTART php-worker-versioning-pinned
final class HelloWorld implements HelloWorldInterface
{
    #[WorkflowVersioningBehavior(VersioningBehavior::Pinned)]
    public function hello(): string
    {
        return 'Hello, World!';
    }
}
// @@@SNIPEND
