<?php
declare(strict_types=1);

namespace App\Activities\Execution;

class GreetingLocalActivity implements GreetingLocalActivityInterface
{
    public function formatGreeting(string $greeting, string $name): string
    {
        return "{$greeting}, {$name}!";
    }
}
