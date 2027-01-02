package com.filipmikolajzeglen.example;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxSender;
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxSettings;
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxWorker;
import com.filipmikolajzeglen.example.grpc.*;
import com.filipmikolajzeglen.security.*;
import com.google.protobuf.Empty;
import io.grpc.*;
import io.grpc.stub.MetadataUtils;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class NetworkAuthorizationTest
{
   private static final String CREATE = "{\"title\":\"Domowa pizza\",\"duration\":12}";
   private static final Metadata.Key<String> CLIENT = Metadata.Key.of("x-client-id", Metadata.ASCII_STRING_MARSHALLER);
   private static final Metadata.Key<String> AUTH = Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
   private static final List<String> CLIENTS = List.of("partner-a", "partner-b", "reader", "editor");
   private final PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:16-alpine");
   private final Map<String,String> tokens = new ConcurrentHashMap<>();
   private final HttpClient http = HttpClient.newHttpClient();
   private final ObjectMapper json = new ObjectMapper();
   private ServletWebServerApplicationContext app;
   private JdbcTemplate jdbc;
   private ManagedChannel channel;
   private String base;
   private long id;
   private Path clients;
   private volatile boolean editorOffline;

   @BeforeAll
   void start(@TempDir Path temp) throws Exception
   {
      clients = Files.copy(Path.of("clients.yml"), temp.resolve("clients.yml"));
      CLIENTS.forEach(client -> tokens.put(client, SecretSource.generateToken()));
      SecretSource secrets = ref -> new SecretSource.Secret(
            editorOffline && ref.endsWith("/editor#token") ? null : tokens.get(ref.substring(ref.lastIndexOf('/') + 1, ref.indexOf('#'))), Instant.MAX);
      db.start();
      app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(VideoConfiguration.class)
            .profiles("client-api")
            .initializers(ctx -> ctx.getBeanFactory().registerSingleton("networkSecrets", secrets))
            .run("--server.port=0", "--fmz.grpc.port=0", "--fmz.cqrs.outbox.enabled=false",
                  "--spring.datasource.url=" + db.getJdbcUrl(), "--spring.datasource.username=" + db.getUsername(),
                  "--spring.datasource.password=" + db.getPassword(), "--spring.jpa.hibernate.ddl-auto=create-drop",
                  "--fmz.security.clients=" + clients);
      jdbc = app.getBean(JdbcTemplate.class);
      base = "http://127.0.0.1:" + app.getWebServer().getPort() + "/videos";
      channel = ManagedChannelBuilder.forAddress("127.0.0.1", app.getBean(VideoGrpcServer.class).port())
            .usePlaintext().build();
   }

   @BeforeEach
   void seed() throws Exception
   {
      jdbc.execute("truncate video, fmz_outbox, fmz_inbox, video_creation_log");
      var result = request("partner-a", "POST", "", CREATE);
      assertEquals(201, result.statusCode(), result.body());
      id = json.readTree(result.body()).required("id").asLong();
      assertTrue(id > 0);
   }

   @Test
   void authorizedCreateReachesTheHistorySubscriberAfterCommit()
   {
      // The fixture created the video through partner-a's POST /videos. Drive delivery explicitly
      // so the test can check the committed HTTP result before the first delivery attempt.
      assertEquals(1, count("video"));
      assertEquals(1, count("fmz_outbox"));
      assertEquals(0, count("fmz_inbox"));
      assertEquals(0, count("video_creation_log"));
      String message = jdbc.queryForObject("""
            select id from fmz_outbox
            where topic = 'video.created.v1' and payload = ? and sent_at is null
            """, String.class, Long.toString(id));

      try (var worker = new OutboxWorker(app.getBean(EntityManagerFactory.class),
            app.getBean(OutboxSender.class), OutboxSettings.DEFAULT))
      {
         assertEquals(1, worker.dispatchPending());
         assertEquals(0, worker.dispatchPending());
      }

      assertEquals(1, count("fmz_inbox"));
      assertEquals(1, count("video_creation_log"));
      assertEquals(id, jdbc.queryForObject("""
            select log.video_id from video_creation_log log
            join fmz_inbox inbox on inbox.message_id = cast(log.message_id as varchar)
            join fmz_outbox outbox on outbox.id = inbox.message_id
            where inbox.subscriber_id = ? and outbox.id = ? and outbox.sent_at is not null
            """, Long.class, VideoEventSubscriber.SUBSCRIBER, message));
   }

   @AfterAll
   void stop() throws Exception
   {
      if (channel != null) channel.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
      http.close();
      if (app != null) app.close();
      db.stop();
   }

   private String bearer(String name) { return "Bearer " + tokens.get(name); }

   private HttpRequest.Builder headers(String client, String suffix)
   {
      return HttpRequest.newBuilder(URI.create(base + suffix)).timeout(Duration.ofSeconds(10))
            .header("X-Client-Id", client).header("Authorization", bearer(client));
   }

   private HttpResponse<String> send(HttpRequest.Builder request) throws Exception
   {
      return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
   }

   private HttpResponse<String> request(String client, String verb, String suffix, String body) throws Exception
   {
      var builder = headers(client, suffix).header("Content-Type", "application/json");
      return send(builder.method(verb, body == null ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(body)));
   }

   private VideosGrpc.VideosBlockingStub stub(Metadata headers)
   {
      return VideosGrpc.newBlockingStub(channel)
            .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers)).withDeadlineAfter(10, TimeUnit.SECONDS);
   }

   private VideosGrpc.VideosBlockingStub rpc(String client)
   {
      var metadata = new Metadata();
      metadata.put(CLIENT, client);
      metadata.put(AUTH, bearer(client));
      return stub(metadata);
   }

   private long count(String table)
   {
      return jdbc.queryForObject("select count(*) from " + table, Long.class);
   }

   @Test
   void restAndGrpcPageByDurationEvenWhenOnlyTitlesAreVisible() throws Exception
   {
      for (var body : List.of("""
            {"title":"Apetyt","duration":5}
            """, """
            {"title":"Próba","duration":3,"active":{"value":false}}
            """, """
            {"title":"Chleb","duration":25}
            """, """
            {"title":"Lemoniada","duration":8}
            """))
      {
         assertEquals(201, request("partner-a", "POST", "", body).statusCode(), body);
      }
      String path = "?active=true&maxDuration=12&columns=TITLE";
      String paging = "&size=2&sort=DURATION&direction=DESC&page=";
      var query = FindRequest.newBuilder().setActive(true).setMaxDuration(12).addColumns(Column.TITLE);
      var options = PageOptions.newBuilder().setSort(Column.DURATION).setDirection(SortDirection.DESC).setSize(2);
      var pages = List.of(List.of("Domowa pizza", "Lemoniada"), List.of("Apetyt"), List.<String>of());
      for (int i = 0; i < pages.size(); i++)
      {
         var response = request("reader", "GET", path + paging + i, null);
         assertEquals(200, response.statusCode(), response.body());
         assertEquals("3", response.headers().firstValue("X-Total-Elements").orElseThrow());
         assertEquals("2", response.headers().firstValue("X-Total-Pages").orElseThrow());
         assertEquals(json.valueToTree(pages.get(i).stream().map(t -> Map.of("title", t)).toList()),
               json.readTree(response.body()));
         var result = rpc("partner-b").find(query.setPaging(options.setPage(i)).build());
         assertEquals(3, result.getTotalElements());
         assertEquals(2, result.getTotalPages());
         assertEquals(pages.get(i).stream().map(t -> VideoMessage.newBuilder().setTitle(t).build()).toList(),
               result.getVideosList());
      }
      assertEquals(403, request("partner-a", "GET", path + paging + 0, null).statusCode());
      denied(Status.Code.PERMISSION_DENIED, () -> rpc("reader").find(query.build()));
      var all = request("reader", "GET", path, null);
      assertTrue(all.headers().firstValue("X-Total-Elements").isEmpty());
      assertEquals(3, json.readTree(all.body()).size());
      var unpaged = rpc("partner-b").find(query.clearPaging().build());
      assertFalse(unpaged.hasTotalElements());
      assertFalse(unpaged.hasTotalPages());
      assertEquals(3, unpaged.getVideosCount());
   }

   @Test
   void pagingUsesDefaultsAndRejectsInvalidLimitsOrKeys() throws Exception
   {
      var rest = request("reader", "GET", "?sort=TITLE", null);
      assertEquals("1", rest.headers().firstValue("X-Total-Pages").orElseThrow());
      assertEquals(1, rpc("partner-b").find(FindRequest.newBuilder()
            .setPaging(PageOptions.getDefaultInstance()).build()).getTotalPages());
      for (String invalid : List.of("maxDuration=0", "size=0", "size=101", "page=-1",
            "sort=VERSION", "direction=DOWN"))
      {
         assertEquals(400, request("reader", "GET", "?" + invalid, null).statusCode(), invalid);
      }
      for (var invalid : List.of(PageOptions.newBuilder().setSize(0), PageOptions.newBuilder().setSize(101),
            PageOptions.newBuilder().setPage(-1), PageOptions.newBuilder().setSort(Column.COLUMN_UNSPECIFIED),
            PageOptions.newBuilder().setDirectionValue(99)))
      {
         denied(Status.Code.INVALID_ARGUMENT, () -> rpc("partner-b").find(
               FindRequest.newBuilder().setPaging(invalid).build()));
      }
      denied(Status.Code.INVALID_ARGUMENT, () -> rpc("partner-b").find(
            FindRequest.newBuilder().setMaxDuration(0).build()));
   }

   private static Stream<Arguments> matrix()
   {
      return CLIENTS.stream().flatMap(client -> Stream.of("REST", "gRPC").flatMap(transport ->
            Stream.of("Create", "Find", "Update").map(method -> Arguments.of(client, transport, method))));
   }

   @ParameterizedTest(name = "{0} / {1} / {2}")
   @MethodSource("matrix")
   void authorizeRealRequests(String client, String transport, String method) throws Exception
   {
      boolean rest = transport.equals("REST");
      boolean allowed = switch (client)
      {
         case "partner-a" -> rest && method.equals("Create");
         case "partner-b" -> !rest && !method.equals("Create");
         case "editor" -> !method.equals("Create");
         case "reader" -> rest && method.equals("Find");
         default -> false;
      };
      if (rest)
      {
         var response = switch (method)
         {
            case "Create" -> request(client, "POST", "", CREATE);
            case "Find" -> request(client, "GET", "?active=true", null);
            default -> request(client, "PATCH", "/" + id, "{\"title\":{\"value\":\"Edited\"}}");
         };
         assertEquals(allowed ? method.equals("Create") ? 201 : 200 : 403, response.statusCode(), response.body());
         if (!allowed) assertTrue(response.body().isEmpty());
      }
      else
      {
         var endpoint = rpc(client);
         Runnable call = () -> {
            switch (method)
            {
               case "Create" -> endpoint.create(CreateRequest.newBuilder().setTitle("New").setDuration(15).build());
               case "Find" -> assertEquals(1, endpoint.find(FindRequest.getDefaultInstance()).getVideosCount());
               case "Update" -> endpoint.update(UpdateRequest.newBuilder().setId(id).setTitle("Edited").build());
               default -> fail();
            }
         };
         if (allowed) call.run();
         else denied(Status.Code.PERMISSION_DENIED, call);
      }
      long writes = allowed && method.equals("Create") ? 2 : 1;
      assertEquals(writes, count("video"));
      assertEquals(writes, count("fmz_outbox"));
      assertEquals(allowed && method.equals("Update") ? "Edited" : "Domowa pizza",
            jdbc.queryForObject("select title from video where id=?", String.class, id));
   }

   private void denied(Status.Code code, Runnable call)
   {
      assertEquals(code, assertThrows(StatusRuntimeException.class, call::run).getStatus().getCode());
   }

   @Test
   void missingMismatchedAndRepeatedCredentials() throws Exception
   {
      var response = send(HttpRequest.newBuilder(URI.create(base)));
      assertEquals(401, response.statusCode());
      assertEquals("Bearer", response.headers().firstValue("WWW-Authenticate").orElseThrow());
      assertEquals(401, send(headers("reader", "").setHeader("Authorization", bearer("editor"))).statusCode());
      assertEquals(401, send(headers("reader", "").header("X-Client-Id", "reader")).statusCode());
      assertEquals(401, send(headers("reader", "").header("Authorization", bearer("reader"))).statusCode());
      var metadata = new Metadata();
      denied(Status.Code.UNAUTHENTICATED, () -> stub(metadata).find(FindRequest.getDefaultInstance()));
      metadata.put(CLIENT, "editor");
      metadata.put(AUTH, bearer("partner-a"));
      denied(Status.Code.UNAUTHENTICATED, () -> stub(metadata).find(FindRequest.getDefaultInstance()));
      metadata.put(AUTH, bearer("editor"));
      denied(Status.Code.UNAUTHENTICATED, () -> stub(metadata).find(FindRequest.getDefaultInstance()));
      assertEquals(1, count("fmz_outbox"));
   }

   @Test
   void aGetGrantCannotBeReusedForAnImplicitHeadRoute() throws Exception
   {
      assertEquals(403, request("reader", "HEAD", "", null).statusCode());
   }

   @Test
   void projectionsPreservePresenceAndPatchSemanticsOnBothTransports() throws Exception
   {
      var grpc = rpc("partner-b");
      var first = grpc.find(FindRequest.newBuilder().setActive(true).addColumns(Column.TITLE).build()).getVideos(0);
      assertTrue(first.hasTitle());
      assertFalse(first.hasId());
      assertFalse(first.hasDuration());
      var projected = request("reader", "GET", "?columns=TITLE,DURATION&active=true", null);
      assertEquals(200, projected.statusCode());
      assertEquals(json.readTree("[{\"title\":\"Domowa pizza\",\"duration\":12}]"), json.readTree(projected.body()));
      assertEquals(200, request("editor", "PATCH", "/" + id, "{\"description\":{\"value\":\"Keep\"}}").statusCode());
      var update = UpdateRequest.newBuilder().setId(id).setActive(false);
      assertEquals("Keep", grpc.update(update.build()).getDescription());
      assertFalse(grpc.update(update.setClearDescription(Empty.getDefaultInstance()).build()).hasDescription());
      assertEquals(1, grpc.find(FindRequest.newBuilder().setActive(false).build()).getVideosCount());
      assertEquals(0, json.readTree(request("reader", "GET", "?active=true", null).body()).size());
      grpc.update(update.setDescription("Clear").build());
      assertEquals(200, request("editor", "PATCH", "/" + id, "{\"description\":{\"value\":null}}").statusCode());
      assertFalse(grpc.find(FindRequest.getDefaultInstance()).getVideos(0).hasDescription());
   }

   @Test
   void rejectedInputsDoNotWrite() throws Exception
   {
      assertEquals(400, request("editor", "PATCH", "/" + id, "{\"id\":99999,\"title\":{\"value\":\"Other\"}}").statusCode());
      assertEquals(400, request("partner-a", "POST", "", "{\"title\":\"\",\"duration\":12}").statusCode());
      assertEquals(400, request("editor", "PATCH", "/" + id, "{\"description\":null}").statusCode());
      assertEquals(400, request("reader", "GET", "?columns=INVALID", null).statusCode());
      assertEquals(404, request("editor", "PATCH", "/99999", "{\"title\":{\"value\":\"Other\"}}").statusCode());
      denied(Status.Code.INVALID_ARGUMENT, () -> rpc("editor").find(FindRequest.newBuilder().addColumnsValue(99).build()));
      denied(Status.Code.NOT_FOUND, () -> rpc("editor").update(UpdateRequest.newBuilder().setId(99999).build()));
      assertEquals(1, count("video"));
      assertEquals(1, count("fmz_outbox"));
   }

   @Test
   void liveReloadChangesGrpcAccessAndRevokesOldToken() throws Exception
   {
      var security = app.getBean(ClientSecurity.class);
      var original = Files.readString(clients);
      var old = rpc("partner-a");
      try
      {
         Files.writeString(clients, original.replace("rest: [\"POST /videos\"]",
               "grpc: [\"/video.v1.Videos/Create\"]"));
         assertTrue(security.refresh());
         assertEquals(403, request("partner-a", "POST", "", CREATE).statusCode());
         var create = CreateRequest.newBuilder().setTitle("Second").setDuration(10).build();
         assertTrue(old.create(create).getActive());
         tokens.put("partner-a", SecretSource.generateToken());
         assertTrue(security.refresh());
         denied(Status.Code.UNAUTHENTICATED, () -> old.create(create));
         assertFalse(rpc("partner-a").create(create.toBuilder().setActive(false).build()).getActive());
         assertEquals(3, count("fmz_outbox"));
         editorOffline = true;
         assertFalse(security.refresh());
         assertEquals(503, request("editor", "GET", "", null).statusCode());
         denied(Status.Code.UNAVAILABLE, () -> rpc("editor").find(FindRequest.getDefaultInstance()));
         assertEquals(200, request("reader", "GET", "", null).statusCode());
      }
      finally
      {
         editorOffline = false;
         Files.writeString(clients, original);
         assertTrue(security.refresh());
      }
   }
}
