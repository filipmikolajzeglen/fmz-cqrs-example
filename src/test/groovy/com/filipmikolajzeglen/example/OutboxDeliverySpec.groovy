package com.filipmikolajzeglen.example

import com.filipmikolajzeglen.cqrs.core.ContextKey
import com.filipmikolajzeglen.cqrs.core.Dispatcher
import com.filipmikolajzeglen.cqrs.core.ExecutionContext
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxMessage
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxWorker
import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.ApplicationListener
import org.springframework.context.PayloadApplicationEvent
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.testcontainers.containers.PostgreSQLContainer
import spock.lang.Specification
import spock.util.concurrent.PollingConditions

import java.util.concurrent.CopyOnWriteArrayList

class OutboxDeliverySpec extends Specification {
   def postgres = new PostgreSQLContainer('postgres:16-alpine')
   def events = new CopyOnWriteArrayList<OutboxMessage>()
   def conditions = new PollingConditions(timeout: 15, delay: 0.05)
   AnnotationConfigApplicationContext app

   private void startApp(int retryMs) {
      app = new AnnotationConfigApplicationContext()
      TestPropertyValues.of(
            'spring.datasource.url=' + postgres.jdbcUrl,
            'spring.datasource.username=' + postgres.username,
            'spring.datasource.password=' + postgres.password,
            'spring.jpa.hibernate.ddl-auto=update',
            'fmz.cqrs.outbox.poll-interval-ms=50',
            'fmz.cqrs.outbox.initial-retry-ms=' + retryMs
      ).applyTo(app)
      app.addApplicationListener({ event ->
         if (event instanceof PayloadApplicationEvent && event.payload instanceof OutboxMessage) {
            events << event.payload
            if (events.size() <= 2) throw new IllegalStateException('acknowledgement lost')
         }
      } as ApplicationListener)
      app.register(ExampleConfiguration)
      app.refresh()
      assert app.getBean(OutboxWorker)
   }

   def cleanup() {
      app?.close()
      postgres.stop()
   }

   def 'two lost acknowledgements and a restart lead to three deliveries and one committed effect'() {
      given:
      postgres.start()
      def db = new JdbcTemplate(new DriverManagerDataSource(postgres.jdbcUrl, postgres.username, postgres.password))
      startApp(2500)
      def correlation = UUID.randomUUID()
      def scope = ExecutionContext.empty().with(ExampleEntityContext.CORRELATION_ID, correlation)
            .with(ContextKey.of('local', String), 'private')

      when:
      def result = app.getBean(Dispatcher).withContext(scope).execute(ExampleEntityCreateCommandDTO.builder()
            .withLabel('Durable').withMinutes(new ExampleMinutes(5)).build())

      then:
      conditions.eventually {
         assert db.queryForObject('''select count(*) from fmz_outbox
               where attempts = 1 and sent_at is null and lease_token is null
               and last_error_type is not null and available_at > current_timestamp''', Long) == 1
      }

      db.queryForObject('select entity_id from example_creation_log', Long) == result.id.value()
      db.queryForObject('select count(*) from fmz_inbox', Long) == 1

      when:
      app.close()
      def id = db.queryForObject('select id from fmz_outbox', String)
      assert db.queryForObject('select metadata_json from fmz_outbox', String) ==
            '{"correlationId":"' + correlation + '"}'
      startApp(100)

      then:
      conditions.eventually {
         assert db.queryForObject('''select attempts from fmz_outbox
               where sent_at is not null and last_error_type is null and lease_token is null''', Integer) == 3
      }
      db.queryForObject('select message_id from fmz_inbox', String) == id
      db.queryForObject('select entity_id from example_creation_log', Long) == result.id.value()
      db.queryForObject('select correlation_id from example_creation_log', UUID) == correlation
      db.queryForObject('select message_id from example_creation_log', UUID).toString() == id
      db.queryForObject('select causation_id from example_creation_log', UUID) == null
      events.size() == 3
      events.every { it.metadata() == [correlationId: correlation.toString()] }
      id != correlation.toString()
      events.every { it.id().toString() == id && it.payload() == result.id.value().toString() }
      db.queryForObject('select count(*) from example_entity', Long) == 1
      db.queryForObject('select count(*) from fmz_outbox', Long) == 1
   }
}
