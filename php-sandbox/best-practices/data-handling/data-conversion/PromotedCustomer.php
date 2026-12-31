<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataConversion;

/**
 * The same DTO with constructor property promotion. test.php shows that the
 * default of a promoted parameter isn't applied to an old payload.
 */
final class PromotedCustomer
{
    public function __construct(
        public string $name,
        public string $tier = 'standard',
    ) {}
}
