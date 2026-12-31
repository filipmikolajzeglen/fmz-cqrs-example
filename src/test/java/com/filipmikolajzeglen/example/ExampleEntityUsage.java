package com.filipmikolajzeglen.example;

import java.util.List;

import com.filipmikolajzeglen.cqrs.core.CursorResult;
import com.filipmikolajzeglen.cqrs.core.Dispatcher;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.values.Input;

import static com.filipmikolajzeglen.example.ExampleEntityColumn.LABEL;
import static com.filipmikolajzeglen.example.ExampleEntityColumn.MINUTES;

record ExampleEntityUsage(Dispatcher dispatcher)
{
   List<ExampleEntity> activeEntities()
   {
      var query = ExampleEntityQuery.builder()
            .withActive(Input.of(true))
            .withColumns(Input.of(List.of(ExampleEntity::getLabel, ExampleEntity::getMinutes)))
            .build();

      return dispatcher.perform(query, ResultStrategy.all());
   }

   List<ExampleEntityDTO> activeDTOs()
   {
      var query = ExampleEntityQueryDTO.builder()
            .withActive(Input.of(true))
            .withColumns(Input.of(List.of(LABEL, MINUTES)))
            .build();

      return dispatcher.perform(query, ResultStrategy.all());
   }

   CursorResult<ExampleEntityDTO> activeLabels(int limit, String after)
   {
      var query = ExampleEntityQueryDTO.builder()
            .withActive(Input.of(true))
            .withColumns(Input.of(List.of(LABEL)))
            .build();

      var strategy = after == null ? ResultStrategy.<ExampleEntityDTO>cursor(limit)
            : ResultStrategy.<ExampleEntityDTO>cursor(limit, after);
      return dispatcher.perform(query, strategy.orderedByDesc("minutes"));
   }

   ExampleEntityDTO createAndUpdate()
   {
      var created = dispatcher.execute(ExampleEntityCreateCommandDTO.builder()
            .withLabel("A").withMinutes(new ExampleMinutes(15)).build());
      dispatcher.execute(ExampleEntityUpdateCommandDTO.builder()
            .withId(created.getId())
            .withLabel(Input.of("B"))
            .withMinutes(Input.of(new ExampleMinutes(30)))
            .withActive(Input.of(false))
            .build());

      var query = ExampleEntityQueryDTO.builder().withId(Input.of(created.getId())).build();
      return dispatcher.perform(query, ResultStrategy.single());
   }
}
