package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.CommandExecutor;
import com.filipmikolajzeglen.cqrs.core.ExecutionContextProvider;
import com.filipmikolajzeglen.cqrs.persistence.inbox.InboxContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** The audit row and the receipt commit together. The event payload still contains only the entity ID. */
@Component
record ExampleEntityLogCreationCommandExecutor(JdbcTemplate jdbc, ExecutionContextProvider contexts)
      implements CommandExecutor<ExampleEntityLogCreationCommand, Void>
{
   @Override
   public Void execute(ExampleEntityLogCreationCommand command)
   {
      var execution = contexts.current();
      jdbc.update("""
            insert into example_creation_log (entity_id, message_id, correlation_id, causation_id)
            values (?, ?, ?, ?)
            """, command.getId().value(), execution.require(InboxContext.MESSAGE_ID),
            execution.find(ExampleEntityContext.CORRELATION_ID).orElse(null),
            execution.find(InboxContext.CAUSATION_ID).orElse(null));
      return null;
   }
}
