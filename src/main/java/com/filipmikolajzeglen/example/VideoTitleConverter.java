package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.jpa.ValueConverter;
import jakarta.persistence.Converter;

@Converter
public final class VideoTitleConverter extends ValueConverter<VideoTitle, String>
{
   public VideoTitleConverter()
   {
      super(VideoTitle::value, VideoTitle::new);
   }
}
