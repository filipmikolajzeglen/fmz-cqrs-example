package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommand;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class ExampleEntityCreateCommand extends AutonomousCommand<ExampleEntity>
{
   private final String label;
   private final int minutes;
   private final boolean active;

   @Override
   protected ExampleEntity execute(AutonomousCommandContext context)
   {
      var entity = new ExampleEntity(label, minutes, active);
      return context.execute(DatabaseCommand.create(entity));
   }
}
