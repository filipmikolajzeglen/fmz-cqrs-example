package com.filipmikolajzeglen.example;

import java.util.NoSuchElementException;
import java.util.function.Function;

import com.filipmikolajzeglen.example.grpc.*;
import com.filipmikolajzeglen.security.ClientDirectory;
import com.filipmikolajzeglen.values.Choice;
import com.filipmikolajzeglen.values.Input;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import jakarta.validation.ConstraintViolationException;

final class ExampleEntityGrpcService extends EntitiesGrpc.EntitiesImplBase
{
   private final ExampleEntityApi api;

   ExampleEntityGrpcService(ExampleEntityApi api)
   {
      this.api = api;
   }

   @Override
   public void create(CreateRequest request, StreamObserver<Entity> response)
   {
      invoke(response, headers -> {
         var dto = ExampleEntityCreateCommandDTO.builder()
               .withLabel(request.getLabel())
               .withMinutes(new ExampleMinutes(request.getMinutes()))
               .withActive(request.hasActive() ? Choice.of(request.getActive()) : Choice.useDefault())
               .build();
         return entity(api.createGrpc(headers.client(), headers.authorization(), dto));
      });
   }

   @Override
   public void find(FindRequest request, StreamObserver<FindResponse> response)
   {
      invoke(response, headers -> {
         var builder = ExampleEntityQueryDTO.builder();
         if (request.hasId()) builder.withId(Input.of(new ExampleEntityId(request.getId())));
         if (request.hasActive()) builder.withActive(Input.of(request.getActive()));
         if (request.hasMinutes()) builder.withMinutes(Input.of(new ExampleMinutes(request.getMinutes())));
         if (request.getColumnsCount() > 0)
         {
            builder.withColumns(Input.of(request.getColumnsList().stream()
                  .map(column -> ExampleEntityColumn.valueOf(column.name())).toList()));
         }
         var result = FindResponse.newBuilder();
         api.findGrpc(headers.client(), headers.authorization(), builder.build())
               .forEach(dto -> result.addEntities(entity(dto)));
         return result.build();
      });
   }

   @Override
   public void update(UpdateRequest request, StreamObserver<Entity> response)
   {
      invoke(response, headers -> {
         var builder = ExampleEntityUpdateCommandDTO.builder().withId(new ExampleEntityId(request.getId()));
         if (request.hasLabel()) builder.withLabel(Input.of(request.getLabel()));
         if (request.hasMinutes()) builder.withMinutes(Input.of(new ExampleMinutes(request.getMinutes())));
         if (request.hasActive()) builder.withActive(Input.of(request.getActive()));
         switch (request.getDescriptionChangeCase())
         {
            case DESCRIPTION -> builder.withDescription(Input.of(request.getDescription()));
            case CLEAR_DESCRIPTION -> builder.withDescription(Input.of(null));
            case DESCRIPTIONCHANGE_NOT_SET -> { }
         }
         return entity(api.updateGrpc(headers.client(), headers.authorization(), builder.build()));
      });
   }

   private static Entity entity(ExampleEntityDTO dto)
   {
      var result = Entity.newBuilder();
      if (dto.getId() != null) result.setId(dto.getId().value());
      if (dto.getLabel() != null) result.setLabel(dto.getLabel());
      if (dto.getMinutes() != null) result.setMinutes(dto.getMinutes().value());
      if (dto.getActive() != null) result.setActive(dto.getActive());
      if (dto.getDescription() != null) result.setDescription(dto.getDescription());
      return result.build();
   }

   private static <T> void invoke(StreamObserver<T> response, Function<ClientHeaders, T> call)
   {
      T result;
      try
      {
         result = call.apply(ExampleGrpcServer.HEADERS.get());
      }
      catch (RuntimeException error)
      {
         Status status = switch (error)
         {
            case ClientDirectory.Unauthorized ignored -> Status.UNAUTHENTICATED;
            case SecurityException ignored -> Status.PERMISSION_DENIED;
            case ClientDirectory.Unavailable ignored -> Status.UNAVAILABLE;
            case NoSuchElementException ignored -> Status.NOT_FOUND;
            case ConstraintViolationException ignored -> Status.INVALID_ARGUMENT;
            case IllegalArgumentException ignored -> Status.INVALID_ARGUMENT;
            default -> Status.INTERNAL;
         };
         response.onError(status.asRuntimeException());
         return;
      }
      response.onNext(result);
      response.onCompleted();
   }
}
