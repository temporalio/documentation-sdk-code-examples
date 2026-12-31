<?php
declare(strict_types=1);

namespace App\Develop\PluginsGuide;

use Temporal\Activity\ActivityInterface;
use Temporal\Activity\ActivityMethod;

#[ActivityInterface]
final class SomeActivity
{
    #[ActivityMethod]
    public function someActivity(): string
    {
        return 'some result';
    }
}
