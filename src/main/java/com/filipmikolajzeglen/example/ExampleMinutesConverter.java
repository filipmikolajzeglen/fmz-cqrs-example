package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.jpa.ValueConverter;
import jakarta.persistence.Converter;

@Converter
public final class ExampleMinutesConverter extends ValueConverter<ExampleMinutes, Integer>
{
   public ExampleMinutesConverter()
   {
      super(ExampleMinutes::value, ExampleMinutes::new);
   }
}
