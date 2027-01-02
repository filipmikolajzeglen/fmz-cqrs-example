package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.ExecutionPolicy;
import com.filipmikolajzeglen.cqrs.core.MdcContext;
import com.filipmikolajzeglen.cqrs.core.event.EventSubscription;
import com.filipmikolajzeglen.cqrs.persistence.inbox.InboxContext;
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxContext;
import com.filipmikolajzeglen.cqrs.spring.EnableCqrs;
import com.filipmikolajzeglen.values.ScalarCodec;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@PropertySource("classpath:fmz-example.properties")
@ComponentScan
@EnableCqrs
public class VideoConfiguration
{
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

   @Bean
   OutboxContext outboxContext()
   {
      return OutboxContext.of(VideoContext.CORRELATION_ID).withCausationId();
   }

   @Bean
   InboxContext inboxContext()
   {
      return InboxContext.of(VideoContext.CORRELATION_ID, InboxContext.CAUSATION_ID);
   }

   @Bean
   EventSubscription<VideoCreatedEvent> videoCreatedSubscription()
   {
      return EventSubscription.of(VideoEventSubscriber.SUBSCRIBER, VideoCreatedEvent.class,
            event -> new VideoLogCreationCommand(event.id()));
   }

   @Bean
   ScalarCodec<VideoId, Long> videoIdCodec()
   {
      return ScalarCodec.of(VideoId.class, Long.class, VideoId::value, VideoId::new);
   }

   @Bean
   ScalarCodec<VideoDuration, Integer> videoDurationCodec()
   {
      return ScalarCodec.of(VideoDuration.class, Integer.class, VideoDuration::value, VideoDuration::new);
   }
}
