package com.filipmikolajzeglen.example;

import java.util.UUID;

import com.filipmikolajzeglen.cqrs.core.ContextKey;

/** ExampleConfiguration selects the same key for outgoing and incoming messages. */
public final class ExampleEntityContext
{
   public static final ContextKey<UUID> CORRELATION_ID = ContextKey.forAfterCommit("correlationId", UUID.class);

   private ExampleEntityContext() {}
}
