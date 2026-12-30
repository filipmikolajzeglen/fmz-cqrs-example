package com.filipmikolajzeglen.example;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public final class ExampleEntityDTO
{
   private Long id;
   private String label;
   private Integer minutes;
   private Boolean active;
   private String description;
}
