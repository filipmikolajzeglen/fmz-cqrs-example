package com.filipmikolajzeglen.example;

import java.util.NoSuchElementException;
import java.util.function.Function;

import com.filipmikolajzeglen.cqrs.core.Order;
import com.filipmikolajzeglen.example.grpc.*;
import com.filipmikolajzeglen.security.ClientDirectory;
import com.filipmikolajzeglen.values.Choice;
import com.filipmikolajzeglen.values.Input;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import jakarta.validation.ConstraintViolationException;

final class VideoGrpcService extends VideosGrpc.VideosImplBase
{
   private final VideoApi api;

   VideoGrpcService(VideoApi api)
   {
      this.api = api;
   }

   @Override
   public void create(CreateRequest request, StreamObserver<VideoMessage> response)
   {
      invoke(response, headers -> {
         var dto = VideoCreateCommandDTO.builder()
               .withTitle(request.getTitle())
               .withDuration(new VideoDuration(request.getDuration()))
               .withActive(request.hasActive() ? Choice.of(request.getActive()) : Choice.useDefault())
               .build();
         return message(api.createGrpc(headers.client(), headers.authorization(), dto));
      });
   }

   @Override
   public void find(FindRequest request, StreamObserver<FindResponse> response)
   {
      invoke(response, headers -> {
         var builder = VideoQueryDTO.builder();
         if (request.hasId()) builder.withId(Input.of(new VideoId(request.getId())));
         if (request.hasActive()) builder.withActive(Input.of(request.getActive()));
         if (request.hasDuration()) builder.withDuration(Input.of(new VideoDuration(request.getDuration())));
         if (request.hasMaxDuration()) builder.withMaxDuration(Input.of(new VideoDuration(request.getMaxDuration())));
         if (request.getColumnsCount() > 0)
         {
            builder.withColumns(Input.of(request.getColumnsList().stream()
                  .map(column -> VideoColumn.valueOf(column.name())).toList()));
         }
         var result = FindResponse.newBuilder();
         if (request.hasPaging())
         {
            var options = request.getPaging();
            var paging = new VideoPageRequest(options.hasPage() ? options.getPage() : 0,
                  options.hasSize() ? options.getSize() : 20,
                  options.hasSort() ? VideoColumn.valueOf(options.getSort().name()) : VideoColumn.TITLE,
                  Order.Direction.valueOf(options.getDirection().name()));
            var page = api.pageGrpc(headers.client(), headers.authorization(), builder.build(), paging);
            result.setTotalElements(page.getTotalElements()).setTotalPages(page.getTotalPages());
            page.getContent().forEach(dto -> result.addVideos(message(dto)));
         }
         else
         {
            api.findGrpc(headers.client(), headers.authorization(), builder.build())
                  .forEach(dto -> result.addVideos(message(dto)));
         }
         return result.build();
      });
   }

   @Override
   public void update(UpdateRequest request, StreamObserver<VideoMessage> response)
   {
      invoke(response, headers -> {
         var builder = VideoUpdateCommandDTO.builder().withId(new VideoId(request.getId()));
         if (request.hasTitle()) builder.withTitle(Input.of(request.getTitle()));
         if (request.hasDuration()) builder.withDuration(Input.of(new VideoDuration(request.getDuration())));
         if (request.hasActive()) builder.withActive(Input.of(request.getActive()));
         switch (request.getDescriptionChangeCase())
         {
            case DESCRIPTION -> builder.withDescription(Input.of(request.getDescription()));
            case CLEAR_DESCRIPTION -> builder.withDescription(Input.of(null));
            case DESCRIPTIONCHANGE_NOT_SET -> { }
         }
         return message(api.updateGrpc(headers.client(), headers.authorization(), builder.build()));
      });
   }

   private static VideoMessage message(VideoDTO dto)
   {
      var result = VideoMessage.newBuilder();
      if (dto.getId() != null) result.setId(dto.getId().value());
      if (dto.getTitle() != null) result.setTitle(dto.getTitle());
      if (dto.getDuration() != null) result.setDuration(dto.getDuration().value());
      if (dto.getActive() != null) result.setActive(dto.getActive());
      if (dto.getDescription() != null) result.setDescription(dto.getDescription());
      return result.build();
   }

   private static <T> void invoke(StreamObserver<T> response, Function<ClientHeaders, T> call)
   {
      T result;
      try
      {
         result = call.apply(VideoGrpcServer.HEADERS.get());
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
