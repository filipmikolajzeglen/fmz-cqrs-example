package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.values.Choice;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.jackson.Jacksonized;

@Getter
@Jacksonized
@Builder(setterPrefix = "with")
public final class ExampleEntityCreateCommandDTO extends Command<ExampleEntityDTO>
{
   @NonNull
   private final String label;
   private final int minutes;
   @NonNull
   @Builder.Default
   private final Choice<Boolean> active = Choice.useDefault();
}
