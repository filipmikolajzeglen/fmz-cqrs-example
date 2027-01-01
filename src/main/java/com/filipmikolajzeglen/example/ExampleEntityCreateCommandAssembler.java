package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.cqrs.CommandAssembler;
import com.filipmikolajzeglen.assemblers.cqrs.ApiOperation;
import org.springframework.stereotype.Component;

@Component
@ApiOperation(value = "example-entity.create", groups = "example-entity.manage",
      target = ExampleEntityCreateCommand.class, rest = "POST /entities", grpc = "/example.v1.Entities/Create")
record ExampleEntityCreateCommandAssembler(ExampleEntityDTOAssembler resultAssembler)
      implements CommandAssembler<ExampleEntityCreateCommandDTO, ExampleEntity, ExampleEntityDTO>
{
   @Override
   public ExampleEntityCreateCommand assemble(ExampleEntityCreateCommandDTO dto)
   {
      return new ExampleEntityCreateCommand(new ExampleLabel(dto.getLabel()), dto.getMinutes(), dto.getActive());
   }
}
