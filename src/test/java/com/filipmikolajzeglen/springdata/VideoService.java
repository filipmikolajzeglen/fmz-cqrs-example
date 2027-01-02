package com.filipmikolajzeglen.springdata;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import com.filipmikolajzeglen.example.VideoColumn;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VideoService
{
   private final VideoRepository videos;
   private final PendingEventRepository outbox;

   public VideoService(VideoRepository videos, PendingEventRepository outbox)
   {
      this.videos = videos;
      this.outbox = outbox;
   }

   @Transactional
   public long create(String title, int duration)
   {
      var video = videos.save(new JpaVideo(title, duration));
      outbox.save(PendingEvent.created(video.getId()));
      return video.getId();
   }

   @Transactional
   public void hide(long id)
   {
      videos.findById(id).orElseThrow().hide();
   }

   public List<VideoSummary> list()
   {
      return videos.findByActiveTrueOrderByTitleAscIdAsc();
   }

   public Page<Map<String, Object>> search(Boolean active, Integer maxDuration, List<VideoColumn> columns,
         VideoColumn sort, Sort.Direction direction, int page, int size)
   {
      if (size > 100 || (long) page * size > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid page");
      if (!columns.isEmpty() && EnumSet.copyOf(columns).size() != columns.size())
      {
         throw new IllegalArgumentException("Duplicate field");
      }
      var spec = VideoSpecifications.matching(active, maxDuration);
      var order = Sort.by(direction, sort.key());
      if (sort != VideoColumn.TITLE && sort != VideoColumn.ID) order = order.and(Sort.by("title"));
      if (sort != VideoColumn.ID) order = order.and(Sort.by("id"));
      var request = PageRequest.of(page, size, order);
      var rows = videos.select(spec, columns, request);
      return PageableExecutionUtils.getPage(rows, request, () -> videos.count(spec));
   }

   public long count()
   {
      return videos.countByActiveTrue();
   }
}
