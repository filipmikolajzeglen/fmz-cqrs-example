package com.filipmikolajzeglen.springdata;

import java.util.List;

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

   public long count()
   {
      return videos.countByActiveTrue();
   }
}
