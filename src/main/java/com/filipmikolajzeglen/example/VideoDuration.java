package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.InvalidValueException;

/** Duration in whole minutes, shared by the API and the domain. */
public record VideoDuration(int value)
{
   public VideoDuration
   {
      if (value <= 0)
      {
         throw new InvalidValueException("duration.positive", "Expected a positive number of minutes");
      }
   }
}
