package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommand;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.values.Input;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class ExampleEntityUpdateCommand extends AutonomousCommand<ExampleEntity>
{
   private final long id;
   @NonNull
   private final Input<String> label;
   @NonNull
   private final Input<Integer> minutes;
   @NonNull
   private final Input<Boolean> active;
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
