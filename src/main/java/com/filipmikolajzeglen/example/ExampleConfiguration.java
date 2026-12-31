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
public class ExampleConfiguration
{
   @Bean
   MdcContext mdcContext()
   {
      return MdcContext.of(ExampleEntityContext.CORRELATION_ID, InboxContext.CAUSATION_ID)
            .with(InboxContext.MESSAGE_ID, "messageId")
            .with(InboxContext.SUBSCRIBER_ID, "subscriberId");
   }

   @Bean
   ExecutionPolicy creationLogPolicy()
   {
      return ExecutionPolicy.forOperation(ExampleEntityLogCreationCommand.class, (context, command) -> {
         if (context.find(InboxContext.MESSAGE_ID).isEmpty()
               || !ExampleEntityEventSubscriber.SUBSCRIBER.equals(context.find(InboxContext.SUBSCRIBER_ID).orElse(null)))
         {
            throw new IllegalStateException("The creation log requires Inbox subscriber "
                  + ExampleEntityEventSubscriber.SUBSCRIBER);
         }
      });
   }

   @Bean
   OutboxContext outboxContext()
   {
      return OutboxContext.of(ExampleEntityContext.CORRELATION_ID).withCausationId();
   }

   @Bean
   InboxContext inboxContext()
   {
      return InboxContext.of(ExampleEntityContext.CORRELATION_ID, InboxContext.CAUSATION_ID);
   }

   @Bean
   EventSubscription<ExampleEntityCreatedEvent> exampleEntityCreatedSubscription()
   {
      return EventSubscription.of(ExampleEntityEventSubscriber.SUBSCRIBER, ExampleEntityCreatedEvent.class,
            event -> new ExampleEntityLogCreationCommand(event.id()));
   }

   @Bean
   ScalarCodec<ExampleEntityId, Long> exampleIdCodec()
   {
      return ScalarCodec.of(ExampleEntityId.class, Long.class, ExampleEntityId::value, ExampleEntityId::new);
   }

   @Bean
   ScalarCodec<ExampleMinutes, Integer> exampleMinutesCodec()
   {
      return ScalarCodec.of(ExampleMinutes.class, Integer.class, ExampleMinutes::value, ExampleMinutes::new);
   }
}
