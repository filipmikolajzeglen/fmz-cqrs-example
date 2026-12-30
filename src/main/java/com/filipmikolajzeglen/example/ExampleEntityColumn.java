package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.persistence.database.PropertyBuilder.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public enum ExampleEntityColumn
{
   ID(ExampleEntity::getId),
   LABEL(ExampleEntity::getLabel),
   MINUTES(ExampleEntity::getMinutes),
   ACTIVE(ExampleEntity::getActive),
   DESCRIPTION(ExampleEntity::getDescription);

   final Getter<ExampleEntity, ?> getter;
}
