package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommand;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
final class ExampleEntityUpdateCommand extends AutonomousCommand<ExampleEntity>
{
   private final long id;
   private final String label;
   private final int minutes;
   private final boolean active;

   @Override
   protected ExampleEntity execute(AutonomousCommandContext context)
   {
      var query = ExampleEntityQuery.builder().withId(id).build();
      var entity = context.perform(query, ResultStrategy.single());
      entity.update(label, minutes, active);
      return entity;
   }
}
