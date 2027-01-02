package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.InvalidValueException;

public record VideoTitle(String value)
{
   public VideoTitle
   {
      if (value == null || value.isBlank())
      {
         throw new InvalidValueException("title.blank", "Expected a non-blank title");
      }
      value = value.strip();
   }
}
