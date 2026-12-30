package com.filipmikolajzeglen.example

import com.fasterxml.jackson.databind.JsonMappingException
import com.fasterxml.jackson.databind.ObjectMapper
import com.filipmikolajzeglen.cqrs.core.Dispatcher
import com.filipmikolajzeglen.cqrs.core.Order
import com.filipmikolajzeglen.cqrs.core.ResultStrategy
import com.filipmikolajzeglen.values.Choice
import com.filipmikolajzeglen.values.Input
import org.hibernate.resource.jdbc.spi.StatementInspector
import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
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
            'spring.jpa.properties.hibernate.session_factory.statement_inspector=' + Statements.name
      ).applyTo(spring)
      spring.register(ExampleConfiguration)
      spring.refresh()
      mapper = spring.getBean(ObjectMapper)
      dispatcher = spring.getBean(Dispatcher)
      client = new ExampleEntityUsage(dispatcher)
   }

   def setup() {
      spring.getBean(JdbcTemplate).execute('truncate example_entity')
      Statements.sql.clear()
   }

   def cleanupSpec() {
      spring.close()
      postgres.stop()
   }

   private ExampleEntityDTO create(String label = 'A', int minutes = 15, boolean active = true) {
      dispatcher.execute(ExampleEntityCreateCommandDTO.builder()
            .withLabel(label).withMinutes(minutes).withActive(Choice.of(active)).build())
   }

   def "Java client creates, updates and reads the full DTO by ID"() {
      when:
      def result = client.createAndUpdate()

      then:
      result.id > 0
      result.label == 'B'
      result.minutes == 30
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
      rows*.label == ['A', 'B']
      rows*.minutes == [30, 15]
      rows.every { it.id == null && it.active == null && it.version == null }
      Statements.sql.size() == 1
      Statements.columns() == ['label', 'minutes']

      when:
      Statements.sql.clear()
      def views = client.activeDTOs()

      then:
      views*.label == rows*.label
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
      row.id == saved.id
      row.label == 'Full'
      row.minutes == 45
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
            .withLabel(Input.of(' New ')).withMinutes(Input.of(25)).withActive(Input.of(false)).build())

      then:
      before.id == id && before.minutes == null
      updated.id == id && updated.label == 'New' && updated.minutes == 25 && updated.active == false
      Statements.columns().containsAll(['id', 'label', 'minutes', 'active', 'description', 'version'])
      def persisted = dispatcher.perform(ExampleEntityQuery.builder().withId(Input.of(id)).build(), ResultStrategy.single())
      persisted.label == 'New' && persisted.minutes == 25 && persisted.active == false
   }

   def "invalid changes are rejected without overwriting the previous state"() {
      given:
      def id = create().id

      when:
      dispatcher.execute(ExampleEntityUpdateCommandDTO.builder().withId(id)
            .withLabel(Input.of(' ')).withMinutes(Input.of(20)).withActive(Input.of(false)).build())

      then:
      thrown(IllegalArgumentException)
      dispatcher.perform(ExampleEntityQueryDTO.builder().withId(Input.of(id)).build(), ResultStrategy.single()).label == 'A'

      when:
      create('Invalid', 0)

      then:
      thrown(IllegalArgumentException)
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
      def omit = mapper.readValue('{"id":' + id + ',"minutes":{"value":30}}', ExampleEntityUpdateCommandDTO)
      def clear = mapper.readValue('{"id":' + id + ',"description":{"value":null}}', ExampleEntityUpdateCommandDTO)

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
      row.label == 'A' && row.minutes == 30 && row.active
   }

   def "explicit null cannot replace required values or trigger a fallback"() {
      given:
      def id = create().id

      when:
      dispatcher.execute(ExampleEntityCreateCommandDTO.builder().withLabel('B').withMinutes(12)
            .withActive(Choice.of(null)).build())

      then:
      thrown(NullPointerException)

      when:
      dispatcher.execute(ExampleEntityUpdateCommandDTO.builder().withId(id).withLabel(Input.of('B'))
            .withMinutes(Input.of(null)).build())

      then:
      thrown(NullPointerException)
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
}
