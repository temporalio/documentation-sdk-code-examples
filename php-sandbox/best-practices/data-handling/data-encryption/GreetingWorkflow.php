<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataEncryption;

use Temporal\Common\SearchAttributes\SearchAttributeKey;
use Temporal\Workflow;

class GreetingWorkflow implements GreetingWorkflowInterface
{
    public function greet(string $name, string $customerId)
    {
        // @@@SNIPSTART php-data-encryption-upsert-search-attribute
        // Search Attributes set from Workflow code don't pass through your
        // Data Converter, so they stay readable to the Temporal Service.
        Workflow::upsertTypedSearchAttributes(
            SearchAttributeKey::forKeyword('CustomerId')->valueSet($customerId),
        );
        // @@@SNIPEND

        return "Hello, $name";
    }
}
