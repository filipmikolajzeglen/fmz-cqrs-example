package com.filipmikolajzeglen.example;

/** A snapshot for notification listeners. No managed entity crosses the transaction boundary. */
public record ExampleEntityCreatedEvent(ExampleEntityId id) {}
