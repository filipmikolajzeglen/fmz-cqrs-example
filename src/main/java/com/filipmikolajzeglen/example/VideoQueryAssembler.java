package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.cqrs.QueryAssembler;
import com.filipmikolajzeglen.cqrs.persistence.database.PropertyBuilder.Getter;
import com.filipmikolajzeglen.assemblers.cqrs.ApiOperation;
import org.springframework.stereotype.Component;

@Component
@ApiOperation(value = "video.find", groups = {"video.manage", "video.read"},
      target = VideoQuery.class, rest = "GET /videos", grpc = "/video.v1.Videos/Find")
record VideoQueryAssembler(VideoDTOAssembler resultAssembler)
      implements QueryAssembler<VideoQueryDTO, Video, VideoDTO>
{
   @Override
   public VideoQuery assemble(VideoQueryDTO dto)
   {
      return VideoQuery.builder()
            .withId(dto.getId())
            .withActive(dto.getActive())
            .withDuration(dto.getDuration())
            .withMaxDuration(dto.getMaxDuration())
            .withColumns(dto.getColumns().map(columns -> columns.stream()
                  .map(VideoQueryAssembler::getter).toList()))
            .build();
   }

   private static Getter<Video, ?> getter(VideoColumn column)
   {
      return switch (column)
      {
         case ID -> Video::getId;
         case TITLE -> Video::getTitle;
         case DURATION -> Video::getDuration;
         case ACTIVE -> Video::getActive;
         case DESCRIPTION -> Video::getDescription;
      };
   }
}
