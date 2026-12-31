package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Dispatcher;
import com.filipmikolajzeglen.cqrs.persistence.event.EventReceiveCommand;
import com.filipmikolajzeglen.cqrs.persistence.outbox.OutboxMessage;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
record ExampleEntityEventSubscriber(Dispatcher dispatcher)
{
   static final String SUBSCRIBER = "example-creation-log";

   @EventListener
   @Order(Ordered.HIGHEST_PRECEDENCE)
   public void receive(OutboxMessage message)
   {
      dispatcher.execute(EventReceiveCommand.of(SUBSCRIBER, message));
   }
}
