<?php
declare(strict_types=1);

namespace App\Develop\TaskQueuePriorityFairness;

use Temporal\Workflow\WorkflowInterface;
use Temporal\Workflow\WorkflowMethod;

#[WorkflowInterface]
interface ChargeCustomerWorkflowInterface
{
    #[WorkflowMethod(name: 'ChargeCustomer')]
    public function run(string $customerId);
}
