package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxMessage;
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxSender;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** This example uses synchronous local listeners as the transport. Let failures reach the worker. */
@Component
record ExampleEntityOutboxSender(ApplicationEventPublisher events) implements OutboxSender
{
   @Override
   public void send(OutboxMessage message)
   {
      if (!ExampleEntityCreatedEvent.TOPIC.equals(message.topic()))
      {
         throw new IllegalArgumentException("Unsupported outbox topic");
      }
      var id = new ExampleEntityId(Long.parseLong(message.payload()));
      events.publishEvent(new ExampleEntityCreatedEvent(message.id(), id));
   }
}
