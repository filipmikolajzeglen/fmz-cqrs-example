package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.DelegatingCommandExecutor;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import com.filipmikolajzeglen.cqrs.persistence.outbox.EnqueueMessageCommand;
import org.springframework.stereotype.Component;

@Component
final class ExampleEntityCreateCommandExecutor
      implements DelegatingCommandExecutor<ExampleEntityCreateCommand, ExampleEntity>
{
   @Override
   public ExampleEntity execute(AutonomousCommandContext context, ExampleEntityCreateCommand command)
   {
      var entity = context.execute(DatabaseCommand.create(command.newEntity()));
      context.execute(EnqueueMessageCommand.of(ExampleEntityCreatedEvent.TOPIC, entity.getId().toString()));
      return entity;
   }
}
