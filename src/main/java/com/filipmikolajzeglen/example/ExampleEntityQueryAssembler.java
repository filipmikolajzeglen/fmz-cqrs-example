package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.cqrs.QueryAssembler;
import com.filipmikolajzeglen.cqrs.persistence.database.PropertyBuilder.Getter;
import com.filipmikolajzeglen.assemblers.cqrs.ApiOperation;
import org.springframework.stereotype.Component;

@Component
@ApiOperation(value = "example-entity.find", groups = {"example-entity.manage", "example-entity.read"},
      target = ExampleEntityQuery.class, rest = "GET /entities", grpc = "/example.v1.Entities/Find")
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
                  .map(ExampleEntityQueryAssembler::getter).toList()))
            .build();
   }

   private static Getter<ExampleEntity, ?> getter(ExampleEntityColumn column)
   {
      return switch (column)
      {
         case ID -> ExampleEntity::getId;
         case LABEL -> ExampleEntity::getLabel;
         case MINUTES -> ExampleEntity::getMinutes;
         case ACTIVE -> ExampleEntity::getActive;
         case DESCRIPTION -> ExampleEntity::getDescription;
      };
   }
}
