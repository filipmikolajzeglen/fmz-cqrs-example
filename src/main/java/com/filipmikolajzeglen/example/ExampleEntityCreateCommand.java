package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommand;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import com.filipmikolajzeglen.values.Choice;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class ExampleEntityCreateCommand extends AutonomousCommand<ExampleEntity>
{
   private final String label;
   private final int minutes;
   @NonNull
   private final Choice<Boolean> active;

   @Override
   protected ExampleEntity execute(AutonomousCommandContext context)
   {
      var entity = new ExampleEntity(label, minutes, active.orDefaultNotNull(true));
      return context.execute(DatabaseCommand.create(entity));
   }
}
