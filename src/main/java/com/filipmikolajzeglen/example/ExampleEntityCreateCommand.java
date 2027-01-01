package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Access;
import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.values.Choice;
import jakarta.validation.constraints.NotNull;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Access
final class ExampleEntityCreateCommand extends Command<ExampleEntity>
{
   @NonNull
   private final ExampleLabel label;
   @NonNull
   private final ExampleMinutes minutes;
   @NonNull
   private final Choice<@NotNull Boolean> active;

   ExampleEntity newEntity()
   {
      return new ExampleEntity(label, minutes, active.orDefaultNotNull(true));
   }
}
