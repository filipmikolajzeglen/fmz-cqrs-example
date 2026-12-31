package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.cqrs.CommandAssembler;
import org.springframework.stereotype.Component;

@Component
record ExampleEntityCreateCommandAssembler(ExampleEntityDTOAssembler resultAssembler)
      implements CommandAssembler<ExampleEntityCreateCommandDTO, ExampleEntity, ExampleEntityDTO>
{
   @Override
   public ExampleEntityCreateCommand assemble(ExampleEntityCreateCommandDTO dto)
   {
      return new ExampleEntityCreateCommand(new ExampleLabel(dto.getLabel()), dto.getMinutes(), dto.getActive());
   }
}
