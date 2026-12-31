<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\Plugin\AbstractPlugin;
use Temporal\Plugin\ClientPluginContext;
use Temporal\Plugin\WorkerPluginContext;

// @@@SNIPSTART php-plugin-interceptors
final class InterceptorPlugin extends AbstractPlugin
{
    public function __construct()
    {
        parent::__construct('organization.InterceptorPlugin');
    }

    public function configureClient(ClientPluginContext $context, callable $next): void
    {
        $context->addInterceptor(new SomeClientInterceptor());
        $next($context);
    }

    public function configureWorker(WorkerPluginContext $context, callable $next): void
    {
        $context->addInterceptor(new SomeWorkerInterceptor());
        $next($context);
    }
}
// @@@SNIPEND
