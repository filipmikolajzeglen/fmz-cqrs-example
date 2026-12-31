package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommand;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import com.filipmikolajzeglen.values.Choice;
import jakarta.validation.constraints.NotNull;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class ExampleEntityCreateCommand extends AutonomousCommand<ExampleEntity>
{
   @NonNull
   private final ExampleLabel label;
   @NonNull
   private final ExampleMinutes minutes;
   @NonNull
   private final Choice<@NotNull Boolean> active;

   @Override
   protected ExampleEntity execute(AutonomousCommandContext context)
   {
      var entity = new ExampleEntity(label, minutes, active.orDefaultNotNull(true));
      return context.execute(DatabaseCommand.create(entity));
   }
}
