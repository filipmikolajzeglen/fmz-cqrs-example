package com.filipmikolajzeglen.example;

import java.util.UUID;

/** Optional local confirmation after commit. The durable creation event uses the Outbox. */
public record ExampleEntityCreationReceipt(ExampleEntityId id, UUID correlationId)
{
}
