package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.Assembler;
import com.filipmikolajzeglen.assemblers.cqrs.CommandAssembler;
import com.filipmikolajzeglen.assemblers.cqrs.ApiOperation;
import org.springframework.stereotype.Component;

@Component
@ApiOperation(value = "video.update", groups = "video.manage",
      target = VideoUpdateCommand.class, rest = "PATCH /videos/{id}", grpc = "/video.v1.Videos/Update")
record VideoUpdateCommandAssembler(VideoDTOAssembler resultAssembler)
      implements CommandAssembler<VideoUpdateCommandDTO, Video, VideoDTO>
{
   private static final Assembler<String, VideoTitle> TITLE = Assembler.of(VideoTitle::new);

   @Override
   public VideoUpdateCommand assemble(VideoUpdateCommandDTO dto)
   {
      return new VideoUpdateCommand(
            dto.getId(), TITLE.input(dto.getTitle()), dto.getDuration(), dto.getActive(), dto.getDescription());
   }
}
