package com.filipmikolajzeglen.example;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.filipmikolajzeglen.cqrs.core.AutonomousQuery;
import com.filipmikolajzeglen.cqrs.core.AutonomousQueryContext;
import com.filipmikolajzeglen.cqrs.core.Order;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseQuery;
import com.filipmikolajzeglen.cqrs.persistence.database.PropertyBuilder.Getter;
import lombok.Builder;

public final class ExampleEntityQuery extends AutonomousQuery<ExampleEntity>
{
   private final Optional<Long> id;
   private final Optional<Boolean> active;
   private final Optional<Collection<Getter<ExampleEntity, ?>>> columns;

   @Builder(setterPrefix = "with")
   private ExampleEntityQuery(Long id, Boolean active, Collection<? extends Getter<ExampleEntity, ?>> columns)
   {
      this.id = Optional.ofNullable(id);
      this.active = Optional.ofNullable(active);
      this.columns = Optional.ofNullable(columns).map(List::copyOf);
   }

   @Override
   protected <R> R perform(AutonomousQueryContext context, ResultStrategy<ExampleEntity, R> resultStrategy)
   {
      var query = DatabaseQuery.builder(ExampleEntity.class)
            .optionally().columns(columns)
            .property(ExampleEntity::getId).optionally().equalTo(id)
            .property(ExampleEntity::getActive).optionally().equalTo(active)
            .orderBy(ExampleEntity::getLabel, Order.Direction.ASC)
            .build();

      return context.perform(query, resultStrategy);
   }
}
