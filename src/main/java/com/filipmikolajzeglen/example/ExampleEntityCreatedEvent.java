package com.filipmikolajzeglen.example;

import java.util.UUID;

/** A receiver can use messageId to deduplicate attempts, even after a restart. */
public record ExampleEntityCreatedEvent(UUID messageId, ExampleEntityId id)
{
   static final String TOPIC = "example-entity.created.v1";
}
