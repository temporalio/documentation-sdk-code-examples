<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\Interceptor\ActivityInbound\ActivityInput;
use Temporal\Interceptor\ActivityInboundInterceptor;

// Writes a line to the RoadRunner log before each Activity runs.
final class SomeWorkerInterceptor implements ActivityInboundInterceptor
{
    public function handleActivityInbound(ActivityInput $input, callable $next): mixed
    {
        echo "SomeWorkerInterceptor: Activity started\n";
        return $next($input);
    }
}
