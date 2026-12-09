// @@@SNIPSTART rust-nexus-greeting-contract
use std::time::Duration;

use nexus_rpc::service;
use serde::{Deserialize, Serialize};
use temporalio_client::{
    Client, ClientOptions, Connection, ConnectionOptions, Url, WorkflowStartOptions,
};
use temporalio_macros::{workflow, workflow_methods};
use temporalio_sdk::{
    Runtime, Worker, WorkerOptions, WorkflowContext, WorkflowContextView, WorkflowResult,
    nexus::{
        NexusContext, NexusOperationOptions, NexusServiceClientOptions, TemporalNexusClient,
        TemporalOperationError, TemporalOperationResult, temporal_nexus_service_handler,
    },
};

#[derive(Clone, Deserialize, Serialize)]
struct GreetingInput {
    workflow_id: String,
    name: String,
}

#[service(name = "greeting-service")]
trait GreetingService {
    #[operation(name = "preview")]
    fn preview(name: String) -> String;

    #[operation(name = "greet")]
    fn greet(input: GreetingInput) -> String;
}
// @@@SNIPEND

// @@@SNIPSTART rust-nexus-greeting-sync-handler
struct GreetingHandlers;

#[temporal_nexus_service_handler(service = GreetingService)]
impl GreetingHandlers {
    #[temporal_operation]
    async fn preview(
        &self,
        _ctx: NexusContext,
        _client: TemporalNexusClient,
        name: String,
    ) -> Result<TemporalOperationResult<String>, TemporalOperationError> {
        Ok(TemporalOperationResult::Sync(format!(
            "Preview: Hello, {name}!"
        )))
    }
    // @@@SNIPEND

    // @@@SNIPSTART rust-nexus-greeting-async-handler
    #[temporal_operation]
    async fn greet(
        &self,
        ctx: NexusContext,
        client: TemporalNexusClient,
        input: GreetingInput,
    ) -> Result<TemporalOperationResult<String>, TemporalOperationError> {
        client
            .start_workflow(
                GreetingWorkflow::run,
                input.name,
                WorkflowStartOptions::new(ctx.info().task_queue.clone(), input.workflow_id).build(),
            )
            .await
    }
}

#[workflow]
struct GreetingWorkflow {
    name: String,
}

#[workflow_methods]
impl GreetingWorkflow {
    #[init]
    fn new(_ctx: &WorkflowContextView, name: String) -> Self {
        Self { name }
    }

    #[run]
    async fn run(ctx: &mut WorkflowContext<Self>) -> WorkflowResult<String> {
        Ok(ctx.state(|state| format!("Hello, {}!", state.name)))
    }
}
// @@@SNIPEND

// @@@SNIPSTART rust-nexus-greeting-handler-worker
fn handler_options() -> Result<WorkerOptions, Box<dyn std::error::Error>> {
    Ok(WorkerOptions::new("greeting-handler")
        .register_workflow::<GreetingWorkflow>()?
        .register_nexus_service(GreetingHandlers)?
        .build())
}
// @@@SNIPEND

// @@@SNIPSTART rust-nexus-greeting-caller
#[workflow]
struct GreetingCaller {
    input: GreetingInput,
}

#[workflow_methods]
impl GreetingCaller {
    #[init]
    fn new(_ctx: &WorkflowContextView, input: GreetingInput) -> Self {
        Self { input }
    }

    #[run]
    async fn run(ctx: &mut WorkflowContext<Self>) -> WorkflowResult<String> {
        let service = ctx.nexus_client(
            GreetingService,
            NexusServiceClientOptions::new("greeting-endpoint").build(),
        );
        let input = ctx.state(|state| state.input.clone());
        let options = NexusOperationOptions::builder()
            .schedule_to_close_timeout(Duration::from_secs(30))
            .build();
        let preview = service
            .execute(
                GreetingService::preview,
                input.name.clone(),
                options.clone(),
            )
            .await?;
        let greeting = service
            .execute(GreetingService::greet, input, options)
            .await?;
        Ok(format!("{preview} | {greeting}"))
    }
}
// @@@SNIPEND

// @@@SNIPSTART rust-nexus-greeting-run-workers
#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    let runtime = Runtime::from_current_tokio(Default::default())?;
    let address = Url::parse("http://localhost:7233")?;
    let connection = Connection::connect(ConnectionOptions::new(address).build()).await?;

    let handler_client = Client::new(
        connection.clone(),
        ClientOptions::new("nexus-handler").build(),
    )?;
    let mut handler = Worker::new(&runtime, handler_client, handler_options()?)?;

    let caller_client = Client::new(connection, ClientOptions::new("nexus-caller").build())?;
    let caller_options = WorkerOptions::new("greeting-caller")
        .register_workflow::<GreetingCaller>()?
        .build();
    let mut caller = Worker::new(&runtime, caller_client, caller_options)?;

    tokio::try_join!(handler.run(), caller.run())?;
    Ok(())
}
// @@@SNIPEND
