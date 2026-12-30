package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.cqrs.CommandAssembler;
import org.springframework.stereotype.Component;

@Component
record ExampleEntityUpdateCommandAssembler(ExampleEntityDTOAssembler resultAssembler)
      implements CommandAssembler<ExampleEntityUpdateCommandDTO, ExampleEntity, ExampleEntityDTO>
{
   @Override
   public ExampleEntityUpdateCommand assemble(ExampleEntityUpdateCommandDTO dto)
   {
      return new ExampleEntityUpdateCommand(
            dto.getId(), dto.getLabel(), dto.getMinutes(), dto.getActive(), dto.getDescription());
   }
}
