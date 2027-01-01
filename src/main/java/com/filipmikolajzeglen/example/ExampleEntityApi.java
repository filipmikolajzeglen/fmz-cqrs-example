package com.filipmikolajzeglen.example;

import java.util.List;

import com.filipmikolajzeglen.assemblers.cqrs.ApiRoute;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.security.ClientApi;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Synchronous server adapters. The server selects a route after routing the request. */
@Component
@Profile("client-api")
public record ExampleEntityApi(ClientApi api)
{
   public ExampleEntityDTO createRest(String client, String bearer, ExampleEntityCreateCommandDTO dto)
   {
      return api.execute(client, bearer, ApiRoute.rest("POST", "/entities"), dto);
   }

   public ExampleEntityDTO createGrpc(String client, String bearer, ExampleEntityCreateCommandDTO dto)
   {
      return api.execute(client, bearer, ApiRoute.grpc("/example.v1.Entities/Create"), dto);
   }

   public List<ExampleEntityDTO> findRest(String client, String bearer, ExampleEntityQueryDTO dto)
   {
      return api.perform(client, bearer, ApiRoute.rest("GET", "/entities"), dto, ResultStrategy.all());
   }

   public List<ExampleEntityDTO> findGrpc(String client, String bearer, ExampleEntityQueryDTO dto)
   {
      return api.perform(client, bearer, ApiRoute.grpc("/example.v1.Entities/Find"), dto, ResultStrategy.all());
   }

   public ExampleEntityDTO updateRest(String client, String bearer, ExampleEntityId pathId, ExampleEntityUpdateCommandDTO dto)
   {
      if (!dto.getId().equals(pathId)) throw new IllegalArgumentException("Entity ID mismatch");
      return api.execute(client, bearer, ApiRoute.rest("PATCH", "/entities/{id}"), dto);
   }

   public ExampleEntityDTO updateGrpc(String client, String bearer, ExampleEntityUpdateCommandDTO dto)
   {
      return api.execute(client, bearer, ApiRoute.grpc("/example.v1.Entities/Update"), dto);
   }
}
