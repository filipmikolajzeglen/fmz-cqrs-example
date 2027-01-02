package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Access;
import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.values.Choice;
import jakarta.validation.constraints.NotNull;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Access
final class VideoCreateCommand extends Command<Video>
{
   @NonNull
   private final VideoTitle title;
   @NonNull
   private final VideoDuration duration;
   @NonNull
   private final Choice<@NotNull Boolean> active;

   Video newVideo()
   {
      return new Video(title, duration, active.orDefaultNotNull(true));
   }
}
