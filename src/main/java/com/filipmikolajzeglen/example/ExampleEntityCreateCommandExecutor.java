package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.DelegatingCommandExecutor;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
record ExampleEntityCreateCommandExecutor(ApplicationEventPublisher events)
      implements DelegatingCommandExecutor<ExampleEntityCreateCommand, ExampleEntity>
{
   @Override
   public ExampleEntity execute(AutonomousCommandContext context, ExampleEntityCreateCommand command)
   {
      var entity = context.execute(DatabaseCommand.create(command.newEntity()));
      var event = new ExampleEntityCreatedEvent(new ExampleEntityId(entity.getId()));
      context.afterCommit(() -> events.publishEvent(event));
      return entity;
   }
}
