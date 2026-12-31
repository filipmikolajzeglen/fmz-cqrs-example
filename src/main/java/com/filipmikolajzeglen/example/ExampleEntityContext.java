package com.filipmikolajzeglen.example;

import java.util.UUID;

import com.filipmikolajzeglen.cqrs.core.ContextKey;

/** Local execution metadata shared by the entry point and the application. */
public final class ExampleEntityContext
{
   public static final ContextKey<UUID> CORRELATION_ID = ContextKey.forAfterCommit("correlationId", UUID.class);

   private ExampleEntityContext() {}
}
