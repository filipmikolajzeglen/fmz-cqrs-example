package com.filipmikolajzeglen.example;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public final class ExampleEntityDTO
{
   private ExampleEntityId id;
   private String label;
   private ExampleMinutes minutes;
   private Boolean active;
   private String description;
}
