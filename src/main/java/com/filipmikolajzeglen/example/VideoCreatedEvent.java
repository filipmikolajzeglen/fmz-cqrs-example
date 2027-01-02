package com.filipmikolajzeglen.example;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.filipmikolajzeglen.cqrs.core.event.Event;
import com.filipmikolajzeglen.cqrs.core.event.EventTopic;

/** Version 1 carries the video ID as a single JSON number. */
@EventTopic("video.created.v1")
public record VideoCreatedEvent(@JsonValue VideoId id) implements Event
{
   @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
   public VideoCreatedEvent
   {
      Objects.requireNonNull(id, "id");
   }
}
