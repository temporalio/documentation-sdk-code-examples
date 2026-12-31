<?php
declare(strict_types=1);

// Worker whose Data Converter also encrypts RawValue Payloads. test.sh checks
// that RoadRunner fails to start it. Serves the data-encryption-raw-values
// Task Queue.

use App\BestPractices\DataHandling\DataEncryption\EncryptRawValuesDataConverter;
use App\BestPractices\DataHandling\DataEncryption\GreetingWorkflow;
use App\BestPractices\DataHandling\DataEncryption\Keys;
use Temporal\WorkerFactory;

ini_set('display_errors', 'stderr');
require __DIR__ . '/../../../vendor/autoload.php';

$factory = WorkerFactory::create(converter: new EncryptRawValuesDataConverter(Keys::converter()));

$factory->newWorker('data-encryption-raw-values')->registerWorkflowTypes(GreetingWorkflow::class);

$factory->run();
