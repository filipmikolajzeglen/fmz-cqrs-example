package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.InvalidValueException;

/** Duration in whole minutes, shared by the API and the domain. */
public record VideoDuration(int value) implements Comparable<VideoDuration>
{
   public VideoDuration
   {
      if (value <= 0)
      {
         throw new InvalidValueException("duration.positive", "Expected a positive number of minutes");
      }
   }

   @Override
   public int compareTo(VideoDuration other)
   {
      return Integer.compare(value, other.value);
   }
}
