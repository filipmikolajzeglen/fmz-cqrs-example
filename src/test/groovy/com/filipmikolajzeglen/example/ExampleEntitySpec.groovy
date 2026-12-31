package com.filipmikolajzeglen.example

import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import com.fasterxml.jackson.databind.JsonMappingException
import com.fasterxml.jackson.databind.ObjectMapper
import com.filipmikolajzeglen.assemblers.cqrs.CommandAdapter
import com.filipmikolajzeglen.cqrs.core.AfterCommitException
import com.filipmikolajzeglen.cqrs.core.AutonomousCommand
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext
import com.filipmikolajzeglen.cqrs.core.Command
import com.filipmikolajzeglen.cqrs.core.CommandInQueryException
import com.filipmikolajzeglen.cqrs.core.CommandRollbackException
import com.filipmikolajzeglen.cqrs.core.ContextKey
import com.filipmikolajzeglen.cqrs.core.Dispatcher
import com.filipmikolajzeglen.cqrs.core.ExecutionContext
import com.filipmikolajzeglen.cqrs.core.ExecutionContextProvider
import com.filipmikolajzeglen.cqrs.core.LoggingCommandInterceptor
import com.filipmikolajzeglen.cqrs.core.LoggingQueryInterceptor
import com.filipmikolajzeglen.cqrs.core.Order
import com.filipmikolajzeglen.cqrs.core.ResultStrategy
import com.filipmikolajzeglen.cqrs.persistence.event.EventReceiveCommand
import com.filipmikolajzeglen.cqrs.persistence.inbox.InboxContext
import com.filipmikolajzeglen.cqrs.persistence.inbox.InboxResult
import com.filipmikolajzeglen.cqrs.persistence.inbox.ProcessInboxMessageCommand
import com.filipmikolajzeglen.cqrs.persistence.kafka.KafkaInbox
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxMessage
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxSender
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxSettings
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxWorker
import com.filipmikolajzeglen.values.Choice
import com.filipmikolajzeglen.values.Input
import com.filipmikolajzeglen.values.InvalidValueException
import com.filipmikolajzeglen.values.validation.ValidationErrors
import jakarta.persistence.EntityManagerFactory
import jakarta.persistence.PersistenceException
import jakarta.validation.ConstraintViolationException
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.hibernate.resource.jdbc.spi.StatementInspector
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.context.event.EventListener
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.OptimisticLockingFailureException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.containers.PostgreSQLContainer
import spock.lang.Shared
import spock.lang.Specification

import static com.filipmikolajzeglen.example.ExampleEntityColumn.*

class ExampleEntitySpec extends Specification {
   @Shared PostgreSQLContainer postgres = new PostgreSQLContainer('postgres:16-alpine')
   @Shared AnnotationConfigApplicationContext spring = new AnnotationConfigApplicationContext()
   @Shared ObjectMapper mapper
   @Shared Dispatcher dispatcher
   @Shared ExampleEntityUsage client
   @Shared Notifications notifications
   @Shared OutboxWorker worker

   static class Notifications {
      List<OutboxMessage> delivered = []
      List<ExampleEntityCreationReceipt> receipts = []
      Closure onReceipt

      @EventListener
      void confirmed(ExampleEntityCreationReceipt receipt) {
         receipts << receipt
         onReceipt?.call()
      }

      Closure onDelivery

      @EventListener
      void created(OutboxMessage event) {
         delivered << event
         onDelivery?.call(event)
      }
   }

   static class Statements implements StatementInspector {
      static final List<String> sql = []

      @Override
      String inspect(String query) {
         sql.add(query)
         query
      }

      static List<String> columns() {
         def query = sql.find { it.startsWith('select ') }
         query.split(' from ')[0].substring(7).split(',').collect { it.split(/\./).last().trim() }
      }
   }

   def setupSpec() {
      postgres.start()
      TestPropertyValues.of(
            'spring.datasource.url=' + postgres.jdbcUrl,
            'spring.datasource.username=' + postgres.username,
            'spring.datasource.password=' + postgres.password,
            'spring.jpa.hibernate.ddl-auto=create-drop',
            'fmz.cqrs.outbox.enabled=false',
            'spring.jpa.properties.hibernate.session_factory.statement_inspector=' + Statements.name
      ).applyTo(spring)
      spring.register(ExampleConfiguration, MappingFailureCommandAssembler, Notifications)
      spring.refresh()
      notifications = spring.getBean(Notifications)
      worker = new OutboxWorker(spring.getBean(EntityManagerFactory), spring.getBean(OutboxSender), OutboxSettings.DEFAULT)
      mapper = spring.getBean(ObjectMapper)
      dispatcher = spring.getBean(Dispatcher)
      client = new ExampleEntityUsage(dispatcher)
   }

   def setup() {
      notifications.receipts.clear()
      notifications.onReceipt = null
      notifications.delivered.clear()
      notifications.onDelivery = null
      spring.getBean(JdbcTemplate).execute('truncate example_entity, fmz_outbox, fmz_inbox, example_creation_log')
      Statements.sql.clear()
   }

   private long messageCount() {
      spring.getBean(JdbcTemplate).queryForObject('select count(*) from fmz_outbox', Long)
   }

   def cleanupSpec() {
      worker?.close()
      spring.close()
      postgres.stop()
   }

   private ExampleEntityDTO create(String label = 'A', int minutes = 15, boolean active = true) {
      dispatcher.execute(ExampleEntityCreateCommandDTO.builder()
            .withLabel(label).withMinutes(new ExampleMinutes(minutes)).withActive(Choice.of(active)).build())
   }

   def "Java client creates, updates and reads the full DTO by ID"() {
      when:
      def result = client.createAndUpdate()

      then:
      result.id.value() > 0
      result.label == 'B'
      result.minutes == new ExampleMinutes(30)
      result.active == false
   }

   def "the same two columns are selected via getters and public DTO, active remains a filter"() {
      given:
      create('B', 15)
      create('Hidden', 10, false)
      create('A', 30)
      Statements.sql.clear()

      when:
      def rows = client.activeEntities()

      then:
      rows*.label == [new ExampleLabel('A'), new ExampleLabel('B')]
      rows*.minutes == [new ExampleMinutes(30), new ExampleMinutes(15)]
      rows.every { it.id == null && it.active == null && it.version == null }
      Statements.sql.size() == 1
      Statements.columns() == ['label', 'minutes']

      when:
      Statements.sql.clear()
      def views = client.activeDTOs()

      then:
      views*.label == rows.collect { it.label.value() }
      views*.minutes == rows*.minutes
      views.every { it.id == null && it.active == null }
      Statements.sql.size() == 1
      Statements.columns() == ['label', 'minutes']
   }

   def "both missing and empty columns select every field for #kind"() {
      given:
      def saved = create('Full', 45, false)
      Statements.sql.clear()

      when:
      def row = dispatcher.perform(query, ResultStrategy.single())

      then:
      row.id == (row instanceof ExampleEntity ? saved.id.value() : saved.id)
      row.label == (row instanceof ExampleEntity ? new ExampleLabel('Full') : 'Full')
      row.minutes == new ExampleMinutes(45)
      row.active == false
      Statements.columns().toSet() == ['id', 'label', 'minutes', 'active', 'description', 'version'] as Set

      where:
      kind             | query
      'entity default' | ExampleEntityQuery.builder().build()
      'entity empty'   | ExampleEntityQuery.builder().withColumns(Input.of([])).build()
      'DTO default'    | ExampleEntityQueryDTO.builder().build()
      'DTO empty'      | ExampleEntityQueryDTO.builder().withColumns(Input.of([])).build()
   }

   def "a false filter and sorting on a column outside the selection work before paging"() {
      given:
      create('First', 5, false)
      create('Excluded', 60, true)
      create('Last', 30, false)
      def query = ExampleEntityQueryDTO.builder().withActive(Input.of(false)).withColumns(Input.of([LABEL])).build()
      Statements.sql.clear()

      when:
      def page = dispatcher.perform(query, ResultStrategy.paged(0, 1).orderedBy('minutes', Order.Direction.DESC))

      then:
      page.content*.label == ['Last']
      page.content.first().minutes == null
      page.totalElements == 2
      Statements.sql.size() == 2
      Statements.columns() == ['label']
      dispatcher.perform(query, ResultStrategy.count()) == 2L
      dispatcher.perform(query, ResultStrategy.exist())
   }

   def "update always loads a complete managed entity even after a partial read"() {
      given:
      def id = create().id
      def partial = ExampleEntityQueryDTO.builder().withId(Input.of(id)).withColumns(Input.of([ID, LABEL])).build()
      def before = dispatcher.perform(partial, ResultStrategy.single())
      Statements.sql.clear()

      when:
      def updated = dispatcher.execute(ExampleEntityUpdateCommandDTO.builder().withId(id)
            .withLabel(Input.of(' New ')).withMinutes(Input.of(new ExampleMinutes(25))).withActive(Input.of(false)).build())

      then:
      before.id == id && before.minutes == null
      updated.id == id && updated.label == 'New' && updated.minutes == new ExampleMinutes(25) && updated.active == false
      Statements.columns().containsAll(['id', 'label', 'minutes', 'active', 'description', 'version'])
      def persisted = dispatcher.perform(ExampleEntityQuery.builder().withId(Input.of(id)).build(), ResultStrategy.single())
      persisted.label == new ExampleLabel('New') && persisted.minutes == new ExampleMinutes(25) && persisted.active == false
   }

   def "invalid changes are rejected without overwriting the previous state"() {
      given:
      def id = create().id

      when:
      dispatcher.execute(ExampleEntityUpdateCommandDTO.builder().withId(id)
            .withLabel(Input.of(' ')).withMinutes(Input.of(new ExampleMinutes(20))).withActive(Input.of(false)).build())

      then:
      def badLabel = thrown(ConstraintViolationException)
      ValidationErrors.from(badLabel)*.path == ['label']
      dispatcher.perform(ExampleEntityQueryDTO.builder().withId(Input.of(id)).build(), ResultStrategy.single()).label == 'A'

      when:
      create('Invalid', 0)

      then:
      def badDuration = thrown(InvalidValueException)
      badDuration.code == 'minutes.positive'
      dispatcher.perform(ExampleEntityQueryDTO.builder().build(), ResultStrategy.count()) == 1L
   }

   def "duplicate public columns are rejected before reaching SQL"() {
      when:
      def query = ExampleEntityQueryDTO.builder().withColumns(Input.of([LABEL, LABEL])).build()
      dispatcher.perform(query, ResultStrategy.all())

      then:
      thrown(IllegalArgumentException)
      Statements.sql.empty
   }

   def "Spring JSON, assemblers and SQL preserve default and explicit false"() {
      given:
      def first = mapper.readValue('{"label":"A","minutes":10}', ExampleEntityCreateCommandDTO)
      def second = mapper.readValue('{"label":"B","minutes":15,"active":{"value":false}}', ExampleEntityCreateCommandDTO)
      def filter = mapper.readValue('{"active":{"value":false},"columns":{"value":["LABEL"]}}', ExampleEntityQueryDTO)

      expect:
      first.active == Choice.useDefault()
      dispatcher.execute(first).active
      !dispatcher.execute(second).active

      when:
      Statements.sql.clear()
      def result = dispatcher.perform(filter, ResultStrategy.optional())

      then:
      result.get().label == 'B'
      result.get().minutes == null
      Statements.columns() == ['label']
      dispatcher.perform(ExampleEntityQueryDTO.builder().withActive(Input.of(null)).build(), ResultStrategy.optional()).isEmpty()
   }

   def "a patch sets, preserves and explicitly clears a nullable description in PostgreSQL"() {
      given:
      def id = create().id
      def query = ExampleEntityQueryDTO.builder().withId(Input.of(id)).build()
      def set = ExampleEntityUpdateCommandDTO.builder().withId(id).withDescription(Input.of('Keep')).build()
      def omit = mapper.readValue('{"id":' + id.value() + ',"minutes":{"value":30}}', ExampleEntityUpdateCommandDTO)
      def clear = mapper.readValue('{"id":' + id.value() + ',"description":{"value":null}}', ExampleEntityUpdateCommandDTO)

      expect:
      dispatcher.execute(set).description == 'Keep'
      omit.description == Input.omitted()
      dispatcher.execute(omit).description == 'Keep'
      dispatcher.perform(query, ResultStrategy.single()).description == 'Keep'
      clear.description == Input.of(null)
      dispatcher.execute(clear).description == null

      when:
      def row = dispatcher.perform(query, ResultStrategy.single())

      then:
      row.description == null
      row.label == 'A' && row.minutes == new ExampleMinutes(30) && row.active
   }

   def "explicit null cannot replace required values or trigger a fallback"() {
      given:
      def id = create().id

      when:
      dispatcher.execute(ExampleEntityCreateCommandDTO.builder().withLabel('B').withMinutes(new ExampleMinutes(12))
            .withActive(Choice.of(null)).build())

      then:
      def invalidChoice = thrown(ConstraintViolationException)
      ValidationErrors.from(invalidChoice)*.path == ['active']

      when:
      dispatcher.execute(ExampleEntityUpdateCommandDTO.builder().withId(id).withLabel(Input.of('B'))
            .withMinutes(Input.of(null)).build())

      then:
      def invalidInput = thrown(ConstraintViolationException)
      ValidationErrors.from(invalidInput)*.path == ['minutes']
      dispatcher.perform(ExampleEntityQueryDTO.builder().build(), ResultStrategy.single()).label == 'A'
   }

   def "missing identifiers and null wrappers fail before dispatch"() {
      when:
      mapper.readValue(json, ExampleEntityUpdateCommandDTO)

      then:
      thrown(JsonMappingException)
      Statements.sql.empty

      where:
      json << ['{}', '{"id":1,"description":null}']
   }

   def "columns are copied and a null selection cannot silently broaden a read"() {
      given:
      def columns = [LABEL]
      def query = ExampleEntityQueryDTO.builder().withColumns(Input.of(columns)).build()
      columns.clear()
      create()

      expect:
      dispatcher.perform(query, ResultStrategy.single()).minutes == null

      when:
      ExampleEntityQueryDTO.builder().withColumns(Input.of(null)).build()

      then:
      thrown(NullPointerException)
   }

   def "a typed filter and one-column projection preserve the VO and scalar JSON contract"() {
      given:
      def saved = create('  A  ', 1441)
      create('B', 5)
      def json = mapper.writeValueAsString(saved)
      def dto = mapper.readValue('{"minutes":{"value":1441},"columns":{"value":["MINUTES"]}}', ExampleEntityQueryDTO)
      Statements.sql.clear()

      when:
      def result = dispatcher.perform(dto, ResultStrategy.single())

      then:
      saved.label == 'A'
      mapper.readTree(json).get('id').longValue() == saved.id.value()
      mapper.readTree(json).get('minutes').intValue() == 1441
      result.minutes == new ExampleMinutes(1441)
      result.label == null && result.id == null
      Statements.columns() == ['minutes']
      dispatcher.perform(dto, ResultStrategy.count()) == 1
      dispatcher.perform(ExampleEntityQuery.builder().withMinutes(Input.of(new ExampleMinutes(5))).build(),
            ResultStrategy.single()).label == new ExampleLabel('B')
      spring.getBean(JdbcTemplate).queryForObject('select minutes from example_entity where id=?',
            Integer, saved.id.value()) == 1441
   }

   def "invalid input fails before SQL at the public and internal boundaries"() {
      when:
      dispatcher.perform(ExampleEntityQueryDTO.builder().withId(Input.of(null)).build(), ResultStrategy.all())

      then:
      def outer = thrown(ConstraintViolationException)
      outer.constraintViolations.first().rootBeanClass == ExampleEntityQueryDTO
      Statements.sql.empty

      when:
      dispatcher.perform(ExampleEntityQuery.builder().withId(Input.of(null)).build(), ResultStrategy.all())

      then:
      def inner = thrown(ConstraintViolationException)
      inner.constraintViolations.first().rootBeanClass == ExampleEntityQuery
      Statements.sql.empty

      when:
      dispatcher.execute(new ExampleEntityCreateCommand(new ExampleLabel('Valid'), new ExampleMinutes(1), Choice.of(null)))

      then:
      def command = thrown(ConstraintViolationException)
      command.constraintViolations.first().rootBeanClass == ExampleEntityCreateCommand
      Statements.sql.empty
   }

   def "JSON cannot truncate fractions or accept a malformed value"() {
      when:
      mapper.readValue(json, ExampleEntityUpdateCommandDTO)

      then:
      thrown(JsonMappingException)
      Statements.sql.empty

      where:
      json << ['{"id":1,"minutes":{"value":15.9}}', '{"id":1.1}', '{"id":1,"minutes":{"value":0}}',
               '{"id":1,"minutes":{"value":"15"}}', '{"id":9223372036854775808}']
   }

   def "PostgreSQL protects required data even when the Java factory is bypassed"() {
      when:
      spring.getBean(JdbcTemplate).update(
            'insert into example_entity(label, minutes, active, version) values (?, ?, true, 0)', label, minutes)

      then:
      thrown(DataIntegrityViolationException)

      where:
      label | minutes
      'X'   | 0
      '  '  | 1
      'X'   | null
   }

   def "a domain failure has a stable code and does not echo the original input"() {
      when:
      new ExampleLabel('   ')

      then:
      def problem = thrown(InvalidValueException)
      problem.at('label').code() == 'label.blank'
      problem.at('label').path() == 'label'
   }

   def "JPA revalidates a malformed row during hydration"() {
      given:
      def em = spring.getBean(EntityManagerFactory).createEntityManager()

      when:
      em.createNativeQuery('''select 777::bigint as id, 0::bigint as version, 'valid' as label,
                                     0 as minutes, true as active, null::varchar as description''', ExampleEntity).singleResult

      then:
      def failure = thrown(PersistenceException)
      failure.cause instanceof InvalidValueException
      failure.cause.code == 'minutes.positive'

      cleanup:
      em.close()
   }

   def "a DTO cursor continues by converted minutes, label and ID without exposing the extra keys"() {
      given:
      create('B', 30)
      create('A', 30)
      create('B', 30)
      create('C', 15)
      create('Hidden', 30, false)
      Statements.sql.clear()

      when:
      def first = client.activeLabels(2, null)
      def last = client.activeLabels(2, first.nextCursor)

      then:
      first.content*.label == ['A', 'B']
      last.content*.label == ['B', 'C']
      first.hasNext && !last.hasNext
      (first.content + last.content).every { it.id == null && it.minutes == null && it.active == null }
      Statements.sql.size() == 2
      Statements.columns() == ['label', 'minutes', 'id']
      Statements.sql.every { !it.contains('offset') && !it.contains('count(') }

      when:
      Statements.sql.clear()
      client.activeLabels(2, 'broken')

      then:
      thrown(IllegalArgumentException)
      Statements.sql.empty
   }

   def "DTO pages go backwards in display order with converted keys and a partial last page"() {
      given:
      create('A', 45)
      create('B', 45)
      create('C', 30)
      create('D', 30)
      create('E', 15)
      create('Hidden', 30, false)
      Statements.sql.clear()

      when:
      def first = client.activeLabels(2, null)
      def middle = client.activeLabels(2, first.nextCursor)
      def last = client.activeLabels(2, middle.nextCursor)
      def back = client.activeLabels(2, last.previousCursor)
      def start = client.activeLabels(2, back.previousCursor)
      def again = client.activeLabels(2, back.nextCursor)

      then:
      !first.hasPrevious() && first.previousCursor == null
      middle.hasPrevious() && middle.hasNext()
      !last.hasNext() && last.hasPrevious()
      first.content*.label == ['A','B']
      middle.content*.label == ['C','D']
      last.content*.label == ['E']
      back.content*.label == middle.content*.label
      back.nextCursor == middle.nextCursor && back.previousCursor == middle.previousCursor
      !start.hasPrevious() && start.content*.label == first.content*.label
      again.content*.label == last.content*.label
      back.content.every { it.id == null && it.minutes == null }
      Statements.sql.size() == 6
      Statements.sql.every { !it.contains('offset') && !it.contains('count(') }

      when:
      def json = mapper.readTree(mapper.writeValueAsString(back))

      then:
      json.get('hasPrevious').booleanValue()
      json.get('previousCursor').textValue() == back.previousCursor
      json.get('hasNext').booleanValue()
      json.get('nextCursor').textValue() == back.nextCursor
   }

   def "a result assembler failure rolls back the insert inside a public command"() {
      when:
      dispatcher.execute(new MappingFailureCommandAssembler.MappingFailureCommandDTO())

      then:
      def error = thrown(IllegalStateException)
      error.message == 'Mapping failed, transaction active = true'
      messageCount() == 0
      notifications.delivered.empty
      Statements.sql.any { it.startsWith('insert into example_entity') }
      spring.getBean(JdbcTemplate).queryForObject('select count(*) from example_entity', Long) == 0L
   }

   def "a standalone CommandAdapter maps after the internal command has committed"() {
      given:
      def assembler = spring.getBean(MappingFailureCommandAssembler)
      def adapter = new CommandAdapter(dispatcher, assembler, assembler.resultAssembler())

      when:
      adapter.execute(new MappingFailureCommandAssembler.MappingFailureCommandDTO())

      then:
      def error = thrown(IllegalStateException)
      error.message == 'Mapping failed, transaction active = false'
      messageCount() == 1
      worker.dispatchPending() == 1
      notifications.delivered.size() == 1
      spring.getBean(JdbcTemplate).queryForObject('select count(*) from example_entity', Long) == 1L
   }

   def "strict startup checks the persistence unit and the dispatcher blocks a write during DTO mapping"() {
      given:
      assert spring.containsBean('fmzJpaTransactionCheck')
      def saved = create()
      Statements.sql.clear()
      def query = ExampleEntityQueryDTO.builder().withId(Input.of(saved.id)).build()
      def strategy = ResultStrategy.single().transformed({ row ->
         dispatcher.execute(ExampleEntityUpdateCommandDTO.builder()
               .withId(row.id).withDescription(Input.of('forbidden')).build())
      } as java.util.function.Function)

      when:
      dispatcher.perform(query, strategy)

      then:
      def error = thrown(CommandInQueryException)
      error.message.contains('ExampleEntityUpdateCommandDTO')
      Statements.sql.size() == 1
      Statements.sql.first().startsWith('select ')
      dispatcher.perform(query, ResultStrategy.single()).description == null
   }

   def "catching a nested result assembler failure cannot commit a fallback insert"() {
      given:
      def outer = new RecoverCommand(inner: new MappingFailureCommandAssembler.MappingFailureCommandDTO())

      when:
      dispatcher.execute(outer)

      then:
      def failure = thrown(CommandRollbackException)
      failure.cause.is(outer.caught)
      failure.cause.message == 'Mapping failed, transaction active = true'
      messageCount() == 0
      notifications.delivered.empty
      Statements.sql.count { it.startsWith('insert into example_entity') } == 2
      spring.getBean(JdbcTemplate).queryForObject('select count(*) from example_entity', Long) == 0L
   }

   def "a rejected DTO never joined the transaction so the outer command can recover"() {
      given:
      def invalid = ExampleEntityCreateCommandDTO.builder().withLabel(' ').withMinutes(new ExampleMinutes(5)).build()
      def outer = new RecoverCommand(inner: invalid)

      when:
      def result = dispatcher.execute(outer)

      then:
      outer.caught instanceof ConstraintViolationException
      result.label == 'Fallback'
      worker.dispatchPending() == 1
      notifications.delivered*.payload == [result.id.value().toString()]
      spring.getBean(JdbcTemplate).queryForObject('select label from example_entity', String) == 'Fallback'
   }

   static class RecoverCommand extends AutonomousCommand<ExampleEntityDTO> {
      Command<?> inner
      RuntimeException caught

      protected ExampleEntityDTO execute(AutonomousCommandContext context) {
         try {
            context.execute(inner)
         } catch (RuntimeException failure) {
            caught = failure
         }
         return context.execute(ExampleEntityCreateCommandDTO.builder()
               .withLabel('Fallback').withMinutes(new ExampleMinutes(5)).build())
      }
   }

   def "a version conflict detected only at commit remains an optimistic lock failure"() {
      given:
      def row = create()
      // A separate connection commits a competing write after Hibernate has loaded the entity.
      def competitor = new JdbcTemplate(new DriverManagerDataSource(postgres.jdbcUrl, postgres.username, postgres.password))
      def outer = new StaleUpdateCommand(id: row.id, competitor: competitor)

      when:
      dispatcher.execute(outer)

      then:
      thrown(OptimisticLockingFailureException)
      outer.reachedEnd
      spring.getBean(JdbcTemplate).queryForObject('select description from example_entity', String) == 'winner'
   }

   static class StaleUpdateCommand extends AutonomousCommand<Void> {
      ExampleEntityId id
      JdbcTemplate competitor
      boolean reachedEnd

      protected Void execute(AutonomousCommandContext context) {
         context.execute(ExampleEntityUpdateCommandDTO.builder().withId(id)
               .withDescription(Input.of('stale')).build())
         assert competitor.update('update example_entity set description = ?, version = version + 1 where id = ?',
               'winner', id.value()) == 1
         reachedEnd = true
         return null
      }
   }

   def 'a notification listener on a separate connection already sees the committed row'() {
      given:
      def observer = new JdbcTemplate(new DriverManagerDataSource(postgres.jdbcUrl, postgres.username, postgres.password))
      def labels = []
      notifications.onDelivery = { event ->
         labels << observer.queryForObject('select label from example_entity where id = ?', String, Long.parseLong(event.payload()))
      }

      when:
      def saved = create('Visible')

      then:
      notifications.delivered.empty
      messageCount() == 1
      worker.dispatchPending() == 1
      notifications.delivered*.payload == [saved.id.value().toString()]
      notifications.delivered.first().id().toString() == spring.getBean(JdbcTemplate).queryForObject('select id from fmz_outbox', String)
      worker.dispatchPending() == 0
      labels == ['Visible']
   }

   def 'a failed delivery is persisted for retry and never repeats the create command'() {
      given:
      notifications.onDelivery = { throw new IllegalStateException('delivery unavailable') }

      when:
      def saved = create('Committed')

      then:
      saved.id
      worker.dispatchPending() == 1
      notifications.delivered.size() == 1
      spring.getBean(JdbcTemplate).queryForObject('select label from example_entity', String) == 'Committed'
      spring.getBean(JdbcTemplate).queryForObject(
            'select attempts from fmz_outbox where sent_at is null and last_error_type is not null', Integer) == 1
   }

   def 'an optional afterCommit hook can still fail after the durable message commits'() {
      given:
      def failure = new IllegalStateException('in-memory notification failed')

      when:
      dispatcher.execute(new VolatileNotificationCommand(failure: failure))

      then:
      def error = thrown(AfterCommitException)
      error.cause.is(failure)
      messageCount() == 1
      worker.dispatchPending() == 1
      notifications.delivered.size() == 1
   }

   static class VolatileNotificationCommand extends AutonomousCommand<Void> {
      RuntimeException failure

      protected Void execute(AutonomousCommandContext context) {
         context.execute(ExampleEntityCreateCommandDTO.builder()
               .withLabel('Committed').withMinutes(new ExampleMinutes(5)).build())
         context.afterCommit { throw failure }
         return null
      }
   }

   def 'corrupt input leaves no receipt and a v1 retry decodes only on its first successful delivery'() {
      given:
      def db = spring.getBean(JdbcTemplate)
      def id = UUID.randomUUID()
      def receive = { payload -> EventReceiveCommand.of(ExampleEntityEventSubscriber.SUBSCRIBER,
            new OutboxMessage(id, 'example-entity.created.v1', payload)) }

      when:
      dispatcher.execute(receive('broken'))

      then:
      thrown(UncheckedIOException)
      db.queryForObject('select count(*) from fmz_inbox', Long) == 0
      db.queryForObject('select count(*) from example_creation_log', Long) == 0

      expect:
      dispatcher.execute(receive('42')) == InboxResult.PROCESSED
      dispatcher.execute(receive('broken')) == InboxResult.DUPLICATE
      db.queryForObject('select entity_id from example_creation_log', Long) == 42
   }

   def 'rollback of the outer transaction releases the receipt and reverts the local SQL effect'() {
      given:
      def db = spring.getBean(JdbcTemplate)
      def receive = ProcessInboxMessageCommand.of(ExampleEntityEventSubscriber.SUBSCRIBER, UUID.randomUUID(),
            new ExampleEntityLogCreationCommand(new ExampleEntityId(9L)))

      when:
      dispatcher.execute(new AbortReceiptCommand(receive: receive))

      then:
      thrown(IllegalStateException)
      db.queryForObject('select count(*) from fmz_inbox', Long) == 0
      db.queryForObject('select count(*) from example_creation_log', Long) == 0
      dispatcher.execute(receive) == InboxResult.PROCESSED
      dispatcher.execute(receive) == InboxResult.DUPLICATE
      db.queryForObject('select entity_id from example_creation_log', Long) == 9
   }

   static class AbortReceiptCommand extends AutonomousCommand<Void> {
      ProcessInboxMessageCommand receive

      protected Void execute(AutonomousCommandContext context) {
         assert context.execute(receive) == InboxResult.PROCESSED
         throw new IllegalStateException('abort')
      }
   }

   def 'correlation reaches the create executor through the DTO assembler and the local receipt after commit'() {
      given:
      def requestId = UUID.randomUUID()
      def provider = spring.getBean(ExecutionContextProvider)

      when:
      def saved = client.createWithCorrelation(requestId)

      then:
      notifications.receipts == [new ExampleEntityCreationReceipt(saved.id, requestId)]
      provider.current().find(ExampleEntityContext.CORRELATION_ID).empty
      notifications.delivered.empty
      messageCount() == 1
      worker.dispatchPending() == 1
      notifications.delivered*.payload == [saved.id.value().toString()]
      notifications.delivered.first().id() != requestId
      notifications.delivered.first().metadata() == [correlationId: requestId.toString()]

      when:
      create('No metadata')

      then:
      notifications.receipts.size() == 1
      messageCount() == 2
      worker.dispatchPending() == 1
      notifications.delivered.last().metadata().isEmpty()
   }

   def 'a failed DTO result mapping rolls back the scoped command and drops its local confirmation'() {
      given:
      def execution = ExecutionContext.empty().with(ExampleEntityContext.CORRELATION_ID, UUID.randomUUID())

      when:
      dispatcher.withContext(execution).execute(new MappingFailureCommandAssembler.MappingFailureCommandDTO())

      then:
      def failure = thrown(IllegalStateException)
      failure.message == 'Mapping failed, transaction active = true'
      notifications.receipts.empty
      messageCount() == 0
      spring.getBean(ExecutionContextProvider).current().find(ExampleEntityContext.CORRELATION_ID).empty
   }

   def 'two event IDs sharing a correlation remain separate Inbox deliveries'() {
      given:
      def requestId = UUID.randomUUID()
      def db = spring.getBean(JdbcTemplate)

      when:
      def first = client.createWithCorrelation(requestId)
      def second = client.createWithCorrelation(requestId)

      then:
      first.id != second.id
      worker.dispatchPending() == 2
      notifications.delivered*.metadata() == [[correlationId: requestId.toString()]] * 2
      notifications.delivered*.id().toSet().size() == 2
      db.queryForObject('select count(*) from fmz_inbox', Long) == 2
      db.queryForObject('select count(*) from example_creation_log', Long) == 2
   }

   def 'a conflicting type for the exported key rolls back the entity and the typed event'() {
      given:
      def db = spring.getBean(JdbcTemplate)
      def key = ContextKey.of(ExampleEntityContext.CORRELATION_ID.name(), String)
      def scope = ExecutionContext.empty().with(key, 'invalid')

      when:
      dispatcher.withContext(scope).execute(ExampleEntityCreateCommandDTO.builder()
            .withLabel('Conflict').withMinutes(new ExampleMinutes(15)).build())

      then:
      def error = thrown(IllegalArgumentException)
      error.message.contains(key.name())
      db.queryForObject('select count(*) from example_entity', Long) == 0
      messageCount() == 0
      notifications.receipts.empty
      dispatcher.executionContext().find(key).empty
   }

   def 'the local subscriber restores only delivery metadata and returns to the caller after duplicate and legacy messages'() {
      given:
      def db = spring.getBean(JdbcTemplate)
      def correlation = UUID.randomUUID()
      def cause = UUID.randomUUID()
      def key = ExampleEntityContext.CORRELATION_ID
      def parent = UUID.randomUUID()
      def scope = ExecutionContext.empty().with(key, parent)
      def event = new OutboxMessage(UUID.randomUUID(), 'example-entity.created.v1', '52',
            [correlationId: correlation.toString(), causationId: cause.toString()])
      def legacy = new OutboxMessage(UUID.randomUUID(), event.topic(), '53')
      def sender = spring.getBean(OutboxSender)
      def contexts = spring.getBean(ExecutionContextProvider)

      when:
      contexts.runWith(scope) {
         sender.send(event)
         sender.send(event)
         assert contexts.current().require(key) == parent
         sender.send(legacy)
         assert contexts.current().require(key) == parent
         assert contexts.current().find(InboxContext.MESSAGE_ID).empty
      }

      then:
      db.queryForObject('select message_id from example_creation_log where entity_id=52', UUID) == event.id()
      db.queryForObject('select correlation_id from example_creation_log where entity_id=52', UUID) == correlation
      db.queryForObject('select causation_id from example_creation_log where entity_id=52', UUID) == cause
      db.queryForObject('select message_id from example_creation_log where correlation_id is null and causation_id is null', UUID) == legacy.id()
      db.queryForObject('select count(*) from fmz_inbox', Long) == 2
      contexts.current().find(key).empty
   }

   def 'a malformed correlation cannot reserve an Inbox ID and a corrected redelivery succeeds'() {
      given:
      def id = UUID.randomUUID()
      def db = spring.getBean(JdbcTemplate)
      def command = { value -> EventReceiveCommand.of(ExampleEntityEventSubscriber.SUBSCRIBER,
            new OutboxMessage(id, 'example-entity.created.v1', '7', [correlationId: value])) }
      def valid = UUID.randomUUID()

      when:
      dispatcher.execute(command('1-1-1-1-1'))

      then:
      thrown(IllegalArgumentException)
      db.queryForObject('select count(*) from fmz_inbox', Long) == 0
      db.queryForObject('select count(*) from example_creation_log', Long) == 0
      dispatcher.execute(command(valid.toString())) == InboxResult.PROCESSED
      db.queryForObject('select correlation_id from example_creation_log', UUID) == valid
   }

   def 'Kafka and local delivery share the same recipient, correlation and idempotency key'() {
      given:
      def db = spring.getBean(JdbcTemplate)
      def id = UUID.randomUUID()
      def correlation = UUID.randomUUID()
      def cause = UUID.randomUUID()
      def metadata = [correlationId: correlation.toString(), causationId: cause.toString()]
      def record = new ConsumerRecord('example-entity.created.v1', 0, 15L, 'entity-7', '7')
      record.headers().add(KafkaInbox.MESSAGE_ID, id.toString().getBytes('UTF-8'))
      record.headers().add(KafkaInbox.METADATA, mapper.writeValueAsBytes(metadata))

      expect:
      client.receiveFromKafka(record) == InboxResult.PROCESSED
      dispatcher.execute(EventReceiveCommand.of(ExampleEntityEventSubscriber.SUBSCRIBER,
            new OutboxMessage(id, record.topic(), record.value(), metadata))) == InboxResult.DUPLICATE
      db.queryForObject('select correlation_id from example_creation_log', UUID) == correlation
      db.queryForObject('select message_id from example_creation_log', UUID) == id
      db.queryForObject('select causation_id from example_creation_log', UUID) == cause
      dispatcher.executionContext().find(ExampleEntityContext.CORRELATION_ID).empty
   }

   static class OperationLogs extends AppenderBase<ILoggingEvent> {
      Map<Class, Map<String, String>> fields = [:]

      @Override
      protected void append(ILoggingEvent event) {
         fields[event.argumentArray.first()] = new HashMap<>(event.getMDCPropertyMap())
      }
   }

   def 'Logback sees the DTO, mapped operation, afterCommit and restored Inbox context with no thread residue'() {
      given:
      def request = UUID.randomUUID()
      def previous = MDC.getCopyOfContextMap()
      MDC.put('correlationId', 'caller')
      MDC.put('subscriberId', 'outside')
      MDC.put('trace', 'local')
      def logs = new OperationLogs()
      def loggers = [LoggingCommandInterceptor, LoggingQueryInterceptor].collect { LoggerFactory.getLogger(it) }
      logs.start()
      loggers.each { it.addAppender(logs) }
      def receiptFields
      notifications.onReceipt = { receiptFields = MDC.getCopyOfContextMap() }

      when:
      client.createWithCorrelation(request)
      client.activeDTOs()
      def sent = worker.dispatchPending()

      then:
      sent == 1
      def expected = [correlationId: request.toString(), trace: 'local']
      logs.fields[ExampleEntityCreateCommandDTO] == expected
      logs.fields[ExampleEntityCreateCommand] == expected
      receiptFields == expected
      logs.fields[ExampleEntityQueryDTO] == [trace: 'local']
      logs.fields[ExampleEntityQuery] == [trace: 'local']
      def delivery = expected + [messageId: notifications.delivered.first().id().toString(),
                                  subscriberId: ExampleEntityEventSubscriber.SUBSCRIBER]
      logs.fields[EventReceiveCommand] == delivery
      logs.fields[ProcessInboxMessageCommand] == delivery
      logs.fields[ExampleEntityLogCreationCommand] == delivery
      MDC.get('correlationId') == 'caller'
      MDC.get('subscriberId') == 'outside'
      MDC.get('messageId') == null

      cleanup:
      loggers.each { it.detachAppender(logs) }
      logs.stop()
      MDC.setContextMap(previous ?: [:])
   }

   def 'the log policy rejects a direct command or wrong subscriber and rolls back an unaccepted receipt'() {
      given:
      def db = spring.getBean(JdbcTemplate)
      def id = UUID.randomUUID()
      def command = new ExampleEntityLogCreationCommand(new ExampleEntityId(9L))
      def previous = MDC.getCopyOfContextMap()
      MDC.put('subscriberId', ExampleEntityEventSubscriber.SUBSCRIBER)
      MDC.put('messageId', id.toString())

      when:
      dispatcher.execute(command)

      then:
      def failure = thrown(IllegalStateException)
      failure.message.contains(ExampleEntityEventSubscriber.SUBSCRIBER)

      when:
      dispatcher.execute(ProcessInboxMessageCommand.of('billing', id, command))

      then:
      thrown(IllegalStateException)
      db.queryForObject('select count(*) from fmz_inbox', Long) == 0
      db.queryForObject('select count(*) from example_creation_log', Long) == 0
      MDC.get('subscriberId') == ExampleEntityEventSubscriber.SUBSCRIBER
      dispatcher.executionContext().find(InboxContext.MESSAGE_ID).empty
      dispatcher.execute(ProcessInboxMessageCommand.of(ExampleEntityEventSubscriber.SUBSCRIBER, id, command)) == InboxResult.PROCESSED
      db.queryForObject('select count(*) from example_creation_log', Long) == 1

      cleanup:
      MDC.setContextMap(previous ?: [:])
   }
}
