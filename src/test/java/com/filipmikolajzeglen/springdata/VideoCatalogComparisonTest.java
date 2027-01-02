package com.filipmikolajzeglen.springdata;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.filipmikolajzeglen.cqrs.core.Dispatcher;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.example.Video;
import com.filipmikolajzeglen.example.VideoConfiguration;
import com.filipmikolajzeglen.example.VideoCreateCommandDTO;
import com.filipmikolajzeglen.example.VideoDuration;
import com.filipmikolajzeglen.example.VideoId;
import com.filipmikolajzeglen.example.VideoQueryDTO;
import com.filipmikolajzeglen.example.VideoUpdateCommandDTO;
import com.filipmikolajzeglen.values.Input;
import com.filipmikolajzeglen.values.InvalidValueException;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

import static com.filipmikolajzeglen.example.VideoColumn.DURATION;
import static com.filipmikolajzeglen.example.VideoColumn.TITLE;
import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class VideoCatalogComparisonTest
{
   @Configuration(proxyBeanMethods = false)
   @EntityScan(basePackageClasses = {Video.class, JpaVideo.class})
   @EnableJpaRepositories(basePackageClasses = VideoRepository.class)
   static class ComparisonConfiguration {}

   public static class Statements implements StatementInspector
   {
      private static final List<String> selects = new ArrayList<>();

      @Override
      public String inspect(String sql)
      {
         if (sql.startsWith("select ")) selects.add(sql);
         return sql;
      }

      static void assertProjectionAndCount()
      {
         assertEquals(2, selects.size(), selects::toString);
         var projection = selects.getFirst().split(" from ")[0].substring("select ".length());
         var fields = Arrays.stream(projection.split(",")).map(field -> field.substring(field.lastIndexOf('.') + 1)).toList();
         assertEquals(List.of("title", "duration"), fields);
         assertTrue(selects.getLast().startsWith("select count("), selects::toString);
      }
   }

   private final PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");
   private final AnnotationConfigApplicationContext spring = new AnnotationConfigApplicationContext();
   private Dispatcher dispatcher;
   private VideoService service;
   private JdbcTemplate jdbc;

   @BeforeAll
   void start()
   {
      db.start();
      TestPropertyValues.of("spring.datasource.url=" + db.getJdbcUrl(),
            "spring.datasource.username=" + db.getUsername(), "spring.datasource.password=" + db.getPassword(),
            "spring.jpa.hibernate.ddl-auto=create-drop", "fmz.cqrs.outbox.enabled=false",
            "spring.jpa.properties.hibernate.session_factory.statement_inspector=" + Statements.class.getName())
            .applyTo(spring);
      spring.register(VideoConfiguration.class, ComparisonConfiguration.class, VideoService.class);
      spring.refresh();
      dispatcher = spring.getBean(Dispatcher.class);
      service = spring.getBean(VideoService.class);
      jdbc = spring.getBean(JdbcTemplate.class);
   }

   @AfterAll
   void stop()
   {
      try
      {
         spring.close();
      }
      finally
      {
         db.stop();
      }
   }

   @BeforeEach
   void clean()
   {
      jdbc.execute("truncate video, fmz_outbox, jpa_video, pending_event restart identity");
   }

   private VideoId create(String title, int duration)
   {
      var command = VideoCreateCommandDTO.builder()
            .withTitle(title)
            .withDuration(new VideoDuration(duration))
            .build();
      return dispatcher.execute(command).getId();
   }

   @Test
   void bothCatalogsShowOnlyActiveTitlesAndDurations()
   {
      create("Domowa pizza", 12);
      create("Apetyt", 5);
      var draft = create("Próba", 3);
      dispatcher.execute(VideoUpdateCommandDTO.builder()
            .withId(draft)
            .withActive(Input.of(false))
            .build());

      service.create("Domowa pizza", 12);
      service.create("Apetyt", 5);
      service.hide(service.create("Próba", 3));

      var expected = List.of(new VideoSummary("Apetyt", 5), new VideoSummary("Domowa pizza", 12));
      Statements.selects.clear();
      assertEquals(expected, service.list());
      assertEquals(2L, service.count());
      Statements.assertProjectionAndCount();

      Statements.selects.clear();
      var query = VideoQueryDTO.builder()
            .withActive(Input.of(true))
            .withColumns(Input.of(List.of(TITLE, DURATION)))
            .build();
      var list = dispatcher.perform(query, ResultStrategy.all());
      var count = dispatcher.perform(query, ResultStrategy.count());
      assertEquals(expected, list.stream().map(row -> new VideoSummary(row.getTitle(), row.getDuration().value())).toList());
      assertTrue(list.stream().allMatch(row -> row.getId() == null && row.getActive() == null));
      assertEquals(2L, count.longValue());
      Statements.assertProjectionAndCount();

      for (String table : List.of("pending_event", "fmz_outbox"))
      {
         assertEquals(List.of("1", "2", "3"), jdbc.queryForList(
               "select payload from " + table + " where topic = 'video.created.v1' order by payload", String.class));
      }
   }

   @Test
   void neitherCatalogCommitsTheVideoWhenEnqueuingFails()
   {
      jdbc.execute("alter table pending_event add constraint reject_event check (false)");
      jdbc.execute("alter table fmz_outbox add constraint reject_event check (false)");
      try
      {
         for (Runnable action : List.<Runnable>of(() -> service.create("Domowa pizza", 12), () -> create("Domowa pizza", 12)))
         {
            var failure = assertThrows(RuntimeException.class, action::run);
            Throwable cause = failure;
            while (cause.getCause() != null) cause = cause.getCause();
            assertTrue(cause.getMessage().contains("reject_event"), failure::toString);
         }
         for (String table : List.of("video", "jpa_video", "pending_event", "fmz_outbox"))
         {
            assertEquals(0L, jdbc.queryForObject("select count(*) from " + table, Long.class));
         }
      }
      finally
      {
         jdbc.execute("alter table pending_event drop constraint reject_event");
         jdbc.execute("alter table fmz_outbox drop constraint reject_event");
      }
   }

   @Test
   void jsonNumbersRepresentTwoDifferentDomainTypes() throws JsonProcessingException
   {
      var mapper = spring.getBean(ObjectMapper.class);
      var id = new VideoId(17);
      var duration = new VideoDuration(12);
      assertEquals("17", mapper.writeValueAsString(id));
      assertEquals("12", mapper.writeValueAsString(duration));
      assertEquals(id, mapper.readValue("17", VideoId.class));
      assertEquals(duration, mapper.readValue("12", VideoDuration.class));
      assertThrows(InvalidValueException.class, () -> new VideoId(0));
      assertThrows(InvalidValueException.class, () -> new VideoDuration(-1));
      assertThrows(JsonProcessingException.class, () -> mapper.readValue("0", VideoId.class));
      assertThrows(JsonProcessingException.class, () -> mapper.readValue("0", VideoDuration.class));
   }
}
