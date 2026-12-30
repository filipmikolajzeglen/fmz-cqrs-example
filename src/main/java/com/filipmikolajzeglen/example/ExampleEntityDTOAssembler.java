package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.StandardMapper;
import org.springframework.stereotype.Component;

@Component
final class ExampleEntityDTOAssembler extends StandardMapper<ExampleEntity, ExampleEntityDTO>
{
   ExampleEntityDTOAssembler()
   {
      super(builder(ExampleEntity.class, ExampleEntityDTO.class)
            .from(ExampleEntity::getId).sortableAs("id").to(ExampleEntityDTO::setId)
            .from(ExampleEntity::getLabel).sortableAs("label").to(ExampleEntityDTO::setLabel)
            .from(ExampleEntity::getMinutes).sortableAs("minutes").to(ExampleEntityDTO::setMinutes)
            .from(ExampleEntity::getActive).sortableAs("active").to(ExampleEntityDTO::setActive)
            .from(ExampleEntity::getDescription).sortableAs("description").to(ExampleEntityDTO::setDescription)
            .ignore(ExampleEntity::getVersion));
   }
}
