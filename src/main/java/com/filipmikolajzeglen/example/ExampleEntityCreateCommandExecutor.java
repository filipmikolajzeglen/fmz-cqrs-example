package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.DelegatingCommandExecutor;
import com.filipmikolajzeglen.cqrs.core.event.EventPublishCommand;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import org.springframework.stereotype.Component;

@Component
final class ExampleEntityCreateCommandExecutor
      implements DelegatingCommandExecutor<ExampleEntityCreateCommand, ExampleEntity>
{
   @Override
   public ExampleEntity execute(AutonomousCommandContext context, ExampleEntityCreateCommand command)
   {
      var entity = context.execute(DatabaseCommand.create(command.newEntity()));
      context.execute(EventPublishCommand.of(new ExampleEntityCreatedEvent(new ExampleEntityId(entity.getId()))));
      return entity;
   }
}
