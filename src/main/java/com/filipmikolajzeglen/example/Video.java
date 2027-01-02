package com.filipmikolajzeglen.example;

import java.util.Objects;

import com.filipmikolajzeglen.values.Input;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

@Entity
@Getter
@Table(check = @CheckConstraint(constraint = "duration > 0 and length(trim(title)) > 0"))
public class Video
{
   @Id
   @GeneratedValue(strategy = GenerationType.IDENTITY)
   private Long id;
   @Version
   private Long version;
   @Column(nullable = false)
   @Convert(converter = VideoTitleConverter.class)
   private VideoTitle title;
   @Column(nullable = false)
   @Convert(converter = VideoDurationConverter.class)
   private VideoDuration duration;
   @Column(nullable = false)
   private Boolean active;
   private String description;

   protected Video() {}

   Video(VideoTitle title, VideoDuration duration, boolean active)
   {
      this.title = Objects.requireNonNull(title);
      this.duration = Objects.requireNonNull(duration);
      this.active = active;
   }

   void update(Input<VideoTitle> title, Input<VideoDuration> duration, Input<Boolean> active, Input<String> description)
   {
      var newTitle = title.orNotNull(this.title);
      var newDuration = duration.orNotNull(this.duration);
      var newActive = active.orNotNull(this.active);
      this.title = newTitle;
      this.duration = newDuration;
      this.active = newActive;
      description.ifSupplied(value -> this.description = value);
   }
}
