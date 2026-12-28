<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataConversion;

// @@@SNIPSTART php-data-conversion-dto-new-field
final class Customer
{
    public string $name;

    // Added after Workflows that pass a Customer started. The JSON converter
    // doesn't call the constructor, so give a new field a property default.
    public string $tier = 'standard';

    public function __construct(string $name, string $tier = 'standard')
    {
        $this->name = $name;
        $this->tier = $tier;
    }
}
// @@@SNIPEND
