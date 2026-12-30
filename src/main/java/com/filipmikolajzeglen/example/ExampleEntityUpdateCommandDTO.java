package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.values.Input;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.jackson.Jacksonized;

@Getter
@Jacksonized
@Builder(setterPrefix = "with")
public final class ExampleEntityUpdateCommandDTO extends Command<ExampleEntityDTO>
{
   @NonNull
   private final Long id;
   @NonNull
   @Builder.Default
   private final Input<String> label = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<Integer> minutes = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<Boolean> active = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<String> description = Input.omitted();
}
