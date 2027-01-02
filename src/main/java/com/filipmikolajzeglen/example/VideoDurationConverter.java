package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.jpa.ValueConverter;
import jakarta.persistence.Converter;

@Converter
public final class VideoDurationConverter extends ValueConverter<VideoDuration, Integer>
{
   public VideoDurationConverter()
   {
      super(VideoDuration::value, VideoDuration::new);
   }
}
