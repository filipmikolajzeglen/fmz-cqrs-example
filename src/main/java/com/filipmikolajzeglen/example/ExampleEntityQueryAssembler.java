package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.cqrs.QueryAssembler;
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
            .withColumns(dto.getColumns().stream().map(column -> column.getter).toList())
            .build();
   }
}
