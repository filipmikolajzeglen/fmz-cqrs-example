package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Order;
import com.filipmikolajzeglen.cqrs.core.OrderedResultStrategy;
import com.filipmikolajzeglen.cqrs.core.PagedResult;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;

/** Zero-based paging. Only mapped public columns can be used as sort keys. */
public record VideoPageRequest(int page, int size, VideoColumn sort, Order.Direction direction)
{
   public VideoPageRequest
   {
      if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE)
      {
         throw new IllegalArgumentException("Invalid video page or size");
      }
      if (sort == null || direction == null) throw new IllegalArgumentException("Missing sort order");
   }

   public OrderedResultStrategy<VideoDTO, PagedResult<VideoDTO>> strategy()
   {
      return ResultStrategy.<VideoDTO>paged(page, size).orderedBy(sort.key(), direction);
   }
}
