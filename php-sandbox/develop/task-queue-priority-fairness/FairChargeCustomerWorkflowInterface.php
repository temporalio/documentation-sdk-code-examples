<?php
declare(strict_types=1);

namespace App\Develop\TaskQueuePriorityFairness;

use Temporal\Workflow\WorkflowInterface;
use Temporal\Workflow\WorkflowMethod;

#[WorkflowInterface]
interface FairChargeCustomerWorkflowInterface
{
    #[WorkflowMethod(name: 'FairChargeCustomer')]
    public function run(string $customerId);
}
