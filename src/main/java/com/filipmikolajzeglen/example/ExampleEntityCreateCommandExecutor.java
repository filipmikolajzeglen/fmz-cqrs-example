package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.DelegatingCommandExecutor;
import com.filipmikolajzeglen.cqrs.core.ExecutionContextProvider;
import com.filipmikolajzeglen.cqrs.core.event.EventPublishCommand;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import static com.filipmikolajzeglen.example.ExampleEntityContext.CORRELATION_ID;

@Component
record ExampleEntityCreateCommandExecutor(ExecutionContextProvider contexts, ApplicationEventPublisher events)
      implements DelegatingCommandExecutor<ExampleEntityCreateCommand, ExampleEntity>
{
   @Override
   public ExampleEntity execute(AutonomousCommandContext context, ExampleEntityCreateCommand command)
   {
      var entity = context.execute(DatabaseCommand.create(command.newEntity()));
      var id = new ExampleEntityId(entity.getId());
      context.execute(EventPublishCommand.of(new ExampleEntityCreatedEvent(id)));
      if (context.find(CORRELATION_ID).isPresent())
      {
         context.afterCommit(() -> events.publishEvent(
               new ExampleEntityCreationReceipt(id, contexts.current().require(CORRELATION_ID))));
      }
      return entity;
   }
}
