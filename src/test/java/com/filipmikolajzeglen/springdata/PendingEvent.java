package com.filipmikolajzeglen.springdata;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;

/** The comparison ends at durable enqueue. A sender would consume these rows. */
@Entity
public class PendingEvent
{
   @Id
   @GeneratedValue
   private UUID id;
   @Column(nullable = false)
   private String topic;
   @Column(nullable = false)
   private String payload;

   protected PendingEvent() {}

   static PendingEvent created(long videoId)
   {
      var event = new PendingEvent();
      event.topic = "video.created.v1";
      event.payload = Long.toString(videoId);
      return event;
   }
}
