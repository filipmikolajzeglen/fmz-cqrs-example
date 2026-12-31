package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxMessage;
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxSender;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Synchronous local transport. Any failure, including a lost acknowledgement, reaches the worker. */
@Component
record ExampleEntityOutboxSender(ApplicationEventPublisher events) implements OutboxSender
{
   @Override
   public void send(OutboxMessage message)
   {
      events.publishEvent(message);
   }
}
