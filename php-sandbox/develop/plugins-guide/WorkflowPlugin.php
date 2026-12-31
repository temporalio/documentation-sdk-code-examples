<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\Plugin\AbstractPlugin;
use Temporal\Worker\WorkerInterface;

// @@@SNIPSTART php-plugin-workflow
final class WorkflowPlugin extends AbstractPlugin
{
    public function __construct()
    {
        parent::__construct('organization.WorkflowPlugin');
    }

    public function initializeWorker(WorkerInterface $worker, callable $next): void
    {
        $worker->registerWorkflowTypes(HelloWorkflow::class);
        $next($worker);
    }
}
// @@@SNIPEND
