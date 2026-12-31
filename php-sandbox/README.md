# PHP sandbox

Composer project for the PHP SDK docs code samples. The project root holds the
[PHP SDK quickstart](https://docs.temporal.io/develop/php/set-up-your-local-php).
Samples for other pages live in a folder per page, such as `workflows/basics/`,
`activities/basics/`, `client/temporal-client/`, `workers/run-worker-process/`,
`platform/observability/`, or `develop/plugins-guide/`, and are autoloaded
through the `classmap` entry in `composer.json`.

## Quickstart

| File | Snippet |
|---|---|
| `src/GreetingActivity.php` | `php-quickstart-activity` |
| `src/SayHelloWorkflow.php` | `php-quickstart-workflow` |
| `worker.php` | `php-quickstart-worker` |
| `client.php` | `php-quickstart-client` |
| `.rr.yaml` | `php-quickstart-rr-yaml` |

### Run it

Requires PHP 8.2+ with the `grpc` extension, and the Temporal CLI.

```sh
composer install
./vendor/bin/rr get        # downloads the RoadRunner binary; keep the existing .rr.yaml
temporal server start-dev  # in another terminal
./rr serve                 # in another terminal; runs worker.php
php client.php             # prints "Result: Hello, Temporal!"
```

## Workflow basics

Samples for [Workflow basics](https://docs.temporal.io/develop/php/workflows/basics)
in `workflows/basics/`.

| File | Snippet |
|---|---|
| `workflows/basics/define/FileProcessingWorkflow.php` | `php-workflow-basics-define` |
| `workflows/basics/Argument.php` | `php-workflow-basics-argument` |
| `workflows/basics/return-values/FileProcessingWorkflow.php` | `php-workflow-basics-return-type` |
| `workflows/basics/custom-name/FileProcessingWorkflow.php` | `php-workflow-basics-custom-name` |
| `workflows/basics/default-name/YourWorkflowDefinitionInterface.php` | `php-workflow-basics-default-name` |
| `workflows/basics/workflow-init/GreetingExample.php` | `php-workflow-basics-workflow-init` |

`workflows/basics/worker.php` registers each Workflow on its own Task Queue.
`workflows/basics/test.sh` starts a dev server and RoadRunner, runs each
Workflow with the Temporal CLI, and checks the result. It needs `jq` and the
`rr` binary in this folder.

```sh
workflows/basics/test.sh
```

## Child Workflows

Samples for [Child Workflows](https://docs.temporal.io/develop/php/workflows/child-workflows)
in `workflows/child-workflows/`.

| File | Snippet |
|---|---|
| `workflows/child-workflows/StubParentWorkflow.php` | `php-child-workflows-stub` |
| `workflows/child-workflows/ExecuteParentWorkflow.php` | `php-child-workflows-execute` |
| `workflows/child-workflows/AbandonParentWorkflow.php` | `php-child-workflows-parent-close-policy` |
| `workflows/child-workflows/worker-keep-abandoned.php` | `php-child-workflows-keep-abandoned-children` |

`ChildWorkflow.php` and `LongRunningChildWorkflow.php` are the children the
parents start. `worker.php` registers them all on the `child-workflows` Task
Queue, and `test.sh` runs each parent the same way as the Workflow basics test.

`CancelableAbandonParentWorkflow.php` starts an Abandon child and waits until
`test.sh` cancels it. `test.sh` runs it on two Workers: `worker.php` with the
default feature flags, where canceling the parent also cancels the child, and
`worker-keep-abandoned.php` (`keep-abandoned.rr.yaml`), which sets
`FeatureFlags::$cancelAbandonedChildWorkflows = false` so the child keeps
running.

```sh
workflows/child-workflows/test.sh
```

## Continue-As-New

Samples for [Continue-As-New](https://docs.temporal.io/develop/php/workflows/continue-as-new)
in `workflows/continue-as-new/`, a smaller version of the samples-php
`SafeMessageHandlers` cluster manager without Activities.

| File | Snippet |
|---|---|
| `workflows/continue-as-new/ClusterManagerInput.php` | `php-continue-as-new-input` |
| `workflows/continue-as-new/MessageHandlerWorkflowInterface.php` | `php-continue-as-new-interface` |
| `workflows/continue-as-new/MessageHandlerWorkflow.php` | `php-continue-as-new-call`, `php-continue-as-new-should-continue-as-new` |

`test.sh` starts the Workflow with `testContinueAsNew`, sends Updates until it
continues as new, and checks that the state carries over into the new run.

```sh
workflows/continue-as-new/test.sh
```

## Workflow timeouts

Samples for [Workflow Timeouts](https://docs.temporal.io/develop/php/workflows/timeouts)
in `workflows/timeouts/`.

| File | Snippet |
|---|---|
| `workflows/timeouts/WorkflowStarter.php` | `php-workflow-timeouts-execution-timeout`, `php-workflow-timeouts-retry-policy` |

`test.php` checks the options the SDK sends when it starts each Workflow. It
doesn't need a Temporal Service or the `grpc` extension: a fake gRPC stub stands
in for the connection, and an interceptor records each request.

```sh
php workflows/timeouts/test.php
```

## Cancellation

Samples for [Cancellation](https://docs.temporal.io/develop/php/workflows/cancellation)
in `workflows/cancellation/`.

| File | Snippet |
|---|---|
| `workflows/cancellation/CancelActivityWorkflow.php` | `php-cancellation-cancel-activity` |
| `workflows/cancellation/MyActivity.php` | `php-cancellation-activity` |
| `workflows/cancellation/CleanupWorkflow.php` | `php-cancellation-cleanup` |

`test.sh` runs the Workflow and checks that the Activity is canceled, runs its
cleanup, and that the Workflow waits for it. It then cancels `CleanupWorkflow`
and checks that its cleanup Activity runs in a detached scope.
`CleanupWithoutDetachWorkflow`, which isn't on the page, calls the cleanup
Activity directly; the test checks that the Activity is never scheduled.

```sh
workflows/cancellation/test.sh
```

## Workflow message passing

Samples for [Workflow message passing](https://docs.temporal.io/develop/php/workflows/message-passing)
in `workflows/message-passing/`, one folder per example. Client code is in
`client/MessagePassingClient.php`. Snippet names start with `php-message-passing-`.

`test.sh` runs every Workflow on a dev server and sends Signals, Queries, and
Updates with the Temporal CLI. `test-client.php` runs the Client code against a
fake Temporal Service, the same way as the Workflow timeouts test, with canned
Workflow, Query, and Update results.

```sh
workflows/message-passing/test.sh
php -d zend.assertions=1 workflows/message-passing/test-client.php
```

## Schedules

Samples for [Schedules](https://docs.temporal.io/develop/php/workflows/schedules)
in `workflows/schedules/`.

| File | Snippet |
|---|---|
| `workflows/schedules/WorkflowStarter.php` | `php-schedules-start-delay`, `php-schedules-cron` |

`test.php` checks the options the SDK sends when it starts each Workflow, the
same way as the Workflow timeouts test. The fake service rejects the second
start of the Cron Workflow as already started, to exercise the `catch` block.

```sh
php workflows/schedules/test.php
```

## Side Effects

Samples for [Side Effects](https://docs.temporal.io/develop/php/workflows/side-effects)
in `workflows/side-effects/`.

| File | Snippet |
|---|---|
| `workflows/side-effects/SideEffectWorkflow.php` | `php-side-effects` |

`test.sh` runs the Workflow and checks that the random number is recorded in the
Event History as a `SideEffect` Marker.

```sh
workflows/side-effects/test.sh
```

## Timers

Samples for [Timers](https://docs.temporal.io/develop/php/workflows/timers)
in `workflows/timers/`.

| File | Snippet |
|---|---|
| `workflows/timers/TimerWorkflow.php` | `php-timers-sleep` |

`test.sh` starts the Workflow and checks that it starts a 300-second Timer.

```sh
workflows/timers/test.sh
```

## Activity basics

Samples for [Activity basics](https://docs.temporal.io/develop/php/activities/basics)
in `activities/basics/`.

| File | Snippet |
|---|---|
| `activities/basics/define/FileProcessingActivities.php` | `php-activity-basics-define` |
| `activities/basics/return-primitive/GreetingActivity.php` | `php-activity-basics-return-primitive` |
| `activities/basics/return-object/GreetingActivity.php` | `php-activity-basics-return-object` |
| `activities/basics/custom-name/FileProcessingActivities.php` | `php-activity-basics-custom-name` |

`test.sh` runs a test Workflow that calls each Activity Type by name, so it
checks the default names, the `#[ActivityMethod]` name, the prefix, and the
return values.

```sh
activities/basics/test.sh
```

## Versioning

Samples for [Versioning](https://docs.temporal.io/develop/php/workflows/versioning)
in `workflows/versioning/`. Each revision of `MyWorkflow` is in its own folder
and namespace, and all of them have the Workflow Type `MyWorkflow`.

| File | Snippet |
|---|---|
| `workflows/versioning/pre-patch/MyWorkflow.php` | `php-versioning-pre-patch` |
| `workflows/versioning/patched/MyWorkflow.php` | `php-versioning-patched` |
| `workflows/versioning/another-patch/MyWorkflow.php` | `php-versioning-another-patch` |
| `workflows/versioning/min-supported-1/MyWorkflow.php` | `php-versioning-min-supported-1` |
| `workflows/versioning/min-supported-2/MyWorkflow.php` | `php-versioning-min-supported-2` |
| `workflows/versioning/cutover/MyWorkflow.php` | `php-versioning-cutover-workflows` |
| `workflows/versioning/worker.php` | `php-versioning-cutover-worker` |

`worker.php` registers the revision named by the `VERSIONING_REVISION`
environment variable. `test.sh` runs each revision in turn, saves an Event
History from each, and replays the older histories against the newer revisions
with `replay.php` (the SDK's `WorkflowReplayer`, which talks to RoadRunner over
its RPC port).

```sh
workflows/versioning/test.sh
```

## Activity Execution

Samples for [Activity Execution](https://docs.temporal.io/develop/php/activities/execution)
in `activities/execution/`. The Greeting examples reuse the Greeting Activity
from `activities/basics/return-primitive/`.

| File | Snippet |
|---|---|
| `activities/execution/FileProcessingActivitiesImpl.php` | `php-activity-execution-implementation` |
| `activities/execution/GreetingWorkflow.php` | `php-activity-execution-get-result` |
| `activities/execution/MultipleStubsWorkflow.php` | `php-activity-execution-multiple-stubs` |
| `activities/execution/GreetingLocalActivityInterface.php` | `php-activity-execution-local-activity-interface` |
| `activities/execution/LocalActivityWorkflow.php` | `php-activity-execution-local-activity` |

The S3 Activities use the AWS SDK for PHP (`aws/aws-sdk-php`).
`test-activities.php` calls them with an `S3Client` whose HTTP handler is the
SDK's `MockHandler`, so it needs no AWS account. `test.sh` runs the Workflows
and checks each Activity's Start-To-Close Timeout. It checks that the Local
Activity records a marker instead of scheduling an Activity Task, and that
`LocalActivityWrongOptionsWorkflow`, which isn't on the page, fails because it
passes `ActivityOptions` to a Local Activity stub.

```sh
php activities/execution/test-activities.php
activities/execution/test.sh
```

## Asynchronous Activity Completion

Samples for [Asynchronous Activity Completion](https://docs.temporal.io/develop/php/activities/asynchronous-activity)
in `activities/asynchronous-activity/`. The async-completion Activity is based on
the samples-php `AsyncActivityCompletion` sample.

| File | Snippet |
|---|---|
| `activities/asynchronous-activity/ParallelGreetingWorkflow.php` | `php-async-activity-parallel` |
| `activities/asynchronous-activity/GreetingActivity.php` | `php-async-activity-complete-async` |
| `activities/asynchronous-activity/ActivityCompletion.php` | `php-async-activity-complete-by-token`, `php-async-activity-fail-by-token` |

`test.sh` runs the Workflows on a dev server: it checks that `Workflow::async`
starts both coroutines' first Activities together, and that the async Activity
stays open after its function returns until `temporal activity complete`
completes it. `test-client.php` checks the completion and failure requests the
Client code sends, against a fake Temporal Service.

```sh
activities/asynchronous-activity/test.sh
php activities/asynchronous-activity/test-client.php
```

## Activity timeouts

Samples for [Activity Timeouts](https://docs.temporal.io/develop/php/activities/timeouts)
in `activities/timeouts/`.

| File | Snippet |
|---|---|
| `activities/timeouts/TimeoutWorkflow.php` | `php-activity-timeouts-schedule-to-close` |
| `activities/timeouts/RetryPolicyWorkflow.php` | `php-activity-timeouts-retry-policy` |
| `activities/timeouts/RetryDelayActivity.php` | `php-activity-timeouts-next-retry-delay` |
| `activities/timeouts/FileProcessingActivitiesImpl.php` | `php-activity-timeouts-heartbeat` |

`Downloader.php` stands in for a client that downloads in chunks and reports
progress. `test.sh` checks the timeouts and Retry Policy each Activity is
scheduled with, that a non-retryable exception isn't retried, that
`nextRetryDelay` replaces a 60-second retry interval, and that Heartbeats keep a
5-second download alive past a 2-second Heartbeat Timeout.

```sh
activities/timeouts/test.sh
```

## Temporal Client

Samples for [Temporal Client](https://docs.temporal.io/develop/php/client/temporal-client)
in `client/temporal-client/`. Snippet names start with `php-client-`.

- `connect/` holds the scripts that create a connection (dev server, Temporal
  Cloud with mTLS or an API key, RPC retry options, RPC timeout). They need the
  `grpc` extension to run, so `phpstan.neon` checks them with PHPStan instead.
- `rr-cloud.yaml` is the RoadRunner configuration for a Worker that connects to
  Temporal Cloud with mTLS.
- `ClientExamples.php` and `MoneyTransferExamples.php` hold the Client code that
  takes an existing client. `test-client.php` runs it against a fake Temporal
  Service.
- `updates/` and `money-transfer/` hold the two `AccountTransferWorkflowInterface`
  definitions from the page, with implementations that `worker.php` runs.

`test.sh` runs the Workflows on a dev server and drives them with the Temporal
CLI, then runs PHPStan, lints `rr-cloud.yaml`, and runs `test-client.php`.

```sh
client/temporal-client/test.sh
```

## Run a Worker

Samples for [Run a Worker](https://docs.temporal.io/develop/php/workers/run-worker-process)
in `workers/run-worker-process/`. Snippet names start with `php-run-worker-`.

- `worker.php` and `.rr.yaml` are the Worker file and RoadRunner configuration
  from the page. `tuned.rr.yaml` is the tuned configuration from the page.
- `WorkerExamples.php` holds the other examples: Task Queue name,
  `WorkerOptions`, API key credentials, registering types, an Activity factory,
  and an Activity finalizer. `examples-worker.php` combines them into a Worker
  and sets the feature flag from the page.
- `Container.php` and `Kernel.php` stand in for an application's dependency
  injection container and kernel.

`test.sh` runs `worker.php` under RoadRunner with the page's `.rr.yaml`
(address and RPC port overridden for the dev server) and `examples-worker.php`
with `examples.rr.yaml`, then runs a Workflow on each Task Queue and checks that
the finalizer's `echo` output reached the RoadRunner log after each Activity.
It then runs `worker.php` with `tuned.rr.yaml`, with `max_jobs` lowered to 2,
and checks that RoadRunner starts 4 Activity processes and 1 Workflow process,
replaces Activity processes but not the Workflow process, and replaces every
process on `rr reset`.

```sh
workers/run-worker-process/test.sh
```

## Observability

Samples for [Observability](https://docs.temporal.io/develop/php/platform/observability)
in `platform/observability/`. Snippet names start with `php-observability-`.

- `MyWorkflow.php` logs with `Workflow::getLogger()`. `WorkerSetup.php` holds
  the Worker examples (logging in replay, a custom PSR-3 logger in
  `MyLogger.php`). `worker.php` and `worker-custom-logger.php` run them.
- `OrderWorkflow.php` holds the Update handlers that upsert and remove a Search
  Attribute. `ClientExamples.php` lists Workflows and starts one with Search
  Attributes.

`test.sh` starts a dev server with the `DestinationTime` and `OrderId` Search
Attributes, runs both Workers, checks the log output and the Search Attribute
Updates, and runs `test-client.php` against a fake Temporal Service.

```sh
platform/observability/test.sh
```

## Enriching the UI

Samples for [Enriching the user interface](https://docs.temporal.io/develop/php/platform/enriching-ui)
in `platform/enriching-ui/`.

| File | Snippet |
|---|---|
| `platform/enriching-ui/start-workflow.php` | `php-enriching-ui-start-workflow` |
| `platform/enriching-ui/AsyncStart.php` | `php-enriching-ui-start-async` |
| `platform/enriching-ui/TimerSummaryWorkflow.php` | `php-enriching-ui-timer-summary` |
| `platform/enriching-ui/ActivitySummaryWorkflow.php` | `php-enriching-ui-activity-summary` |

`test.sh` runs the Workflows on a dev server and checks the Timer and Activity
summaries in the Event History, then runs `test-client.php`, which runs
`start-workflow.php` against a fake Temporal Service and checks the static
summary and details it sends.

```sh
platform/enriching-ui/test.sh
```

## Testing

Samples for [Testing](https://docs.temporal.io/develop/php/best-practices/testing-suite)
in `best-practices/testing-suite/`, laid out like a project's `tests/` folder.
Snippet names start with `php-testing-`.

- `tests/worker.test.php` and `tests/.rr.test.yaml` run a Worker whose Activities
  can be mocked with `ActivityMocker`.
- `tests/SimpleWorkflowTestCase.php` and `tests/SimpleWorkflowFailureTestCase.php`
  are the PHPUnit test cases, and `tests/bootstrap*.php` and `phpunit.xml` set
  up the time-skipping test server. These need the `grpc` extension and the
  `temporal-test-server` binary, so `phpstan.neon` checks them statically.
- `ReplayExamples.php` holds the replay examples.

`test.sh` runs the mocking Worker on a dev server and sets mocks the way the test
case does, runs the replay examples (`tests/test-replay.php`), and runs the
static checks.

```sh
best-practices/testing-suite/test.sh
```

## Payload conversion

Samples for [Payload conversion](https://docs.temporal.io/develop/php/best-practices/data-handling/data-conversion)
in `best-practices/data-handling/data-conversion/`.

| File | Snippet |
|---|---|
| `best-practices/data-handling/data-conversion/MoneyPayloadConverter.php` | `php-data-conversion-custom-payload-converter` |
| `best-practices/data-handling/data-conversion/Converters.php` | `php-data-conversion-create-converter` |
| `best-practices/data-handling/data-conversion/Converters.php` | `php-data-conversion-set-worker-converter` |
| `best-practices/data-handling/data-conversion/Converters.php` | `php-data-conversion-set-client-converter` |
| `best-practices/data-handling/data-conversion/Customer.php` | `php-data-conversion-dto-new-field` |

`test.php` needs no Temporal Service. It round-trips a `Money` value through
the converter, and decodes a payload written before `Customer::$tier` existed
into `Customer` (property default) and `PromotedCustomer` (promoted
constructor default, which isn't applied).

```sh
php best-practices/data-handling/data-conversion/test.php
```

## Payload encryption

Samples for [Payload encryption](https://docs.temporal.io/develop/php/best-practices/data-handling/data-encryption)
in `best-practices/data-handling/data-encryption/`.

| File | Snippet |
|---|---|
| `best-practices/data-handling/data-encryption/EncryptingDataConverter.php` | `php-data-encryption-converter` |
| `best-practices/data-handling/data-encryption/Keys.php` | `php-data-encryption-create-converter` |
| `best-practices/data-handling/data-encryption/worker.php` | `php-data-encryption-set-worker-converter` |
| `best-practices/data-handling/data-encryption/Clients.php` | `php-data-encryption-set-client-converter` |
| `best-practices/data-handling/data-encryption/GreetingWorkflow.php` | `php-data-encryption-upsert-search-attribute` |

`test.sh` starts a dev server with the `CustomerId` Search Attribute and a
Worker that uses `EncryptingDataConverter`, runs the Workflow with the
Temporal CLI, and checks that the result is stored encrypted and that the
Search Attribute set from Workflow code is not. It then starts
`worker-raw-values.php`, whose converter also encrypts `RawValue` Payloads,
and checks that RoadRunner exits because it can't decode the Worker's startup
handshake. Last, `test-client.php` checks key rotation and a Client that
uses the converter, against a fake Temporal Service. It needs `openssl` and
`jq`.

```sh
best-practices/data-handling/data-encryption/test.sh
```

## Environment configuration

Samples for the PHP tabs on
[Environment configuration](https://docs.temporal.io/develop/environment-configuration)
in `develop/environment-configuration/`. They load profiles with
`ConfigClient::load()`, which needs the `internal/toml` package for TOML files.

| File | Snippet |
|---|---|
| `develop/environment-configuration/EnvConfigExamples.php` | `php-envconfig-load-default`, `php-envconfig-load-from-file` |

`test.php` loads the profiles in `config.toml` and checks that environment
variables override the file. It then runs each example; without the grpc
extension, `WorkflowClient::create()` throws after the profile has loaded, and
the test accepts that error. It needs no server.

```sh
php develop/environment-configuration/test.php
```

## Task Queue Priority and Fairness

Samples for the PHP tabs on
[Task Queue Priority and Fairness](https://docs.temporal.io/develop/task-queue-priority-fairness)
in `develop/task-queue-priority-fairness/`.

| File | Snippet |
|---|---|
| `develop/task-queue-priority-fairness/ClientExamples.php` | `php-priority-workflow`, `php-fairness-workflow` |
| `develop/task-queue-priority-fairness/ChargeCustomerWorkflow.php` | `php-priority-activity`, `php-priority-child-workflow` |
| `develop/task-queue-priority-fairness/FairChargeCustomerWorkflow.php` | `php-fairness-activity`, `php-fairness-child-workflow` |

`test.sh` runs both Workflows on a dev server and checks the priority key,
fairness key, and fairness weight on the Activity and Child Workflow events.
It then runs `test-client.php`, which checks the Priority each Client example
sends, against a fake Temporal Service.

```sh
develop/task-queue-priority-fairness/test.sh
```

## Plugins

Samples for the PHP tabs in the
[Plugins guide](https://docs.temporal.io/develop/plugins-guide) in
`develop/plugins-guide/`. Each plugin extends `AbstractPlugin` and has its own
name, because `PluginRegistry` rejects two plugins with the same name.

| File | Snippet |
|---|---|
| `develop/plugins-guide/ActivityPlugin.php` | `php-plugin-activity` |
| `develop/plugins-guide/WorkflowPlugin.php` | `php-plugin-workflow` |
| `develop/plugins-guide/ConverterPlugin.php` | `php-plugin-converter` |
| `develop/plugins-guide/InterceptorPlugin.php` | `php-plugin-interceptors` |
| `develop/plugins-guide/worker.php` | `php-plugin-register-worker` |
| `develop/plugins-guide/ClientExamples.php` | `php-plugin-register-client` |

`test.sh` runs a Worker with all four plugins on a dev server. It checks that
the plugins registered `HelloWorkflow` and `SomeActivity`, that the Worker
interceptor wrote its log line, and that the Workflow result was written by
the Data Converter from the plugin (`MoneyPayloadConverter` from the Payload
conversion samples). It then runs `test-client.php`, which checks the Client
interceptor, the Client Data Converter, and the duplicate-name error against a
fake Temporal Service.

```sh
develop/plugins-guide/test.sh
```

## Worker Versioning

Samples for the PHP tabs on
[Configure a Worker for Versioning](https://docs.temporal.io/production-deployment/worker-deployments/worker-versioning/configure-worker)
and [Roll out and pin](https://docs.temporal.io/production-deployment/worker-deployments/worker-versioning/roll-out-and-pin)
in `production-deployment/worker-versioning/`.

| File | Snippet |
|---|---|
| `production-deployment/worker-versioning/worker.php` | `php-worker-versioning-configure-worker` |
| `production-deployment/worker-versioning/HelloWorldInterface.php` | `php-worker-versioning-pinned-interface` |
| `production-deployment/worker-versioning/HelloWorld.php` | `php-worker-versioning-pinned` |

`test.sh` runs the Worker with Build ID `1.0` on a dev server, makes that
version current with the Temporal CLI, and checks that `HelloWorld` runs
Pinned and `GreetingWorkflow` gets the Worker's AutoUpgrade default.

```sh
production-deployment/worker-versioning/test.sh
```

## Snipsync markers

The PHP files put the Snipsync start marker inside a `<?php ... ?>` first line,
followed by a second `<?php`, so the snippet on the docs page includes the
opening tag. See
[Snipsync markers](../README.md#snipsync-markers).
