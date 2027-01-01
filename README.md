# FMZ ExampleEntity

**English** · [Polski](README.pl.md)

One entity, two public commands, one query and a local event subscriber. [ExampleEntityUsage.java](src/test/java/com/filipmikolajzeglen/example/ExampleEntityUsage.java) contains the Java calls. [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) runs them against PostgreSQL and checks the SQL.

## Arguments

`Input` and `Choice` come from `com.filipmikolajzeglen.values`. The input assembler preserves the caller's intent.

| Field | Omitted | Supplied |
| --- | --- | --- |
| `Choice<Boolean> active` on creation | `Choice.useDefault()` lets the command apply true | `Choice.of(false)` creates an inactive entity |
| `Input<String> description` on update | `Input.omitted()` keeps the description | `Input.of("Text")` changes it and `Input.of(null)` clears it |
| `Input<Boolean> active` in a query | No filter | `Input.of(false)` selects inactive records |

Updates require an ID. An explicit null cannot replace `label`, `minutes` or `active` on writes. Use `ResultStrategy.optional()` for a result with zero or one element. It returns `Optional`.

## Domain values and validation

| Field | Java DTO | Model and storage |
| --- | --- | --- |
| `id` | `ExampleEntityId` | JPA generates a `Long`. The query unwraps the ID for filtering. The result assembler wraps the retrieved value. |
| `label` | `String` | [ExampleLabel](src/main/java/com/filipmikolajzeglen/example/ExampleLabel.java) rejects blank input and strips surrounding whitespace. Its converter stores text. |
| `minutes` | `ExampleMinutes` | [ExampleMinutes](src/main/java/com/filipmikolajzeglen/example/ExampleMinutes.java) requires a positive `int`. [ExampleMinutesConverter](src/main/java/com/filipmikolajzeglen/example/ExampleMinutesConverter.java) stores an integer and uses the same constructor on read. |

In Java use `new ExampleMinutes(15)` and `new ExampleEntityId(1L)`. Both remain numbers in JSON. The update assembler uses `Assembler.input` to convert `Input<String>` into `Input<ExampleLabel>` and passes `Input<ExampleMinutes>` through.

With a `jakarta.validation.Validator` bean, `@EnableCqrs` validates each dispatched operation, including the DTO before assembly and the internal operation before execution. `Input<@NotNull ExampleMinutes>` accepts omission. Explicit null raises `ConstraintViolationException`. `ValidationErrors.from(exception)` returns errors with `path`, `code` and `message`. For a VO constructor, `InvalidValueException.at("minutes")` returns the same structure with a code such as `minutes.positive`.

Tests let Hibernate create the schema. For an existing database validate stored data and migrate `NOT NULL` and `CHECK` constraints. SQL `trim` covers ordinary spaces, whereas Java `isBlank` recognizes additional whitespace.

## Full entity or selected columns

```java
var full = ExampleEntityQuery.builder()
      .withActive(Input.of(true))
      .build();

var partial = ExampleEntityQuery.builder()
      .withActive(Input.of(true))
      .withColumns(Input.of(List.of(ExampleEntity::getLabel, ExampleEntity::getMinutes)))
      .build();

var entities = dispatcher.perform(full, ResultStrategy.all());
var rows = dispatcher.perform(partial, ResultStrategy.all());
```

[ExampleEntityQuery](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQuery.java) holds `id`, `active`, `minutes` and `columns`. It copies the selected columns in the constructor. `Input<Collection<Getter<ExampleEntity, ?>>>` allows references to attributes of different types.

```java
var query = DatabaseQuery.builder(ExampleEntity.class)
      .optionally().columns(columns)
      .property(ExampleEntity::getId).optionally().equalTo(id.map(ExampleEntityId::value))
      .property(ExampleEntity::getMinutes).optionally().equalTo(minutes)
      .property(ExampleEntity::getActive).optionally().equalTo(active)
      .orderBy(ExampleEntity::getLabel, Order.Direction.ASC)
      .build();

return context.perform(query, resultStrategy);
```

Omitting `withColumns` or passing `Input.of(List.of())` loads the full entity. Selecting label and minutes with `all()` fetches just these columns. Other fields remain null. Duplicate properties fail before SQL. Use `select` for a fixed, nonempty selection. `optionally().columns(columns)` preserves an existing selection on omission or an empty list. Clear it with `selectAll()`. `Input.of(null)` is invalid for columns. For `equalTo` it means SQL `IS NULL`. Partial entities are read-only. Filters and sorting may reference unselected properties.

## Bidirectional cursor pagination

```java
var query = ExampleEntityQueryDTO.builder()
      .withActive(Input.of(true))
      .withColumns(Input.of(List.of(ExampleEntityColumn.LABEL)))
      .build();

var first = dispatcher.perform(query,
      ResultStrategy.<ExampleEntityDTO>cursor(20).orderedByDesc("minutes"));

if (first.hasNext()) {
    var next = dispatcher.perform(query,
          ResultStrategy.<ExampleEntityDTO>cursor(20, first.getNextCursor())
                .orderedByDesc("minutes"));
    if (next.hasPrevious()) {
        var back = dispatcher.perform(query,
              ResultStrategy.<ExampleEntityDTO>cursor(20, next.getPreviousCursor())
                    .orderedByDesc("minutes"));
    }
}
```

Each call runs one SQL statement. The database orders by minutes descending, then label and ID ascending. SQL reads `label`, `minutes` and `id`, while the public DTO exposes only the requested label. The assembler sees at most 20 visible rows. An extra row detects further results. The next token comes from the last visible row and the previous token from the first. Call `cursor(limit, token)` in either direction. A backward read reverses comparisons and database order, then restores display order before assembly.

Check `hasPrevious()` and `hasNext()`. The first page has no previous cursor, the last has no next cursor, and an empty result has neither. A continuation uses `EXISTS` in the same statement to check the opposite side under the current filters. The `activeLabels` example traverses three pages and returns to the first.

Use `cursor` for sequential access, `paged` for page numbers and totals, and `sliced` for offsets without a total count. Keep the same filters and order across requests. Changes to ordering values can move records between pages. The unsigned Base64 token contains readable sort keys, including unselected fields. Reapply access restrictions on each call and protect sensitive keys at the API boundary.

## DTOs and assemblers

```java
var created = dispatcher.execute(ExampleEntityCreateCommandDTO.builder()
      .withLabel("A").withMinutes(new ExampleMinutes(15)).build());

var updated = dispatcher.execute(ExampleEntityUpdateCommandDTO.builder()
      .withId(created.getId())
      .withMinutes(Input.of(new ExampleMinutes(30)))
      .withActive(Input.of(false))
      .withDescription(Input.of("Opis"))
      .build());

var query = ExampleEntityQueryDTO.builder()
      .withActive(Input.of(false))
      .withMinutes(Input.of(new ExampleMinutes(30)))
      .withColumns(Input.of(List.of(ExampleEntityColumn.LABEL, ExampleEntityColumn.MINUTES)))
      .build();

var rows = dispatcher.perform(query, ResultStrategy.all());
```

[ExampleEntityQueryAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQueryAssembler.java) translates public column names to entity getters. [ExampleEntityDTOAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityDTOAssembler.java) uses `StandardMapper` for the query and both commands. The DTO uses nullable `Boolean` and `ExampleMinutes`. Omitted fields and SQL NULL both appear as null.

| Internal operation | Input assembler | Behaviour |
| --- | --- | --- |
| [ExampleEntityCreateCommand](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommand.java) | [ExampleEntityCreateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommandAssembler.java) | Persists the new entity with `DatabaseCommand.create`. |
| [ExampleEntityUpdateCommand](src/main/java/com/filipmikolajzeglen/example/ExampleEntityUpdateCommand.java) | [ExampleEntityUpdateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityUpdateCommandAssembler.java) | Loads the full entity by ID and calls `update`. JPA writes changes at transaction commit. |
| [ExampleEntityQuery](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQuery.java) | [ExampleEntityQueryAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQueryAssembler.java) | Passes selected columns and optional filters to `DatabaseQuery`. |

[ExampleEntity](src/main/java/com/filipmikolajzeglen/example/ExampleEntity.java) requires domain values on creation and preserves omitted fields on update. `@Version` protects concurrent writes. Spring registers assemblers using `@Component` and `@EnableCqrs`. The create executor and autonomous update command implement `execute`. The query implements `perform`.

## Partial update JSON

`@EnableCqrs` supplies the Jackson module. [ExampleConfiguration](src/main/java/com/filipmikolajzeglen/example/ExampleConfiguration.java) registers two `ScalarCodec` beans for IDs and minutes. `30` is valid. `30.0`, `30.5`, `"30"` and overflow fail before SQL. The first command preserves the description.

```json
{"id":1,"minutes":{"value":30}}
```

The second command clears just the description.

```json
{"id":1,"description":{"value":null}}
```

`"description":{}` omits the field. A bare `"description":null` is invalid because the wrapper is required.

## Where does the transaction end?

Two tests in [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) use the same [failing assembler](src/test/java/com/filipmikolajzeglen/example/MappingFailureCommandAssembler.java) after PostgreSQL generates an ID. A public command dispatched through `CommandAssembler` still has an active transaction. The exception rolls the insert back. For a standalone `CommandAdapter` without an outer transaction the insert has already committed. Retrying the whole command could duplicate it.

Each call for a cursor page is a separate read unless the caller supplies a wider transaction. The cursor carries a position across calls. It does not preserve a database snapshot.

### Can the outer command save a fallback?

[ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) exercises three cases on PostgreSQL.

1. `RecoverCommand` catches an exception thrown by the inner command’s result assembler after an insert. Its fallback insert also reaches PostgreSQL. The shared transaction is `rollback-only`, so both inserts roll back. The caller receives `CommandRollbackException` with the assembler failure as its cause.
2. A blank label fails validation before the inner command enters its transaction interceptor. `RecoverCommand` can catch the validation error and commit the fallback.
3. `StaleUpdateCommand` loads a row and a second connection commits a competing change. Hibernate detects the stale `@Version` during commit. The caller receives Spring’s `OptimisticLockingFailureException` and the competing change stays in the database.

## Local execution context

[ExampleEntityUsage.createWithCorrelation](src/test/java/com/filipmikolajzeglen/example/ExampleEntityUsage.java) attaches the caller's `UUID requestId` to one dispatch. Both DTO assemblers and nested operations can read it without adding it to the command or the entity.

```java
var execution = ExecutionContext.empty().with(ExampleEntityContext.CORRELATION_ID, requestId);
var command = ExampleEntityCreateCommandDTO.builder()
      .withLabel("A").withMinutes(new ExampleMinutes(15)).build();
return dispatcher.withContext(execution).execute(command);
```

[ExampleEntityContext](src/main/java/com/filipmikolajzeglen/example/ExampleEntityContext.java) declares `CORRELATION_ID` with `ContextKey.forAfterCommit`. When the key is present, [ExampleEntityCreateCommandExecutor](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommandExecutor.java) reads it from `ExecutionContextProvider.current()` in the callback and publishes a local Spring [ExampleEntityCreationReceipt](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreationReceipt.java). Rollback, including a failure in the result assembler, discards the callback and the Outbox write.

The local receipt has no delivery retries. The durable `ExampleEntityCreatedEvent` keeps its v1 payload and independent message ID. The Outbox has a separate export policy.

## MDC and application policies

[ExampleConfiguration](src/main/java/com/filipmikolajzeglen/example/ExampleConfiguration.java) selects four log fields and defines a rule for the audit command. The rest of the dispatch API stays the same.

```java
@Bean
MdcContext mdcContext()
{
   return MdcContext.of(ExampleEntityContext.CORRELATION_ID, InboxContext.CAUSATION_ID)
         .with(InboxContext.MESSAGE_ID, "messageId")
         .with(InboxContext.SUBSCRIBER_ID, "subscriberId");
}

@Bean
ExecutionPolicy creationLogPolicy()
{
   return ExecutionPolicy.forOperation(ExampleEntityLogCreationCommand.class, (context, command) -> {
      if (context.find(InboxContext.MESSAGE_ID).isEmpty()
            || !ExampleEntityEventSubscriber.SUBSCRIBER.equals(context.find(InboxContext.SUBSCRIBER_ID).orElse(null)))
      {
         throw new IllegalStateException("The creation log requires Inbox subscriber "
               + ExampleEntityEventSubscriber.SUBSCRIBER);
      }
   });
}
```

Follow a call to `createWithCorrelation` in the test output. The Logback pattern in [logback-test.xml](src/test/resources/logback-test.xml) reads individual fields via `%X{correlationId}`, `%X{messageId}`, `%X{causationId}` and `%X{subscriberId}`.

| Stage | Managed MDC fields |
|---|---|
| Create DTO, mapped command and local callback after commit | `correlationId` |
| Outbox transport | The worker gets `message.metadata()`. It does not inherit the producer's MDC. |
| Inbox and audit command | `messageId`, `subscriberId` and any imported `correlationId` or `causationId` |
| Return, exception or duplicate | Previous fields restored on the calling thread |

`creationLogPolicy` checks for a message ID and the configured subscriber before the executor can write. A rejection propagated out of Inbox rolls back the receipt and audit transaction. [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) checks the actual log events, a direct call with forged MDC fields, a wrong subscriber and successful redelivery.

This rule checks the delivery context. A local caller can construct a snapshot. Authenticate users and authorize access in the application using a trusted service. Keep credentials and personal data out of MDC and message headers.

## Transactional outbox

[ExampleEntityCreateCommandExecutor](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommandExecutor.java) saves the row and enqueues a typed event in one transaction. The caller still uses `dispatcher.execute(createDTO)`. An assembler failure rolls back both writes.

```java
var entity = context.execute(DatabaseCommand.create(command.newEntity()));
context.execute(EventPublishCommand.of(new ExampleEntityCreatedEvent(new ExampleEntityId(entity.getId()))));
return entity;
```

[ExampleEntityCreatedEvent](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreatedEvent.java) keeps the original `example-entity.created.v1` topic and numeric JSON payload. The stable UUID travels in the envelope. Pending v1 messages can still be consumed. The [sender](src/main/java/com/filipmikolajzeglen/example/ExampleEntityOutboxSender.java) uses synchronous Spring events as a local transport.

### Correlation after restart

[ExampleConfiguration](src/main/java/com/filipmikolajzeglen/example/ExampleConfiguration.java) selects the same key used by `createWithCorrelation` for durable delivery.

```java
@Bean
OutboxContext outboxContext()
{
   return OutboxContext.of(ExampleEntityContext.CORRELATION_ID).withCausationId();
}
```

The example writes `correlationId` to `fmz_outbox.metadata_json` in the same transaction as the entity. [ExampleEntityOutboxSender](src/main/java/com/filipmikolajzeglen/example/ExampleEntityOutboxSender.java) forwards the entire envelope to local Spring listeners. `message.metadata().get("correlationId")` contains the original UUID as text on every retry. A call without that key writes SQL `NULL` and delivers an empty map. Two messages with the same correlation ID still produce two audit entries because Inbox deduplicates by subscriber and message ID.

For a database created by the previous version, apply [outbox-add-metadata.sql](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/src/main/resources/fmz/outbox-add-metadata.sql) first.

## Transactional Inbox

The receiver explicitly imports correlation and causation for local and Kafka deliveries.

```java
@Bean
InboxContext inboxContext()
{
   return InboxContext.of(ExampleEntityContext.CORRELATION_ID, InboxContext.CAUSATION_ID);
}
```

[ExampleEntityLogCreationCommandExecutor](src/main/java/com/filipmikolajzeglen/example/ExampleEntityLogCreationCommandExecutor.java) reads `ExecutionContextProvider.current()` in the receiving transaction. [example-creation-log.sql](src/main/resources/example-creation-log.sql) adds three nullable UUID columns, including for an existing example table. `message_id` comes from the envelope. `correlation_id` and `causation_id` stay null when absent. Redelivery writes no second audit row. The original `example-entity.created.v1` payload stays numeric.

[ExampleEntityUsage](src/test/java/com/filipmikolajzeglen/example/ExampleEntityUsage.java) also demonstrates a Kafka consumer. The application uses local Spring delivery by default. Kafka clients are test-scoped, so the example does not require a broker.

```java
InboxResult receiveFromKafka(ConsumerRecord<String, String> record)
{
   return dispatcher.execute(KafkaInbox.receive(ExampleEntityEventSubscriber.SUBSCRIBER, record));
}
```

The same subscriber ID makes a local replay of a Kafka message a duplicate. Commit offsets only after the receiving transaction commits. For messages published from this delivery, `withCausationId()` sets the current envelope UUID as the immediate cause. See [the Kafka integration test](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/src/test/groovy/com/filipmikolajzeglen/cqrs/persistence/kafka/KafkaDeliverySpec.groovy) for a real broker and three linked messages.

[ExampleConfiguration](src/main/java/com/filipmikolajzeglen/example/ExampleConfiguration.java) registers a subscription. [ExampleEntityEventSubscriber](src/main/java/com/filipmikolajzeglen/example/ExampleEntityEventSubscriber.java) delegates every delivery to the dispatcher.

```java
@Bean
EventSubscription<ExampleEntityCreatedEvent> exampleEntityCreatedSubscription() {
   return EventSubscription.of(ExampleEntityEventSubscriber.SUBSCRIBER, ExampleEntityCreatedEvent.class,
         event -> new ExampleEntityLogCreationCommand(event.id()));
}
```

```java
dispatcher.execute(EventReceiveCommand.of(SUBSCRIBER, message));
```

`example-creation-log` identifies the logical subscriber. Inside a new receiver transaction the Inbox inserts `(subscriber_id, message_id)` and the [command executor](src/main/java/com/filipmikolajzeglen/example/ExampleEntityLogCreationCommandExecutor.java) inserts an audit row in [example_creation_log](src/main/resources/example-creation-log.sql). There is deliberately no unique constraint on the audit table. The Inbox prevents the repeated insert. A rollback removes both writes.

[fmz-example.properties](src/main/resources/fmz-example.properties) enables the worker and initializes both FMZ tables and the audit log. Use migrations in a deployed service. Acknowledge the delivery after the receiver commits. For Kafka replace the local transport with [KafkaOutboxSender and KafkaInbox](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence#kafka). Keep the contract, subscription and command.

- [OutboxDeliverySpec](src/test/groovy/com/filipmikolajzeglen/example/OutboxDeliverySpec.groovy) loses two acknowledgements and restarts the application. Three deliveries carry the same correlation ID and message ID. The database contains one entity, one Inbox row and one audit row.
- [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) checks invalid input, successful retry, rollback of the outer transaction, visibility from another connection and delivery failure.

## Transaction checks in this example

[fmz-example.properties](src/main/resources/fmz-example.properties) enables `fmz.cqrs.jpa.require-transactions=true`. On startup, FMZ checks that the JPA entity manager joins the command transaction. The check does not write an entity.

`ExampleEntitySpec` also tries to dispatch `ExampleEntityUpdateCommandDTO` while mapping an `ExampleEntityQueryDTO` result. The injected dispatcher raises `CommandInQueryException`. PostgreSQL receives just the select and the description stays unchanged. This synchronous rule also applies when a command called the query. Resume writes in the command after `perform` returns.

## Run locally

Prepare Java 21, Maven, Docker and `fmz-parent:2.0.4`. With the FMZ dependencies installed, run `mvn clean test`. Testcontainers starts PostgreSQL 16. To build the dependencies from sibling directories in PowerShell, run the following from this repository.

```powershell
foreach ($project in 'fmz-values','fmz-cqrs-core','fmz-cqrs-persistence','fmz-assemblers','fmz-security','fmz-security-vault','fmz-cqrs-spring') {
    mvn -f "../$project/pom.xml" clean install
    if ($LASTEXITCODE -ne 0) { throw "Could not build $project" }
}
mvn clean test
```

## Partner permissions over REST and gRPC

Download the [Polish HTML presentation](docs/fmz-cqrs.html) and open it locally. Spring profile `client-api` enables `ExampleClientConfiguration` and `ExampleEntityApi`. Spring MVC and gRPC Java serve the same three operations through the existing client policy.

```properties
spring.profiles.active=client-api
fmz.security.clients=clients.yml
fmz.security.vault-proxy=https://vault-proxy.internal:8100
```

Provision secrets using [FMZ Security Vault](https://github.com/filipmikolajzeglen/fmz-security-vault) and [clients.yml](clients.yml). The configuration accepts an absolute file path.

| Client | REST | gRPC | Rule |
|---|---|---|---|
| `partner-a` | `POST /entities` | — | `operations` + `rest` |
| `partner-b` | — | `Find`, `Update` | `groups` + `grpc` |
| `editor` | `GET /entities`, `PATCH /entities/{id}` | `Find`, `Update` | `commands`, `queries` |
| `reader` | `GET /entities` | — | `rest` |

```java
var dto = ExampleEntityQueryDTO.builder()
      .withColumns(Input.of(List.of(ExampleEntityColumn.LABEL, ExampleEntityColumn.MINUTES)))
      .build();
var result = api.findGrpc("partner-b", authorization, dto);
```

`authorization` contains the complete Bearer header. The adapter uses the fixed path `/example.v1.Entities/Find`. Switching to `findRest` with the same client is denied. A search grant does not establish record ownership. Apply the appropriate domain filters before pagination.

`ExampleClientSpec` starts PostgreSQL, reads this YAML with a test secret source and checks database and outbox effects. `PublicApiSpec` compiles the public DTOs without implementation classes. Running `mvn test` here does not require a live Vault.

### Run both servers

`ExampleApplication` enables the `client-api` profile. Spring MVC on `127.0.0.1:8080` and gRPC Java on `127.0.0.1:9090` share one dispatcher, database and policy. Run these PowerShell 7 commands in the repository root using Java 21, Maven, Docker, the local FMZ libraries and a dedicated terminal session. Maven generates the client and service base from [entities.proto](src/main/proto/entities.proto).

For a local trial only, add the `local-secrets` profile. The script generates separate in-memory tokens, starts a temporary database and keeps the terminal available for requests. Use disposable tokens only. Both listeners use plaintext on loopback. For external deployment, secure the transport with TLS, use Vault and configure database migrations.

```powershell
mvn clean verify
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }

function New-FmzDemoToken {
    $bytes = [System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32)
    [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
}
$env:FMZ_DEMO_PARTNER_A = New-FmzDemoToken
$env:FMZ_DEMO_PARTNER_B = New-FmzDemoToken
$env:FMZ_DEMO_EDITOR = New-FmzDemoToken
$env:FMZ_DEMO_READER = New-FmzDemoToken
$env:POSTGRES_PASSWORD = New-FmzDemoToken
$db = docker run --rm -d -e POSTGRES_PASSWORD -p 127.0.0.1::5432 postgres:16-alpine
if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL failed' }
$port = (docker port $db 5432/tcp).Split(':')[-1]
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://127.0.0.1:$port/postgres"
$env:SPRING_DATASOURCE_USERNAME = 'postgres'
$env:SPRING_DATASOURCE_PASSWORD = $env:POSTGRES_PASSWORD
$env:SPRING_JPA_HIBERNATE_DDL_AUTO = 'create'
$env:SPRING_PROFILES_ACTIVE = 'local-secrets'
$jar = (Get-ChildItem target/*-server.jar).FullName
$app = Start-Process java -ArgumentList ('-jar "' + $jar + '"') -PassThru -NoNewWindow
```

Wait for `Started ExampleApplication` and use the same terminal. Use `create` only on the disposable database above. To use Vault in a new session, omit `local-secrets`, set `FMZ_SECURITY_VAULT_PROXY`, `FMZ_SECURITY_CLIENTS` and database credentials. The service loads the file on startup and refreshes it 30 seconds after each load finishes. Changing a local environment variable requires restarting the process.

### HTTP and gRPC requests

```powershell
$base = 'http://127.0.0.1:8080/entities'
$writer = @{'X-Client-Id'='partner-a'; Authorization="Bearer $env:FMZ_DEMO_PARTNER_A"}
$reader = @{'X-Client-Id'='reader'; Authorization="Bearer $env:FMZ_DEMO_READER"}
$editor = @{'X-Client-Id'='editor'; Authorization="Bearer $env:FMZ_DEMO_EDITOR"}
$row = Invoke-RestMethod $base -Method Post -Headers $writer -ContentType 'application/json' -Body '{"label":"Demo","minutes":15}'
Invoke-RestMethod "${base}?active=true&columns=LABEL,MINUTES" -Headers $reader
Invoke-RestMethod "$base/$($row.id)" -Method Patch -Headers $editor -ContentType 'application/json' -Body '{"description":{"value":"Hello"}}'
(Invoke-WebRequest $base -Headers $writer -SkipHttpErrorCheck).StatusCode  # 403
```

On `PATCH /entities/{id}` the optional body ID must match the path. Clear the description with `{"description":{"value":null}}`. `GET /entities` also accepts `id` and `minutes`. In gRPC, `optional` fields distinguish omission from `false` and `clearDescription: {}` clears the description.

Use [grpcurl](https://github.com/fullstorydev/grpcurl) for command-line calls. The `-expand-headers` flag reads the token from the process environment. Both commands use the local Protobuf contract.

```powershell
$rpc = @('-plaintext','-import-path','src/main/proto','-proto','entities.proto','-expand-headers',
         '-H','x-client-id: partner-b','-H','authorization: Bearer ${FMZ_DEMO_PARTNER_B}')
grpcurl @rpc -d '{"active":true,"columns":["LABEL","MINUTES"]}' 127.0.0.1:9090 example.v1.Entities/Find
grpcurl @rpc -d '{"label":"Denied","minutes":15}' 127.0.0.1:9090 example.v1.Entities/Create
```

The first call returns a projection. The second returns `PERMISSION_DENIED`. No default client has gRPC `Create` access. The test changes a copy of the file, checks a successful write and revokes the old token.

| Condition | HTTP | gRPC |
|---|---|---|
| Missing, repeated or mismatched credentials | 401 | `UNAUTHENTICATED` |
| Insufficient permission | 403 | `PERMISSION_DENIED` |
| Secret unavailable | 503 | `UNAVAILABLE` |
| Invalid input | 400 | `INVALID_ARGUMENT` |
| Missing update target | 404 | `NOT_FOUND` |

Stop the demo and close the dedicated terminal to discard the temporary environment variables.

```powershell
Stop-Process -Id $app.Id
docker stop $db
```

Run `mvn test -Dtest=NetworkAuthorizationTest` for the network suite. It uses random ports, a Testcontainers PostgreSQL database and a local secret provider. It covers the 24 client, method and channel combinations as well as rotation, errors, projections, partial updates and absence of unauthorized outbox entries.
