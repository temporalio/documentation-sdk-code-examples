<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\DataConverter\DataConverterInterface;
use Temporal\Plugin\AbstractPlugin;
use Temporal\Plugin\ClientPluginContext;
use Temporal\Plugin\WorkerFactoryPluginContext;

// @@@SNIPSTART php-plugin-converter
final class ConverterPlugin extends AbstractPlugin
{
    public function __construct(
        private readonly DataConverterInterface $converter,
    ) {
        parent::__construct('organization.ConverterPlugin');
    }

    public function configureClient(ClientPluginContext $context, callable $next): void
    {
        // This replaces the Data Converter that the user or an earlier plugin set.
        // Consider how it interacts with other plugins: fail, warn, or wrap it instead.
        $context->setDataConverter($this->converter);
        $next($context);
    }

    public function configureWorkerFactory(WorkerFactoryPluginContext $context, callable $next): void
    {
        $context->setDataConverter($this->converter);
        $next($context);
    }
}
// @@@SNIPEND
