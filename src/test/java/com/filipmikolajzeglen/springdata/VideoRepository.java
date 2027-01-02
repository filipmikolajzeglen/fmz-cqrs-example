package com.filipmikolajzeglen.springdata;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface VideoRepository extends JpaRepository<JpaVideo, Long>, JpaSpecificationExecutor<JpaVideo>, VideoSelection
{
   List<VideoSummary> findByActiveTrueOrderByTitleAscIdAsc();

   long countByActiveTrue();
}
