package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.InvalidValueException;

public record ExampleLabel(String value)
{
   public ExampleLabel
   {
      if (value == null || value.isBlank())
      {
         throw new InvalidValueException("label.blank", "Expected a non-blank label");
      }
      value = value.strip();
   }
}
