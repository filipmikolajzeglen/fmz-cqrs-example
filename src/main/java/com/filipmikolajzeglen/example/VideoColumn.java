package com.filipmikolajzeglen.example;

/** Public field names only. JPA getters belong in the backend assembler. */
public enum VideoColumn
{
   ID, TITLE, DURATION, ACTIVE, DESCRIPTION;

   public String key()
   {
      return name().toLowerCase(java.util.Locale.ROOT);
   }
}
