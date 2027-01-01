package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Access;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommand;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.values.Input;
import jakarta.validation.constraints.NotNull;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Access
final class ExampleEntityUpdateCommand extends AutonomousCommand<ExampleEntity>
{
   @NonNull
   private final ExampleEntityId id;
   @NonNull
   private final Input<@NotNull ExampleLabel> label;
   @NonNull
   private final Input<@NotNull ExampleMinutes> minutes;
   @NonNull
   private final Input<@NotNull Boolean> active;
   @NonNull
   private final Input<String> description;

   @Override
   protected ExampleEntity execute(AutonomousCommandContext context)
   {
      var query = ExampleEntityQuery.builder().withId(Input.of(id)).build();
      var entity = context.perform(query, ResultStrategy.single());
      entity.update(label, minutes, active, description);
      return entity;
   }
}
