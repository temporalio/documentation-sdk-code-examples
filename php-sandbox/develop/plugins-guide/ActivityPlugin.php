<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\Plugin\AbstractPlugin;
use Temporal\Worker\WorkerInterface;

// @@@SNIPSTART php-plugin-activity
final class ActivityPlugin extends AbstractPlugin
{
    public function __construct()
    {
        parent::__construct('organization.ActivityPlugin');
    }

    public function initializeWorker(WorkerInterface $worker, callable $next): void
    {
        $worker->registerActivity(SomeActivity::class);
        $next($worker);
    }
}
// @@@SNIPEND
