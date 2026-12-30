package com.filipmikolajzeglen.example;

import java.util.List;

import com.filipmikolajzeglen.cqrs.core.Query;
import com.filipmikolajzeglen.values.Input;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.jackson.Jacksonized;

@Getter
@Jacksonized
@Builder(setterPrefix = "with")
public final class ExampleEntityQueryDTO extends Query<ExampleEntityDTO>
{
   @NonNull
   @Builder.Default
   private final Input<Long> id = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<Boolean> active = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<List<ExampleEntityColumn>> columns = Input.omitted();

   private ExampleEntityQueryDTO(@NonNull Input<Long> id, @NonNull Input<Boolean> active,
         @NonNull Input<List<ExampleEntityColumn>> columns)
   {
      this.id = id;
      this.active = active;
      this.columns = columns.map(List::copyOf);
   }
}
