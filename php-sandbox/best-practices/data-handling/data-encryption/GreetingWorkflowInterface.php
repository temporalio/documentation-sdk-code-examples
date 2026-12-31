<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataEncryption;

use Temporal\Workflow\WorkflowInterface;
use Temporal\Workflow\WorkflowMethod;

#[WorkflowInterface]
interface GreetingWorkflowInterface
{
    #[WorkflowMethod(name: 'EncryptedGreetingWorkflow')]
    public function greet(string $name, string $customerId);
}
