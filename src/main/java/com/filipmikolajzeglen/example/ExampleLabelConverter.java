package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.jpa.ValueConverter;
import jakarta.persistence.Converter;

@Converter
public final class ExampleLabelConverter extends ValueConverter<ExampleLabel, String>
{
   public ExampleLabelConverter()
   {
      super(ExampleLabel::value, ExampleLabel::new);
   }
}
