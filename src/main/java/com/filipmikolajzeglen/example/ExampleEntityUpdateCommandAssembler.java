package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.Assembler;
import com.filipmikolajzeglen.assemblers.cqrs.CommandAssembler;
import org.springframework.stereotype.Component;

@Component
record ExampleEntityUpdateCommandAssembler(ExampleEntityDTOAssembler resultAssembler)
      implements CommandAssembler<ExampleEntityUpdateCommandDTO, ExampleEntity, ExampleEntityDTO>
{
   private static final Assembler<String, ExampleLabel> LABEL = Assembler.of(ExampleLabel::new);

   @Override
   public ExampleEntityUpdateCommand assemble(ExampleEntityUpdateCommandDTO dto)
   {
      return new ExampleEntityUpdateCommand(
            dto.getId(), LABEL.input(dto.getLabel()), dto.getMinutes(), dto.getActive(), dto.getDescription());
   }
}
