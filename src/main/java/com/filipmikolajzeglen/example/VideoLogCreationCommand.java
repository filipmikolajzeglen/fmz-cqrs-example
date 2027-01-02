package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.cqrs.core.CommandExecutor;
import com.filipmikolajzeglen.cqrs.core.ExecutionContextProvider;
import com.filipmikolajzeglen.cqrs.persistence.inbox.InboxContext;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Getter
@RequiredArgsConstructor
final class VideoLogCreationCommand extends Command<Void>
{
   @NonNull
   private final VideoId id;

   /** The audit row and the receipt commit together. The event payload still contains only the entity ID. */
   @Component
   record Executor(JdbcTemplate jdbc, ExecutionContextProvider contexts)
         implements CommandExecutor<VideoLogCreationCommand, Void>
   {
      @Override
      public Void execute(VideoLogCreationCommand command)
      {
         var execution = contexts.current();
         jdbc.update("""
               insert into video_creation_log (video_id, message_id, correlation_id, causation_id)
               values (?, ?, ?, ?)
               """, command.getId().value(), execution.require(InboxContext.MESSAGE_ID),
               execution.find(VideoContext.CORRELATION_ID).orElse(null),
               execution.find(InboxContext.CAUSATION_ID).orElse(null));
         return null;
      }
   }
}
