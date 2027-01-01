package com.filipmikolajzeglen.example;

import java.util.Iterator;

import com.filipmikolajzeglen.security.ClientDirectory.Unauthorized;

/** Request-scoped transport data. Never copy these headers to CQRS metadata. */
record ClientHeaders(String client, String authorization)
{
   static ClientHeaders from(Iterable<String> clients, Iterable<String> authorizations)
   {
      return new ClientHeaders(single(clients), single(authorizations));
   }

   private static String single(Iterable<String> values)
   {
      if (values == null) throw new Unauthorized();
      Iterator<String> iterator = values.iterator();
      if (!iterator.hasNext()) throw new Unauthorized();
      String value = iterator.next();
      if (iterator.hasNext() || value.isBlank() || value.contains(",")) throw new Unauthorized();
      return value;
   }

   @Override
   public String toString()
   {
      return "ClientHeaders[redacted]";
   }
}
