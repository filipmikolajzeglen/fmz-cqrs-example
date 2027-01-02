package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Access;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommand;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.values.Input;
import jakarta.validation.constraints.NotNull;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Access
final class VideoUpdateCommand extends AutonomousCommand<Video>
{
   @NonNull
   private final VideoId id;
   @NonNull
   private final Input<@NotNull VideoTitle> title;
   @NonNull
   private final Input<@NotNull VideoDuration> duration;
   @NonNull
   private final Input<@NotNull Boolean> active;
   @NonNull
   private final Input<String> description;

   @Override
   protected Video execute(AutonomousCommandContext context)
   {
      var query = VideoQuery.builder().withId(Input.of(id)).build();
      var video = context.perform(query, ResultStrategy.single());
      video.update(title, duration, active, description);
      return video;
   }
}
