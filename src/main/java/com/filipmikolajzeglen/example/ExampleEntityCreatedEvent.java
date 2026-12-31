package com.filipmikolajzeglen.example;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.filipmikolajzeglen.cqrs.core.event.Event;
import com.filipmikolajzeglen.cqrs.core.event.EventTopic;

/** Version 1 already carries the entity ID as a single JSON number. */
@EventTopic("example-entity.created.v1")
public record ExampleEntityCreatedEvent(@JsonValue ExampleEntityId id) implements Event
{
   @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
   public ExampleEntityCreatedEvent
   {
      Objects.requireNonNull(id, "id");
   }
}
