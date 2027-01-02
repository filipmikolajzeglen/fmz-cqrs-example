package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.AutonomousCommandContext;
import com.filipmikolajzeglen.cqrs.core.DelegatingCommandExecutor;
import com.filipmikolajzeglen.cqrs.core.ExecutionContextProvider;
import com.filipmikolajzeglen.cqrs.core.event.EventPublishCommand;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseCommand;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import static com.filipmikolajzeglen.example.VideoContext.CORRELATION_ID;

@Component
record VideoCreateCommandExecutor(ExecutionContextProvider contexts, ApplicationEventPublisher events)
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
