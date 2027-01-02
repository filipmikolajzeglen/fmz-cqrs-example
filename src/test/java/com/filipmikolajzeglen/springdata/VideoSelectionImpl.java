package com.filipmikolajzeglen.springdata;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.filipmikolajzeglen.example.VideoColumn;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.Selection;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;

class VideoSelectionImpl implements VideoSelection
{
   private final EntityManager em;

   VideoSelectionImpl(EntityManager em)
   {
      this.em = em;
   }

   @Override
   public List<Map<String, Object>> select(Specification<JpaVideo> spec, List<VideoColumn> columns, Pageable page)
   {
      var fields = columns.isEmpty() ? List.of(VideoColumn.values()) : List.copyOf(columns);

      var cb = em.getCriteriaBuilder();
      var query = cb.createTupleQuery();
      var root = query.from(JpaVideo.class);
      var predicate = spec.toPredicate(root, query, cb);
      if (predicate != null) query.where(predicate);

      var selections = fields.stream()
            .map(field -> root.get(field.key()).alias(field.key()))
            .toArray(Selection<?>[]::new);
      query.select(cb.tuple(selections));
      query.orderBy(QueryUtils.toOrders(page.getSort(), root, cb));

      return em.createQuery(query)
            .setFirstResult(Math.toIntExact(page.getOffset()))
            .setMaxResults(page.getPageSize())
            .getResultList().stream().map(VideoSelectionImpl::row).toList();
   }

   private static Map<String, Object> row(Tuple tuple)
   {
      var result = new LinkedHashMap<String, Object>();
      tuple.getElements().forEach(field -> result.put(field.getAlias(), tuple.get(field)));
      return result;
   }
}
