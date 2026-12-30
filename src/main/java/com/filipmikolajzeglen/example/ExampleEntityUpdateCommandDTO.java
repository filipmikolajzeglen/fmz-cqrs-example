package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Command;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public final class ExampleEntityUpdateCommandDTO extends Command<ExampleEntityDTO>
{
   private final long id;
   private final String label;
   private final int minutes;
   private final boolean active;
}
