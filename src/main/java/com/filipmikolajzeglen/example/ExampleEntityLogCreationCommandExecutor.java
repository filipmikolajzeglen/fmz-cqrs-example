package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.CommandExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Uses the same datasource and transaction as the inbox receipt. */
@Component
record ExampleEntityLogCreationCommandExecutor(JdbcTemplate jdbc)
      implements CommandExecutor<ExampleEntityLogCreationCommand, Void>
{
   @Override
   public Void execute(ExampleEntityLogCreationCommand command)
   {
      jdbc.update("insert into example_creation_log (entity_id) values (?)", command.getId().value());
      return null;
   }
}
