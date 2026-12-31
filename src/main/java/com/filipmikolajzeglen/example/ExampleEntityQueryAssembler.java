package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.cqrs.QueryAssembler;
import com.filipmikolajzeglen.cqrs.persistence.database.PropertyBuilder.Getter;
import org.springframework.stereotype.Component;

@Component
record ExampleEntityQueryAssembler(ExampleEntityDTOAssembler resultAssembler)
      implements QueryAssembler<ExampleEntityQueryDTO, ExampleEntity, ExampleEntityDTO>
{
   @Override
   public ExampleEntityQuery assemble(ExampleEntityQueryDTO dto)
   {
      return ExampleEntityQuery.builder()
            .withId(dto.getId())
            .withActive(dto.getActive())
            .withMinutes(dto.getMinutes())
            .withColumns(dto.getColumns().map(columns -> columns.stream()
                  .<Getter<ExampleEntity, ?>>map(column -> column.getter).toList()))
            .build();
   }
}
