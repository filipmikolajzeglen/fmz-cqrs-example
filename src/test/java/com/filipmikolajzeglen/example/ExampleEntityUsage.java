package com.filipmikolajzeglen.example;

import java.util.List;

import com.filipmikolajzeglen.cqrs.core.Dispatcher;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;

import static com.filipmikolajzeglen.example.ExampleEntityColumn.LABEL;
import static com.filipmikolajzeglen.example.ExampleEntityColumn.MINUTES;

record ExampleEntityUsage(Dispatcher dispatcher)
{
   List<ExampleEntity> activeEntities()
   {
      var query = ExampleEntityQuery.builder()
            .withActive(true)
            .withColumns(List.of(ExampleEntity::getLabel, ExampleEntity::getMinutes))
            .build();

      return dispatcher.perform(query, ResultStrategy.all());
   }

   List<ExampleEntityDTO> activeDTOs()
   {
      var query = ExampleEntityQueryDTO.builder()
            .withActive(true)
            .withColumns(List.of(LABEL, MINUTES))
            .build();

      return dispatcher.perform(query, ResultStrategy.all());
   }

   ExampleEntityDTO createAndUpdate()
   {
      var created = dispatcher.execute(new ExampleEntityCreateCommandDTO("A", 15, true));
      dispatcher.execute(new ExampleEntityUpdateCommandDTO(created.getId(), "B", 30, false));

      var query = ExampleEntityQueryDTO.builder().withId(created.getId()).build();
      return dispatcher.perform(query, ResultStrategy.single());
   }
}
