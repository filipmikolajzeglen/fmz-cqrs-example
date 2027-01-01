package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Access;
import java.util.Collection;
import java.util.List;

import com.filipmikolajzeglen.cqrs.core.AutonomousQuery;
import com.filipmikolajzeglen.cqrs.core.AutonomousQueryContext;
import com.filipmikolajzeglen.cqrs.core.Order;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseQuery;
import com.filipmikolajzeglen.cqrs.persistence.database.PropertyBuilder.Getter;
import com.filipmikolajzeglen.values.Input;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.NonNull;

@Builder(setterPrefix = "with")
@Access
public final class ExampleEntityQuery extends AutonomousQuery<ExampleEntity>
{
   @NonNull
   @Builder.Default
   private final Input<@NotNull ExampleEntityId> id = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<Boolean> active = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<ExampleMinutes> minutes = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<Collection<Getter<ExampleEntity, ?>>> columns = Input.omitted();

   private ExampleEntityQuery(@NonNull Input<ExampleEntityId> id, @NonNull Input<Boolean> active,
         @NonNull Input<ExampleMinutes> minutes,
         @NonNull Input<Collection<Getter<ExampleEntity, ?>>> columns)
   {
      this.id = id;
      this.active = active;
      this.minutes = minutes;
      this.columns = columns.map(List::copyOf);
   }

   @Override
   protected <R> R perform(AutonomousQueryContext context, ResultStrategy<ExampleEntity, R> resultStrategy)
   {
      var query = DatabaseQuery.builder(ExampleEntity.class)
            .optionally().columns(columns)
            .property(ExampleEntity::getId).optionally().equalTo(id.map(ExampleEntityId::value))
            .property(ExampleEntity::getMinutes).optionally().equalTo(minutes)
            .property(ExampleEntity::getActive).optionally().equalTo(active)
            .orderBy(ExampleEntity::getLabel, Order.Direction.ASC)
            .build();

      return context.perform(query, resultStrategy);
   }
}
