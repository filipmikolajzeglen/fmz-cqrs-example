package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Command;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
final class ExampleEntityLogCreationCommand extends Command<Void>
{
   @NonNull
   private final ExampleEntityId id;
}
