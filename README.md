# Video catalog with FMZ CQRS

**English** · [Polski](README.pl.md)

An author adds a 12-minute video titled “Domowa pizza”. A viewer opens the list of active videos. The [Polish HTML slides](docs/fmz-cqrs.html) follow these operations and animate event delivery. Download the file and open it in a browser. Use the arrow keys to navigate and press `T` for the table of contents.

[Video](src/main/java/com/filipmikolajzeglen/example/Video.java) holds metadata. The video file lives outside the catalog. The `duration` field uses whole minutes. [VideoUsage](src/test/java/com/filipmikolajzeglen/example/VideoUsage.java) shows how to create, edit and read a video. [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) verifies these operations on PostgreSQL.

**Breaking change to the sample contract.** Use a fresh demo database. The new names are `/videos`, `video.v1.Videos`, `title`, `duration` and `video.created.v1`. Update clients, permissions and generated classes from [videos.proto](src/main/proto/videos.proto). The sample does not migrate previous records or pending events. The `active=true` filter selects a list view. A grant to call the search method by itself does not restrict the client to active videos.

## Where the operation runs

- Autonomous operations implement business logic through the FMZ context. [VideoUpdateCommand](src/main/java/com/filipmikolajzeglen/example/VideoUpdateCommand.java) can issue commands and queries. [VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) can issue only queries. By convention, both delegate resource access to other operations.
- For injected services or direct access to resources, put the data in a `Command` or `Query` and the logic in its executor or performer. The catalog nests an `Executor` with an `execute` method inside the command. A custom query can likewise contain a `Performer` with a `perform` method. The dispatcher identifies the operation type through the implemented interface.
- [VideoCreateCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) uses the context and Spring services. [VideoLogCreationCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoLogCreationCommand.java) uses `JdbcTemplate` in the receiver transaction. Spring registers both nested records through `@Component`.

Chapter 13 of the [Polish slide deck](docs/fmz-cqrs.html) shows complete class and record declarations with source line numbers. Press `End` for the animation from `POST /videos` to the history entry. The example uses Spring for local transport. Once the video and the Outbox entry commit, the API can return HTTP 201 independently of event delivery. The test `NetworkAuthorizationTest.authorizedCreateReachesTheHistorySubscriberAfterCommit` verifies this flow with a test secret source.

## Nine result strategies

Slide 31 shows all nine outcomes for a single query with two matches. Each row represents a separate call to the dispatcher. The animation highlights the rows in turn. Select a strategy to pause on its result.

| Call | Use |
| --- | --- |
| `single()` | Exactly one match. Zero or multiple matches cause an exception. |
| `optional()` | Zero or one match as an `Optional`. Multiple matches cause an exception. |
| `first()` | First match in the requested order or an empty `Optional`. |
| `all()` | A list of all matches. |
| `exist()` | Whether at least one match exists. |
| `count()` | The number of matches as a `long`. |
| `paged(page, size)` | A zero-based page with content, total results and page count. |
| `sliced(offset, limit)` | A window after skipping `offset` rows, with a flag for more rows. |
| `cursor(limit)` and `cursor(limit, token)` | A window with previous and next cursors. |

The overload `paged(page, size, totalCount)` uses the supplied total for an in-memory list. The JPA performer counts matching rows for `DatabaseQuery`. [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) covers both cases and all strategies. Range operators are `lessThan`, `lessThanOrEqualTo`, `greaterThan` and `greaterThanOrEqualTo`. With `optionally()`, `Input.omitted()` skips the bound and `Input.of(null)` is rejected.

## Spring Data JPA and FMZ on the same data

With JDK 21, Maven, the FMZ dependencies installed locally and Docker running, run `mvn test -Dtest=VideoCatalogComparisonTest`. The [comparison test](src/test/java/com/filipmikolajzeglen/springdata/VideoCatalogComparisonTest.java) runs both variants on the same PostgreSQL instance in separate tables. It creates “Domowa pizza”, “Apetyt” and “Próba”, then hides “Próba”.

| Operation | Spring Data JPA | FMZ |
| --- | --- | --- |
| Save the video and message | [VideoService](src/test/java/com/filipmikolajzeglen/springdata/VideoService.java) calls `save` twice in one transaction | [VideoCreateCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) saves the video and publishes a `VideoCreatedEvent` |
| List active videos | [VideoRepository](src/test/java/com/filipmikolajzeglen/springdata/VideoRepository.java) returns `VideoSummary` records | [VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) takes filters and columns, and `all()` returns the list |
| Count | `countByActiveTrue()` | The same query object with `count()` |

In both cases the test verifies that the list selects only `title` and `duration`, returns “Apetyt” (5 min) before “Domowa pizza” (12 min), counts two videos and rolls back a video if the message insert fails. It compares behavior without measuring performance.

The Spring Data JPA service and repositories use no FMZ imports. They live in test sources outside application scanning. The comparison covers writes through durable enqueue. [OutboxDeliverySpec](src/test/groovy/com/filipmikolajzeglen/example/OutboxDeliverySpec.groovy) separately exercises FMZ delivery retries and duplicate handling.

### Dynamic search in both implementations

Open **07 Specification i FMZ** in the Polish slide deck. The test adds “Chleb” (25 min) and “Lemoniada” (8 min) to the three videos. Filter for active videos up to and including 12 minutes, longest first. Page 0 contains “Domowa pizza” and “Lemoniada”. Page 1 contains “Apetyt”. There are 3 matches across 2 pages.

**Spring Data JPA**

```java
var page = service.search(true, 12, List.of(TITLE, DURATION),
      DURATION, Sort.Direction.DESC, 0, 2);
```

**FMZ**

```java
var query = VideoQueryDTO.builder()
      .withActive(Input.of(true))
      .withMaxDuration(Input.of(new VideoDuration(12)))
      .withColumns(Input.of(List.of(TITLE, DURATION)))
      .build();
var request = new VideoPageRequest(0, 2, DURATION, Order.Direction.DESC);
var page = dispatcher.perform(query, request.strategy());
```

Both snippets use `TITLE` and `DURATION` from [VideoColumn](src/main/java/com/filipmikolajzeglen/example/VideoColumn.java). Change the columns to `List.of(TITLE)` to select just the titles while sorting by duration. Title and video ID break ties. Tests cover generated SQL, ordering and totals, including empty results, omitted filters and out-of-range pages.

- **Spring Data JPA.** [VideoSpecifications](src/test/java/com/filipmikolajzeglen/springdata/VideoSpecifications.java) combines supplied conditions with `and`. For full entities, call `videos.findAll(spec, request)`. In this project with Spring Data JPA 3.4.3, the test using `findBy`, `as(TitleOnly.class)` and `project("title")` returns a title-only view while SQL selects six columns. [VideoSelectionImpl](src/test/java/com/filipmikolajzeglen/springdata/VideoSelectionImpl.java) uses the same specification with the Criteria API to limit the SQL selection at runtime. [VideoService](src/test/java/com/filipmikolajzeglen/springdata/VideoService.java) uses `PageableExecutionUtils` to build the page and run the count query when needed.
- **FMZ.** [VideoQueryAssembler](src/main/java/com/filipmikolajzeglen/example/VideoQueryAssembler.java) maps the field list to getters on `Video`. [VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) defines filters and columns. [VideoPageRequest](src/main/java/com/filipmikolajzeglen/example/VideoPageRequest.java) combines `paged` with `orderedBy`. Sort keys come from `sortableAs` in [VideoDTOAssembler](src/main/java/com/filipmikolajzeglen/example/VideoDTOAssembler.java). Other queries can reuse the projection and pagination support.

## Arguments

`Input` and `Choice` come from `com.filipmikolajzeglen.values`. The input assembler preserves the caller's intent.

| Field | Omitted | Supplied |
| --- | --- | --- |
| `Choice<Boolean> active` on creation | `Choice.useDefault()` lets the command apply true | `Choice.of(false)` creates an inactive entity |
| `Input<String> description` on update | `Input.omitted()` keeps the description | `Input.of("Text")` changes it and `Input.of(null)` clears it |
| `Input<Boolean> active` in a query | No filter | `Input.of(false)` selects inactive records |

Updates require an ID. An explicit null cannot replace `title`, `duration` or `active` on writes. Use `ResultStrategy.optional()` for a result with zero or one element. It returns `Optional`.

## Domain values and validation

| Field | Java DTO | Model and storage |
| --- | --- | --- |
| `id` | `VideoId` | JPA generates a `Long`. The `VideoId` constructor requires a positive value. The query unwraps the ID for filtering. The result assembler wraps the retrieved value. |
| `title` | `String` | [VideoTitle](src/main/java/com/filipmikolajzeglen/example/VideoTitle.java) rejects blank input and strips surrounding whitespace. Its converter stores text. |
| `duration` | `VideoDuration` | [VideoDuration](src/main/java/com/filipmikolajzeglen/example/VideoDuration.java) requires a positive `int`. [VideoDurationConverter](src/main/java/com/filipmikolajzeglen/example/VideoDurationConverter.java) stores an integer and uses the same constructor on read. |

In Java use `new VideoDuration(15)` and `new VideoId(1L)`. Both remain numbers in JSON. The update assembler uses `Assembler.input` to convert `Input<String>` into `Input<VideoTitle>` and passes `Input<VideoDuration>` through.

With a `jakarta.validation.Validator` bean, `@EnableCqrs` validates each dispatched operation, including the DTO before assembly and the internal operation before execution. `Input<@NotNull VideoDuration>` accepts omission. Explicit null raises `ConstraintViolationException`. `ValidationErrors.from(exception)` returns errors with `path`, `code` and `message`. For a VO constructor, `InvalidValueException.at("duration")` returns the same structure with a code such as `duration.positive`.

Tests let Hibernate create the schema. For an existing database validate stored data and migrate `NOT NULL` and `CHECK` constraints. SQL `trim` covers ordinary spaces, whereas Java `isBlank` recognizes additional whitespace.

## Full entity or selected columns

```java
var full = VideoQuery.builder()
      .withActive(Input.of(true))
      .build();

var partial = VideoQuery.builder()
      .withActive(Input.of(true))
      .withColumns(Input.of(List.of(Video::getTitle, Video::getDuration)))
      .build();

var videos = dispatcher.perform(full, ResultStrategy.all());
var rows = dispatcher.perform(partial, ResultStrategy.all());
```

[VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) holds `id`, `active`, `duration`, `maxDuration` and `columns`. It copies the selected columns in the constructor. `Input<Collection<Getter<Video, ?>>>` allows references to attributes of different types.

```java
var query = DatabaseQuery.builder(Video.class)
      .optionally().columns(columns)
      .property(Video::getId).optionally().equalTo(id.map(VideoId::value))
      .property(Video::getDuration).optionally().equalTo(duration)
      .property(Video::getActive).optionally().equalTo(active)
      .property(Video::getDuration).optionally().lessThanOrEqualTo(maxDuration)
      .orderBy(Video::getTitle, Order.Direction.ASC)
      .build();

return context.perform(query, resultStrategy);
```

Omitting `withColumns` or passing `Input.of(List.of())` loads the full entity. Selecting title and duration with `all()` fetches just these columns. Other fields remain null. Duplicate properties fail before SQL. Use `select` for a fixed, nonempty selection. `optionally().columns(columns)` preserves an existing selection on omission or an empty list. Clear it with `selectAll()`. `Input.of(null)` is invalid for columns. For `equalTo` it means SQL `IS NULL`. Partial videos are read-only. Filters and sorting may reference unselected properties.

## Bidirectional cursor pagination

```java
var query = VideoQueryDTO.builder()
      .withActive(Input.of(true))
      .withColumns(Input.of(List.of(VideoColumn.TITLE)))
      .build();

var first = dispatcher.perform(query,
      ResultStrategy.<VideoDTO>cursor(20).orderedByDesc("duration"));

if (first.hasNext()) {
    var next = dispatcher.perform(query,
          ResultStrategy.<VideoDTO>cursor(20, first.getNextCursor())
                .orderedByDesc("duration"));
    if (next.hasPrevious()) {
        var back = dispatcher.perform(query,
              ResultStrategy.<VideoDTO>cursor(20, next.getPreviousCursor())
                    .orderedByDesc("duration"));
    }
}
```

Each call runs one SQL statement. The database orders by duration descending, then title and ID ascending. SQL reads `title`, `duration` and `id`, while the public DTO exposes only the requested title. The assembler sees at most 20 visible rows. An extra row detects further results. The next token comes from the last visible row and the previous token from the first. Call `cursor(limit, token)` in either direction. A backward read reverses comparisons and database order, then restores display order before assembly.

Check `hasPrevious()` and `hasNext()`. The first page has no previous cursor, the last has no next cursor, and an empty result has neither. A continuation uses `EXISTS` in the same statement to check the opposite side under the current filters. The `activeTitles` example traverses three pages and returns to the first.

Use `cursor` for sequential access, `paged` for page numbers and totals, and `sliced` for offsets without a total count. Keep the same filters and order across requests. Changes to ordering values can move records between pages. The unsigned Base64 token contains readable sort keys, including unselected fields. Reapply access restrictions on each call and protect sensitive keys at the API boundary.

## DTOs and assemblers

```java
var created = dispatcher.execute(VideoCreateCommandDTO.builder()
      .withTitle("Domowa pizza").withDuration(new VideoDuration(12)).build());

var updated = dispatcher.execute(VideoUpdateCommandDTO.builder()
      .withId(created.getId())
      .withDuration(Input.of(new VideoDuration(30)))
      .withActive(Input.of(false))
      .withDescription(Input.of("Opis"))
      .build());

var query = VideoQueryDTO.builder()
      .withActive(Input.of(false))
      .withDuration(Input.of(new VideoDuration(30)))
      .withColumns(Input.of(List.of(VideoColumn.TITLE, VideoColumn.DURATION)))
      .build();

var rows = dispatcher.perform(query, ResultStrategy.all());
```

[VideoQueryAssembler](src/main/java/com/filipmikolajzeglen/example/VideoQueryAssembler.java) translates public column names to entity getters. [VideoDTOAssembler](src/main/java/com/filipmikolajzeglen/example/VideoDTOAssembler.java) uses `StandardMapper` for the query and both commands. The DTO uses nullable `Boolean` and `VideoDuration`. Omitted fields and SQL NULL both appear as null.

| Internal operation | Input assembler | Behaviour |
| --- | --- | --- |
| [VideoCreateCommand](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) | [VideoCreateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommandAssembler.java) | Persists the new entity with `DatabaseCommand.create`. |
| [VideoUpdateCommand](src/main/java/com/filipmikolajzeglen/example/VideoUpdateCommand.java) | [VideoUpdateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/VideoUpdateCommandAssembler.java) | Loads the full entity by ID and calls `update`. JPA writes changes at transaction commit. |
| [VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) | [VideoQueryAssembler](src/main/java/com/filipmikolajzeglen/example/VideoQueryAssembler.java) | Passes selected columns and optional filters to `DatabaseQuery`. |

[Video](src/main/java/com/filipmikolajzeglen/example/Video.java) requires domain values on creation and preserves omitted fields on update. `@Version` protects concurrent writes. Spring registers assemblers using `@Component` and `@EnableCqrs`. The create executor and autonomous update command implement `execute`. The query implements `perform`.

## Partial update JSON

`@EnableCqrs` supplies the Jackson module. [VideoConfiguration](src/main/java/com/filipmikolajzeglen/example/VideoConfiguration.java) registers two `ScalarCodec` beans for IDs and duration. `30` is valid. `30.0`, `30.5`, `"30"` and overflow fail before SQL. The first command preserves the description.

```json
{"id":1,"duration":{"value":30}}
```

The second command clears just the description.

```json
{"id":1,"description":{"value":null}}
```

`"description":{}` omits the field. A bare `"description":null` is invalid because the wrapper is required.

## Where does the transaction end?

Two tests in [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) use the same [failing assembler](src/test/java/com/filipmikolajzeglen/example/MappingFailureCommandAssembler.java) after PostgreSQL generates an ID. A public command dispatched through `CommandAssembler` still has an active transaction. The exception rolls the insert back. For a standalone `CommandAdapter` without an outer transaction the insert has already committed. Retrying the whole command could duplicate it.

Each call for a cursor page is a separate read unless the caller supplies a wider transaction. The cursor carries a position across calls. It does not preserve a database snapshot.

### Can the outer command save a fallback?

[VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) exercises three cases on PostgreSQL.

1. `RecoverCommand` catches an exception thrown by the inner command’s result assembler after an insert. Its fallback insert also reaches PostgreSQL. The shared transaction is `rollback-only`, so both inserts roll back. The caller receives `CommandRollbackException` with the assembler failure as its cause.
2. A blank title fails validation before the inner command enters its transaction interceptor. `RecoverCommand` can catch the validation error and commit the fallback.
3. `StaleUpdateCommand` loads a row and a second connection commits a competing change. Hibernate detects the stale `@Version` during commit. The caller receives Spring’s `OptimisticLockingFailureException` and the competing change stays in the database.

## Local execution context

[VideoUsage.createWithCorrelation](src/test/java/com/filipmikolajzeglen/example/VideoUsage.java) attaches the caller's `UUID requestId` to one dispatch. Both DTO assemblers and nested operations can read it without adding it to the command or the entity.

```java
var execution = ExecutionContext.empty().with(VideoContext.CORRELATION_ID, requestId);
var command = VideoCreateCommandDTO.builder()
      .withTitle("Domowa pizza").withDuration(new VideoDuration(12)).build();
return dispatcher.withContext(execution).execute(command);
```

[VideoContext](src/main/java/com/filipmikolajzeglen/example/VideoContext.java) declares `CORRELATION_ID` with `ContextKey.forAfterCommit`. When the key is present, [VideoCreateCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) reads it from `ExecutionContextProvider.current()` in the callback and publishes a local Spring [VideoCreationReceipt](src/main/java/com/filipmikolajzeglen/example/VideoCreationReceipt.java). Rollback, including a failure in the result assembler, discards the callback and the Outbox write.

The local receipt has no delivery retries. The durable `VideoCreatedEvent` keeps its v1 payload and independent message ID. The Outbox has a separate export policy.

## MDC and application policies

[VideoConfiguration](src/main/java/com/filipmikolajzeglen/example/VideoConfiguration.java) selects four log fields and defines a rule for the audit command. The rest of the dispatch API stays the same.

```java
@Bean
MdcContext mdcContext()
{
   return MdcContext.of(VideoContext.CORRELATION_ID, InboxContext.CAUSATION_ID)
         .with(InboxContext.MESSAGE_ID, "messageId")
         .with(InboxContext.SUBSCRIBER_ID, "subscriberId");
}

@Bean
ExecutionPolicy creationLogPolicy()
{
   return ExecutionPolicy.forOperation(VideoLogCreationCommand.class, (context, command) -> {
      if (context.find(InboxContext.MESSAGE_ID).isEmpty()
            || !VideoEventSubscriber.SUBSCRIBER.equals(context.find(InboxContext.SUBSCRIBER_ID).orElse(null)))
      {
         throw new IllegalStateException("The creation log requires Inbox subscriber "
               + VideoEventSubscriber.SUBSCRIBER);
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

`creationLogPolicy` checks for a message ID and the configured subscriber before the executor can write. A rejection propagated out of Inbox rolls back the receipt and audit transaction. [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) checks the actual log events, a direct call with forged MDC fields, a wrong subscriber and successful redelivery.

This rule checks the delivery context. A local caller can construct a snapshot. Authenticate users and authorize access in the application using a trusted service. Keep credentials and personal data out of MDC and message headers.

## Transactional outbox

[VideoCreateCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) saves the row and enqueues a typed event in one transaction. The caller still uses `dispatcher.execute(createDTO)`. An assembler failure rolls back both writes.

```java
var video = context.execute(DatabaseCommand.create(command.newVideo()));
context.execute(EventPublishCommand.of(new VideoCreatedEvent(new VideoId(video.getId()))));
return video;
```

[VideoCreatedEvent](src/main/java/com/filipmikolajzeglen/example/VideoCreatedEvent.java) defines the `video.created.v1` topic and numeric JSON payload. The stable UUID travels in the envelope. The [sender](src/main/java/com/filipmikolajzeglen/example/VideoOutboxSender.java) uses synchronous Spring events as a local transport.

### Correlation after restart

[VideoConfiguration](src/main/java/com/filipmikolajzeglen/example/VideoConfiguration.java) selects the same key used by `createWithCorrelation` for durable delivery.

```java
@Bean
OutboxContext outboxContext()
{
   return OutboxContext.of(VideoContext.CORRELATION_ID).withCausationId();
}
```

The example writes `correlationId` to `fmz_outbox.metadata_json` in the same transaction as the entity. [VideoOutboxSender](src/main/java/com/filipmikolajzeglen/example/VideoOutboxSender.java) forwards the entire envelope to local Spring listeners. `message.metadata().get("correlationId")` contains the original UUID as text on every retry. A call without that key writes SQL `NULL` and delivers an empty map. Two messages with the same correlation ID still produce two audit entries because Inbox deduplicates by subscriber and message ID.

For an FMZ Outbox table that predates metadata support, apply [outbox-add-metadata.sql](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/src/main/resources/fmz/outbox-add-metadata.sql) first.

## Transactional Inbox

The receiver explicitly imports correlation and causation for local and Kafka deliveries.

```java
@Bean
InboxContext inboxContext()
{
   return InboxContext.of(VideoContext.CORRELATION_ID, InboxContext.CAUSATION_ID);
}
```

[VideoLogCreationCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoLogCreationCommand.java) reads `ExecutionContextProvider.current()` in the receiving transaction. [video-creation-log.sql](src/main/resources/video-creation-log.sql) creates the audit table with one required message UUID and two optional UUIDs. `message_id` comes from the envelope. `correlation_id` and `causation_id` stay null when absent. Redelivery writes no second audit row. The original `video.created.v1` payload stays numeric.

[VideoUsage](src/test/java/com/filipmikolajzeglen/example/VideoUsage.java) also demonstrates a Kafka consumer. The application uses local Spring delivery by default. Kafka clients are test-scoped, so the example does not require a broker.

```java
InboxResult receiveFromKafka(ConsumerRecord<String, String> record)
{
   return dispatcher.execute(KafkaInbox.receive(VideoEventSubscriber.SUBSCRIBER, record));
}
```

The same subscriber ID makes a local replay of a Kafka message a duplicate. Commit offsets only after the receiving transaction commits. For messages published from this delivery, `withCausationId()` sets the current envelope UUID as the immediate cause. See [the Kafka integration test](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/src/test/groovy/com/filipmikolajzeglen/cqrs/persistence/kafka/KafkaDeliverySpec.groovy) for a real broker and three linked messages.

[VideoConfiguration](src/main/java/com/filipmikolajzeglen/example/VideoConfiguration.java) registers a subscription. [VideoEventSubscriber](src/main/java/com/filipmikolajzeglen/example/VideoEventSubscriber.java) delegates every delivery to the dispatcher.

```java
@Bean
EventSubscription<VideoCreatedEvent> videoCreatedSubscription() {
   return EventSubscription.of(VideoEventSubscriber.SUBSCRIBER, VideoCreatedEvent.class,
         event -> new VideoLogCreationCommand(event.id()));
}
```

```java
dispatcher.execute(EventReceiveCommand.of(SUBSCRIBER, message));
```

`video-creation-log` identifies the logical subscriber. Inside a new receiver transaction the Inbox inserts `(subscriber_id, message_id)` and the [command executor](src/main/java/com/filipmikolajzeglen/example/VideoLogCreationCommand.java) inserts an audit row in [video_creation_log](src/main/resources/video-creation-log.sql). There is deliberately no unique constraint on the audit table. The Inbox prevents the repeated insert. A rollback removes both writes.

[fmz-example.properties](src/main/resources/fmz-example.properties) enables the worker and initializes both FMZ tables and the audit log. Use migrations in a deployed service. Acknowledge the delivery after the receiver commits. For Kafka replace the local transport with [KafkaOutboxSender and KafkaInbox](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence#kafka). Keep the contract, subscription and command.

- [OutboxDeliverySpec](src/test/groovy/com/filipmikolajzeglen/example/OutboxDeliverySpec.groovy) loses two acknowledgements and restarts the application. Three deliveries carry the same correlation ID and message ID. The database contains one entity, one Inbox row and one audit row.
- [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) checks invalid input, successful retry, rollback of the outer transaction, visibility from another connection and delivery failure.

## Transaction checks in this example

[fmz-example.properties](src/main/resources/fmz-example.properties) enables `fmz.cqrs.jpa.require-transactions=true`. On startup, FMZ checks that the JPA entity manager joins the command transaction. The check does not write an entity.

`VideoSpec` also tries to dispatch `VideoUpdateCommandDTO` while mapping an `VideoQueryDTO` result. The injected dispatcher raises `CommandInQueryException`. PostgreSQL receives just the select and the description stays unchanged. This synchronous rule also applies when a command called the query. Resume writes in the command after `perform` returns.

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

Download the [Polish HTML presentation](docs/fmz-cqrs.html) and open it locally. Spring profile `client-api` enables `VideoClientConfiguration` and `VideoApi`. Spring MVC and gRPC Java serve the same three operations through the existing client policy.

```properties
spring.profiles.active=client-api
fmz.security.clients=clients.yml
fmz.security.vault-proxy=https://vault-proxy.internal:8100
```

Provision secrets using [FMZ Security Vault](https://github.com/filipmikolajzeglen/fmz-security-vault) and [clients.yml](clients.yml). The configuration accepts an absolute file path.

| Client | REST | gRPC | Rule |
|---|---|---|---|
| `partner-a` | `POST /videos` | — | `operations` + `rest` |
| `partner-b` | — | `Find`, `Update` | `groups` + `grpc` |
| `editor` | `GET /videos`, `PATCH /videos/{id}` | `Find`, `Update` | `commands`, `queries` |
| `reader` | `GET /videos` | — | `rest` |

```java
var dto = VideoQueryDTO.builder()
      .withColumns(Input.of(List.of(VideoColumn.TITLE, VideoColumn.DURATION)))
      .build();
var result = api.findGrpc("partner-b", authorization, dto);
```

`authorization` contains the complete Bearer header. The adapter uses the fixed path `/video.v1.Videos/Find`. Switching to `findRest` with the same client is denied. A search grant does not establish record ownership. Apply the appropriate domain filters before pagination.

`VideoClientSpec` starts PostgreSQL, reads this YAML with a test secret source and checks database and outbox effects. `PublicApiSpec` compiles the public DTOs without implementation classes. Running `mvn test` here does not require a live Vault.

### Run both servers

`VideoApplication` enables the `client-api` profile. Spring MVC on `127.0.0.1:8080` and gRPC Java on `127.0.0.1:9090` share one dispatcher, database and policy. Run these PowerShell 7 commands in the repository root using Java 21, Maven, Docker, the local FMZ libraries and a dedicated terminal session. Maven generates the client and service base from [videos.proto](src/main/proto/videos.proto).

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

Wait for `Started VideoApplication` and use the same terminal. Use `create` only on the disposable database above. To use Vault in a new session, omit `local-secrets`, set `FMZ_SECURITY_VAULT_PROXY`, `FMZ_SECURITY_CLIENTS` and database credentials. The service loads the file on startup and refreshes it 30 seconds after each load finishes. Changing a local environment variable requires restarting the process.

### HTTP and gRPC requests

```powershell
$base = 'http://127.0.0.1:8080/videos'
$writer = @{'X-Client-Id'='partner-a'; Authorization="Bearer $env:FMZ_DEMO_PARTNER_A"}
$reader = @{'X-Client-Id'='reader'; Authorization="Bearer $env:FMZ_DEMO_READER"}
$editor = @{'X-Client-Id'='editor'; Authorization="Bearer $env:FMZ_DEMO_EDITOR"}
$row = Invoke-RestMethod $base -Method Post -Headers $writer -ContentType 'application/json' -Body '{"title":"Domowa pizza","duration":12}'
Invoke-RestMethod "${base}?active=true&columns=TITLE,DURATION" -Headers $reader
Invoke-RestMethod "$base/$($row.id)" -Method Patch -Headers $editor -ContentType 'application/json' -Body '{"description":{"value":"Hello"}}'
(Invoke-WebRequest $base -Headers $writer -SkipHttpErrorCheck).StatusCode  # 403
```

On `PATCH /videos/{id}` the optional body ID must match the path. Clear the description with `{"description":{"value":null}}`. `GET /videos` also accepts `id` and `duration`. In gRPC, `optional` fields distinguish omission from `false` and `clearDescription: {}` clears the description.

Use [grpcurl](https://github.com/fullstorydev/grpcurl) for command-line calls. The `-expand-headers` flag reads the token from the process environment. Both commands use the local Protobuf contract.

```powershell
$rpc = @('-plaintext','-import-path','src/main/proto','-proto','videos.proto','-expand-headers',
         '-H','x-client-id: partner-b','-H','authorization: Bearer ${FMZ_DEMO_PARTNER_B}')
grpcurl @rpc -d '{"active":true,"columns":["TITLE","DURATION"]}' 127.0.0.1:9090 video.v1.Videos/Find
grpcurl @rpc -d '{"title":"Denied","duration":15}' 127.0.0.1:9090 video.v1.Videos/Create
```

The first call returns a projection. The second returns `PERMISSION_DENIED`. No default client has gRPC `Create` access. The test changes a copy of the file, checks a successful write and revokes the old token.

| Condition | HTTP | gRPC |
|---|---|---|
| Missing, repeated or mismatched credentials | 401 | `UNAUTHENTICATED` |
| Insufficient permission | 403 | `PERMISSION_DENIED` |
| Secret unavailable | 503 | `UNAVAILABLE` |
| Invalid input | 400 | `INVALID_ARGUMENT` |
| Missing update target | 404 | `NOT_FOUND` |

### The same page over REST and gRPC

Start with a fresh database and run the previous examples to create “Domowa pizza” and define the PowerShell variables. Add the other four videos once. [NetworkAuthorizationTest](src/test/java/com/filipmikolajzeglen/example/NetworkAuthorizationTest.java) also runs this scenario with its own servers.

```powershell
@(
   '{"title":"Apetyt","duration":5}'
   '{"title":"Próba","duration":3,"active":{"value":false}}'
   '{"title":"Chleb","duration":25}'
   '{"title":"Lemoniada","duration":8}'
) | ForEach-Object {
   Invoke-RestMethod $base -Method Post -Headers $writer -ContentType 'application/json; charset=utf-8' -Body $_
}

$view = "${base}?active=true&maxDuration=12&columns=TITLE&sort=DURATION&direction=DESC&size=2"
$response = Invoke-WebRequest "$view&page=0" -Headers $reader
$response.Content
$response.Headers['X-Total-Elements']
$response.Headers['X-Total-Pages']
Invoke-RestMethod "$view&page=1" -Headers $reader

grpcurl @rpc -d '{"active":true,"maxDuration":12,"columns":["TITLE"],"paging":{"sort":"DURATION","direction":"DESC","page":0,"size":2}}' 127.0.0.1:9090 video.v1.Videos/Find
```

- `maxDuration` is an inclusive upper bound in positive whole minutes. `duration` requires an exact match. All supplied filters apply together. `active=false` selects hidden videos. Omitting that filter includes both states.
- Any of `page`, `size`, `sort` or `direction` in REST, or a `paging` object in gRPC, enables paging. Defaults are `0`, `20`, `TITLE` and `ASC`. Page size must be 1–100. The zero-based page number must be nonnegative and its offset must fit in `Integer.MAX_VALUE`. Choose one `VideoColumn` sort field and either `ASC` or `DESC`.
- REST returns a video array and the headers `X-Total-Elements` and `X-Total-Pages`. gRPC returns `total_elements` and `total_pages`. Without paging, both APIs still return all matching videos without totals. Regenerate the gRPC client from [videos.proto](src/main/proto/videos.proto) to use the new fields.

Stop the demo and close the dedicated terminal to discard the temporary environment variables.

```powershell
Stop-Process -Id $app.Id
docker stop $db
```

Run `mvn test -Dtest=NetworkAuthorizationTest` for the network suite. It uses random ports, a Testcontainers PostgreSQL database and a local secret provider. It covers the 24 client, method and channel combinations as well as rotation, errors, projections, partial updates and absence of unauthorized outbox entries.
