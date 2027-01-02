package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.StandardMapper;
import org.springframework.stereotype.Component;

@Component
final class VideoDTOAssembler extends StandardMapper<Video, VideoDTO>
{
   VideoDTOAssembler()
   {
      super(builder(Video.class, VideoDTO.class)
            .from(Video::getId).sortableAs("id").nullSafe().convertWith(VideoId::new).to(VideoDTO::setId)
            .from(Video::getTitle).sortableAs("title").nullSafe().convertWith(VideoTitle::value).to(VideoDTO::setTitle)
            .from(Video::getDuration).sortableAs("duration").to(VideoDTO::setDuration)
            .from(Video::getActive).sortableAs("active").to(VideoDTO::setActive)
            .from(Video::getDescription).sortableAs("description").to(VideoDTO::setDescription)
            .ignore(Video::getVersion));
   }
}
