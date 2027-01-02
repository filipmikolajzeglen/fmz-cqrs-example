package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.cqrs.CommandAssembler;
import com.filipmikolajzeglen.assemblers.cqrs.ApiOperation;
import org.springframework.stereotype.Component;

@Component
@ApiOperation(value = "video.create", groups = "video.manage",
      target = VideoCreateCommand.class, rest = "POST /videos", grpc = "/video.v1.Videos/Create")
record VideoCreateCommandAssembler(VideoDTOAssembler resultAssembler)
      implements CommandAssembler<VideoCreateCommandDTO, Video, VideoDTO>
{
   @Override
   public VideoCreateCommand assemble(VideoCreateCommandDTO dto)
   {
      return new VideoCreateCommand(new VideoTitle(dto.getTitle()), dto.getDuration(), dto.getActive());
   }
}
