package com.filipmikolajzeglen.example;

import java.net.URI;
import java.nio.file.Path;

import com.filipmikolajzeglen.cqrs.core.*;
import com.filipmikolajzeglen.cqrs.core.event.EventPublishCommand;
import com.filipmikolajzeglen.cqrs.persistence.database.*;
import com.filipmikolajzeglen.cqrs.persistence.event.EventReceiveCommand;
import com.filipmikolajzeglen.cqrs.persistence.inbox.ProcessInboxMessageCommand;
import com.filipmikolajzeglen.cqrs.persistence.outbox.EnqueueMessageCommand;
import com.filipmikolajzeglen.security.*;
import com.filipmikolajzeglen.security.vault.VaultKvSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods = false)
@Profile("client-api")
class ExampleClientConfiguration
{
   @Bean
   @ConditionalOnMissingBean(SecretSource.class)
   SecretSource vaultSecrets(@Value("${fmz.security.vault-proxy}") URI proxy)
   {
      return new VaultKvSource(proxy);
   }

   @Bean
   ClientSettings clients(@Value("${fmz.security.clients}") String file, SecretSource source)
   {
      var service = AccessGrants.none()
            .allow(ExampleEntityCreateCommand.class).allow(ExampleEntityUpdateCommand.class)
            .allow(ExampleEntityQuery.class).allow(ExampleEntityLogCreationCommand.class)
            .allow(DatabaseCommand.Create.class).allow(DatabaseQuery.class)
            .allow(EventPublishCommand.class).allow(EnqueueMessageCommand.class)
            .allow(EventReceiveCommand.class).allow(ProcessInboxMessageCommand.class);

      // The service may perform these internal operations. None is a public DTO.
      var internal = AccessRules.forUser(() -> service)
            .operation(ExampleEntityLogCreationCommand.class)
            .operation(DatabaseCommand.Create.class).operation(DatabaseQuery.class)
            .operation(EventPublishCommand.class).operation(EnqueueMessageCommand.class)
            .operation(EventReceiveCommand.class).operation(ProcessInboxMessageCommand.class)
            .build();
      return new ClientSettings(Path.of(file), source, internal);
   }
}
