package com.filipmikolajzeglen.example

import com.filipmikolajzeglen.cqrs.core.Dispatcher
import com.filipmikolajzeglen.security.*
import com.filipmikolajzeglen.values.Input
import java.time.Instant
import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.testcontainers.containers.PostgreSQLContainer
import spock.lang.Shared
import spock.lang.Specification

class ExampleClientSpec extends Specification {
   @Shared PostgreSQLContainer postgres = new PostgreSQLContainer('postgres:16-alpine')
   @Shared def spring = new AnnotationConfigApplicationContext()
   @Shared Map tokens = ['partner-a', 'partner-b', 'reader', 'editor'].collectEntries {
      [(it): SecretSource.generateToken()]
   }
   @Shared ExampleEntityApi api
   @Shared JdbcTemplate jdbc

   def setupSpec() {
      postgres.start()
      spring.environment.setActiveProfiles('client-api')
      TestPropertyValues.of(
            'spring.datasource.url=' + postgres.jdbcUrl,
            'spring.datasource.username=' + postgres.username,
            'spring.datasource.password=' + postgres.password,
            'spring.jpa.hibernate.ddl-auto=create-drop',
            'fmz.cqrs.outbox.enabled=false',
            'fmz.security.clients=clients.yml'
      ).applyTo(spring)
      SecretSource source = { String ref ->
         String id = ref.split('/')[-1].split('#')[0]
         new SecretSource.Secret(tokens[id], Instant.MAX)
      } as SecretSource
      spring.beanFactory.registerSingleton('fixtureSecrets', source)
      spring.register(ExampleConfiguration)
      spring.refresh()
      api = spring.getBean(ExampleEntityApi)
      jdbc = spring.getBean(JdbcTemplate)
   }

   def cleanupSpec() {
      spring.close()
      postgres.stop()
   }

   String auth(String id) { 'Bearer ' + tokens[id] }

   def "the checked-in client matrix protects both channels, writes, reads and the outbox"() {
      given:
      def dto = ExampleEntityCreateCommandDTO.builder().withLabel('First').withMinutes(new ExampleMinutes(15)).build()
      def query = ExampleEntityQueryDTO.builder().build()
      def a = 'partner-a'
      def b = 'partner-b'

      when:
      api.createGrpc(a, auth(a), dto)

      then:
      thrown(ClientDirectory.Forbidden)

      when:
      spring.getBean(Dispatcher).execute(dto)

      then:
      thrown(ClientDirectory.Unauthorized)

      when:
      api.createRest(a, auth(b), dto)

      then:
      thrown(ClientDirectory.Unauthorized)
      api.findRest('reader', auth('reader'), query).empty
      outboxSize() == 0

      when:
      def created = api.createRest(a, auth(a), dto)
      def update = ExampleEntityUpdateCommandDTO.builder().withId(created.id).withLabel(Input.of('Updated')).build()

      then:
      outboxSize() == 1
      api.findGrpc(b, auth(b), query)*.label == ['First']
      api.updateGrpc(b, auth(b), update).label == 'Updated'
      api.findRest('editor', auth('editor'), query)*.label == ['Updated']
      api.updateRest('editor', auth('editor'), created.id, update).id == created.id

      when:
      api.findRest(b, auth(b), query)

      then:
      thrown(ClientDirectory.Forbidden)

      when:
      api.findGrpc('reader', auth('reader'), query)

      then:
      thrown(ClientDirectory.Forbidden)
      spring.getBean(ClientSecurity).currentClientId().empty
   }

   private long outboxSize() {
      jdbc.queryForObject('select count(*) from fmz_outbox', Long)
   }
}
