package com.filipmikolajzeglen.example;

import java.util.List;
import java.util.UUID;

import com.filipmikolajzeglen.cqrs.core.CursorResult;
import com.filipmikolajzeglen.cqrs.core.Dispatcher;
import com.filipmikolajzeglen.cqrs.core.ExecutionContext;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.cqrs.persistence.inbox.InboxResult;
import com.filipmikolajzeglen.cqrs.persistence.kafka.KafkaInbox;
import com.filipmikolajzeglen.values.Input;
import org.apache.kafka.clients.consumer.ConsumerRecord;

import static com.filipmikolajzeglen.example.VideoColumn.TITLE;
import static com.filipmikolajzeglen.example.VideoColumn.DURATION;

record VideoUsage(Dispatcher dispatcher)
{
   List<Video> activeVideos()
   {
      var query = VideoQuery.builder()
            .withActive(Input.of(true))
            .withColumns(Input.of(List.of(Video::getTitle, Video::getDuration)))
            .build();

      return dispatcher.perform(query, ResultStrategy.all());
   }

   List<VideoDTO> activeDTOs()
   {
      var query = VideoQueryDTO.builder()
            .withActive(Input.of(true))
            .withColumns(Input.of(List.of(TITLE, DURATION)))
            .build();

      return dispatcher.perform(query, ResultStrategy.all());
   }

   CursorResult<VideoDTO> activeTitles(int limit, String token)
   {
      var query = VideoQueryDTO.builder()
            .withActive(Input.of(true))
            .withColumns(Input.of(List.of(TITLE)))
            .build();

      var strategy = token == null ? ResultStrategy.<VideoDTO>cursor(limit)
            : ResultStrategy.<VideoDTO>cursor(limit, token);
      return dispatcher.perform(query, strategy.orderedByDesc("duration"));
   }

   /** Acknowledge the record only after the receiving transaction commits. */
   InboxResult receiveFromKafka(ConsumerRecord<String, String> record)
   {
      return dispatcher.execute(KafkaInbox.receive(VideoEventSubscriber.SUBSCRIBER, record));
   }

   VideoDTO createWithCorrelation(UUID requestId)
   {
      var execution = ExecutionContext.empty().with(VideoContext.CORRELATION_ID, requestId);
      var command = VideoCreateCommandDTO.builder()
            .withTitle("Domowa pizza").withDuration(new VideoDuration(12)).build();
      return dispatcher.withContext(execution).execute(command);
   }

   VideoDTO createAndUpdate()
   {
      var created = dispatcher.execute(VideoCreateCommandDTO.builder()
            .withTitle("Domowa pizza").withDuration(new VideoDuration(12)).build());
      dispatcher.execute(VideoUpdateCommandDTO.builder()
            .withId(created.getId())
            .withTitle(Input.of("Domowa pizza na zakwasie"))
            .withDuration(Input.of(new VideoDuration(30)))
            .withActive(Input.of(false))
            .build());

      var query = VideoQueryDTO.builder().withId(Input.of(created.getId())).build();
      return dispatcher.perform(query, ResultStrategy.single());
   }
}
