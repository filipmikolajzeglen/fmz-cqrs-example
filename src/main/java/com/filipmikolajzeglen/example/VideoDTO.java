package com.filipmikolajzeglen.example;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public final class VideoDTO
{
   private VideoId id;
   private String title;
   private VideoDuration duration;
   private Boolean active;
   private String description;
}
