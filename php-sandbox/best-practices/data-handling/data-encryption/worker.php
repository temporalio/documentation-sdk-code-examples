<?php
declare(strict_types=1);

// Worker for the Payload encryption page. Serves the data-encryption Task Queue.

use App\BestPractices\DataHandling\DataEncryption\GreetingWorkflow;
use App\BestPractices\DataHandling\DataEncryption\Keys;
use Temporal\WorkerFactory;

ini_set('display_errors', 'stderr');
require __DIR__ . '/../../../vendor/autoload.php';

$converter = Keys::converter();

// @@@SNIPSTART php-data-encryption-set-worker-converter
$factory = WorkerFactory::create(converter: $converter);
// @@@SNIPEND

$factory->newWorker('data-encryption')->registerWorkflowTypes(GreetingWorkflow::class);

$factory->run();
