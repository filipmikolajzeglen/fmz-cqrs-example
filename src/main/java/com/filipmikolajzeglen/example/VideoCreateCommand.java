package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Access;
import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.cqrs.core.DelegatingCommandExecutor;
import com.filipmikolajzeglen.cqrs.core.ExecutionContextProvider;
import com.filipmikolajzeglen.cqrs.core.event.EventPublishCommand;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import com.filipmikolajzeglen.values.Choice;
import jakarta.validation.constraints.NotNull;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import static com.filipmikolajzeglen.example.VideoContext.CORRELATION_ID;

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

   @Component
   record Executor(ExecutionContextProvider contexts, ApplicationEventPublisher events)
         implements DelegatingCommandExecutor<VideoCreateCommand, Video>
   {
      @Override
      public Video execute(AutonomousCommandContext context, VideoCreateCommand command)
      {
         var video = context.execute(DatabaseCommand.create(command.newVideo()));
         var id = new VideoId(video.getId());
         context.execute(EventPublishCommand.of(new VideoCreatedEvent(id)));
         if (context.find(CORRELATION_ID).isPresent())
         {
            context.afterCommit(() -> events.publishEvent(
                  new VideoCreationReceipt(id, contexts.current().require(CORRELATION_ID))));
         }
         return video;
      }
   }
}
