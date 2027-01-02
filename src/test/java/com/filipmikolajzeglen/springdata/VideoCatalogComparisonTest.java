package com.filipmikolajzeglen.springdata;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.filipmikolajzeglen.cqrs.core.Dispatcher;
import com.filipmikolajzeglen.cqrs.core.Order;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.example.Video;
import com.filipmikolajzeglen.example.VideoColumn;
import com.filipmikolajzeglen.example.VideoConfiguration;
import com.filipmikolajzeglen.example.VideoDTO;
import com.filipmikolajzeglen.example.VideoCreateCommandDTO;
import com.filipmikolajzeglen.example.VideoDuration;
import com.filipmikolajzeglen.example.VideoId;
import com.filipmikolajzeglen.example.VideoPageRequest;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

import static com.filipmikolajzeglen.cqrs.core.Order.Direction.ASC;
import static com.filipmikolajzeglen.cqrs.core.Order.Direction.DESC;
import static com.filipmikolajzeglen.example.VideoColumn.DURATION;
import static com.filipmikolajzeglen.example.VideoColumn.ID;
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

      static void assertWindow(List<VideoColumn> columns)
      {
         assertSelection(columns.stream().map(VideoColumn::key).toList());
      }

      static void assertSelection(List<String> expected)
      {
         var data = selects.stream().filter(sql -> !sql.startsWith("select count(")).toList();
         assertEquals(1, data.size(), selects::toString);
         var sql = data.getFirst();
         assertTrue(sql.contains(" order by ") && (sql.contains(" fetch ") || sql.contains(" limit ")), sql);
         var selection = sql.substring(7, sql.indexOf(" from "));
         var actual = Arrays.stream(selection.split(",")).map(field -> field.substring(field.lastIndexOf('.') + 1)).toList();
         assertEquals(expected, actual, sql);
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

   private void addToBoth(String title, int duration, boolean active)
   {
      var id = create(title, duration);
      long jpaId = service.create(title, duration);
      if (!active)
      {
         service.hide(jpaId);
         dispatcher.execute(VideoUpdateCommandDTO.builder().withId(id).withActive(Input.of(false)).build());
      }
   }

   private void seedCatalog()
   {
      addToBoth("Domowa pizza", 12, true);
      addToBoth("Apetyt", 5, true);
      addToBoth("Próba", 3, false);
      addToBoth("Chleb", 25, true);
      addToBoth("Lemoniada", 8, true);
   }

   private void assertPage(Boolean active, Integer maxDuration, List<VideoColumn> columns,
         VideoColumn sort, Order.Direction direction, int page, int size, long total, List<Map<String, Object>> expected)
   {
      Statements.selects.clear();
      var springPage = service.search(active, maxDuration, columns, sort,
            Sort.Direction.valueOf(direction.name()), page, size);
      assertEquals(expected, springPage.getContent());
      assertEquals(total, springPage.getTotalElements());
      Statements.assertWindow(columns);

      Statements.selects.clear();
      var query = VideoQueryDTO.builder()
            .withActive(Input.omittedIfNull(active))
            .withMaxDuration(Input.omittedIfNull(maxDuration).map(VideoDuration::new))
            .withColumns(Input.of(columns))
            .build();
      var paging = new VideoPageRequest(page, size, sort, direction);
      var fmzPage = dispatcher.perform(query, paging.strategy());
      assertEquals(springPage.getNumber(), fmzPage.getPage());
      assertEquals(springPage.getSize(), fmzPage.getSize());
      assertEquals(springPage.getTotalElements(), fmzPage.getTotalElements());
      assertEquals(springPage.getTotalPages(), fmzPage.getTotalPages());
      assertEquals(expected, fmzPage.getContent().stream().map(VideoCatalogComparisonTest::row).toList());
      Statements.assertWindow(columns);
   }

   private static Map<String, Object> row(VideoDTO video)
   {
      var fields = new LinkedHashMap<String, Object>();
      if (video.getId() != null) fields.put("id", video.getId().value());
      if (video.getTitle() != null) fields.put("title", video.getTitle());
      if (video.getDuration() != null) fields.put("duration", video.getDuration().value());
      if (video.getActive() != null) fields.put("active", video.getActive());
      if (video.getDescription() != null) fields.put("description", video.getDescription());
      return fields;
   }

   @Test
   void dynamicPagesUseTheSameInclusiveFilterAndOnlyTheRequestedColumns()
   {
      seedCatalog();
      var columns = List.of(TITLE, DURATION);
      assertPage(true, 12, columns, DURATION, DESC, 0, 2, 3,
            List.of(Map.of("title", "Domowa pizza", "duration", 12), Map.of("title", "Lemoniada", "duration", 8)));
      assertPage(true, 12, columns, DURATION, DESC, 1, 2, 3, List.of(Map.of("title", "Apetyt", "duration", 5)));
      assertPage(true, 12, columns, DURATION, DESC, 2, 2, 3, List.of());
      assertPage(true, 12, List.of(TITLE), DURATION, DESC, 0, 2, 3,
            List.of(Map.of("title", "Domowa pizza"), Map.of("title", "Lemoniada")));
   }

   @Test
   void filtersCanBeOmittedIndependentlyAndFalseIsNotMissing()
   {
      seedCatalog();
      assertPage(false, null, List.of(TITLE), TITLE, ASC, 0, 2, 1, List.of(Map.of("title", "Próba")));
      assertPage(null, 5, List.of(DURATION), DURATION, ASC, 0, 2, 2,
            List.of(Map.of("duration", 3), Map.of("duration", 5)));
      assertPage(null, null, List.of(TITLE), TITLE, DESC, 0, 2, 5,
            List.of(Map.of("title", "Próba"), Map.of("title", "Lemoniada")));
      assertPage(true, 2, List.of(TITLE), TITLE, ASC, 0, 2, 0, List.of());
      assertPage(true, 12, List.of(DURATION, TITLE), DURATION, DESC, 0, 1, 3,
            List.of(Map.of("title", "Domowa pizza", "duration", 12)));
   }

   @Test
   void titleAndIdBreakTiesAcrossPagesEvenWhenNotSelected()
   {
      addToBoth("Pizza", 10, true);
      addToBoth("Apetyt", 10, true);
      addToBoth("Apetyt", 10, true);
      assertPage(true, 10, List.of(ID), DURATION, DESC, 0, 2, 3, List.of(Map.of("id", 2L), Map.of("id", 3L)));
      assertPage(true, 10, List.of(ID), DURATION, DESC, 1, 2, 3, List.of(Map.of("id", 1L)));
   }

   @Test
   void invalidPagingAndDuplicateColumnsAreRejected()
   {
      assertThrows(IllegalArgumentException.class, () -> new VideoPageRequest(-1, 10, TITLE, ASC));
      assertThrows(IllegalArgumentException.class, () -> new VideoPageRequest(0, 101, TITLE, ASC));
      assertThrows(IllegalArgumentException.class, () -> new VideoPageRequest(Integer.MAX_VALUE, 2, TITLE, ASC));
      assertThrows(IllegalArgumentException.class, () -> service.search(null, null, List.of(TITLE, TITLE),
            TITLE, Sort.Direction.ASC, 0, 2));
   }

   @Test
   void specificationAndPageRequestAreEnoughForFullEntities()
   {
      seedCatalog();
      var videos = spring.getBean(VideoRepository.class);
      var spec = VideoSpecifications.matching(true, 12);
      var order = Sort.by(Sort.Direction.DESC, "duration").and(Sort.by("title", "id"));
      var request = PageRequest.of(0, 2, order);
      var page = videos.findAll(spec, request);
      assertEquals(3L, page.getTotalElements());
      assertEquals(2, page.getTotalPages());
      assertEquals(List.of(1L, 5L), page.getContent().stream().map(JpaVideo::getId).toList());
      assertEquals(List.of(2L), videos.findAll(spec, request.next()).getContent().stream()
            .map(JpaVideo::getId).toList());
   }

   interface TitleOnly { String getTitle(); }

   @Test
   void fluentInterfaceProjectionGivesTheRequestedView()
   {
      seedCatalog();
      Statements.selects.clear();
      var repo = spring.getBean(VideoRepository.class);
      var spec = VideoSpecifications.matching(true, 12);
      var order = Sort.by(Sort.Direction.DESC, "duration").and(Sort.by("title", "id"));
      var request = PageRequest.of(0, 2, order);
      var result = repo.findBy(spec, q -> q.as(TitleOnly.class).project("title").page(request));
      assertEquals(3L, result.getTotalElements());
      assertEquals(List.of("Domowa pizza", "Lemoniada"),
            result.getContent().stream().map(TitleOnly::getTitle).toList());
      // The public view can be narrower than the SQL selection. Recheck this example when upgrading Spring Data.
      Statements.assertSelection(List.of("id", "active", "description", "duration", "title", "version"));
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
