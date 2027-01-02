package com.filipmikolajzeglen.springdata;

import java.util.List;
import java.util.Map;

import com.filipmikolajzeglen.example.VideoColumn;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

/** Spring Data repository fragment for a variable set of scalar fields. */
public interface VideoSelection
{
   List<Map<String, Object>> select(Specification<JpaVideo> spec, List<VideoColumn> columns, Pageable page);
}
