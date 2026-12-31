package com.filipmikolajzeglen.example;

import java.util.UUID;

import com.filipmikolajzeglen.cqrs.core.ContextKey;

/** ExampleConfiguration also selects this correlation ID for durable outbox delivery. */
public final class ExampleEntityContext
{
   public static final ContextKey<UUID> CORRELATION_ID = ContextKey.forAfterCommit("correlationId", UUID.class);

   private ExampleEntityContext() {}
}
