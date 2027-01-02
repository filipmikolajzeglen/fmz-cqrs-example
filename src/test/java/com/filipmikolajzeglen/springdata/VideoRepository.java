package com.filipmikolajzeglen.springdata;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface VideoRepository extends JpaRepository<JpaVideo, Long>
{
   List<VideoSummary> findByActiveTrueOrderByTitleAscIdAsc();

   long countByActiveTrue();
}
