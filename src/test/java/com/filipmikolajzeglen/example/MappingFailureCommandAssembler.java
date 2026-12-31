package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.assemblers.Assembler;
import com.filipmikolajzeglen.assemblers.cqrs.CommandAssembler;
import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.values.Choice;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** The same mapping failure can occur inside dispatch or after the dispatcher returns. */
final class MappingFailureCommandAssembler implements CommandAssembler<MappingFailureCommandAssembler.MappingFailureCommandDTO,
      ExampleEntity, ExampleEntityDTO>
{
   static final class MappingFailureCommandDTO extends Command<ExampleEntityDTO> {}

   @Override
   public ExampleEntityCreateCommand assemble(MappingFailureCommandDTO request)
   {
      return new ExampleEntityCreateCommand(new ExampleLabel("Test"), new ExampleMinutes(5), Choice.useDefault());
   }

   @Override
   public Assembler<ExampleEntity, ExampleEntityDTO> resultAssembler()
   {
      return entity -> {
         if (entity.getId() == null)
         {
            throw new AssertionError("Expected the insert to have generated an ID");
         }
         throw new IllegalStateException("Mapping failed, transaction active = "
               + TransactionSynchronizationManager.isActualTransactionActive());
      };
   }
}
