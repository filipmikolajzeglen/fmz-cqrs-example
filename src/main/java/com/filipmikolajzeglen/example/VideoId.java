package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.InvalidValueException;

/** The public API wraps the generated database ID in a distinct type. */
public record VideoId(long value)
{
   public VideoId
   {
      if (value <= 0)
      {
         throw new InvalidValueException("video.id.positive", "Expected a positive video ID");
      }
   }
}
