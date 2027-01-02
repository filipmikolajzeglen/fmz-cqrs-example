package com.filipmikolajzeglen.springdata;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
public class JpaVideo
{
   @Id
   @GeneratedValue(strategy = GenerationType.IDENTITY)
   private Long id;
   @Version
   private Long version;
   @Column(nullable = false)
   private String title;
   @Column(nullable = false)
   private int duration;
   @Column(nullable = false)
   private boolean active = true;
   private String description;

   protected JpaVideo() {}

   JpaVideo(String title, int duration)
   {
      if (title == null || title.isBlank()) throw new IllegalArgumentException("Expected a title");
      if (duration <= 0) throw new IllegalArgumentException("Expected a positive number of minutes");
      this.title = title.strip();
      this.duration = duration;
   }

   public Long getId()
   {
      return id;
   }

   void hide()
   {
      active = false;
   }
}
