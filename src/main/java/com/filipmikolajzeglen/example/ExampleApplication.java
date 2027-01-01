package com.filipmikolajzeglen.example;

import org.springframework.boot.builder.SpringApplicationBuilder;

/** Run the two transports in a single application context. */
public final class ExampleApplication
{
   private ExampleApplication() {}

   public static void main(String[] args)
   {
      new SpringApplicationBuilder(ExampleConfiguration.class).profiles("client-api").run(args);
   }
}
