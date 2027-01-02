package com.filipmikolajzeglen.springdata;

import org.springframework.data.jpa.domain.Specification;

public final class VideoSpecifications
{
   private VideoSpecifications() {}

   public static Specification<JpaVideo> matching(Boolean active, Integer maxDuration)
   {
      if (maxDuration != null && maxDuration <= 0) throw new IllegalArgumentException("Invalid duration");
      Specification<JpaVideo> spec = Specification.where(null);
      if (active != null)
      {
         spec = spec.and((root, query, cb) -> cb.equal(root.get("active"), active));
      }
      if (maxDuration != null)
      {
         spec = spec.and((root, query, cb) -> cb.le(root.get("duration"), maxDuration));
      }
      return spec;
   }
}
