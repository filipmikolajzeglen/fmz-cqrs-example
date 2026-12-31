package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.InvalidValueException;

public record ExampleMinutes(int value)
{
   public ExampleMinutes
   {
      if (value <= 0)
      {
         throw new InvalidValueException("minutes.positive", "Expected a positive number of minutes");
      }
   }
}
