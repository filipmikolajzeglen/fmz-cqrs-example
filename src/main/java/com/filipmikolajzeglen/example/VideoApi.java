package com.filipmikolajzeglen.example;

import java.util.List;

import com.filipmikolajzeglen.assemblers.cqrs.ApiRoute;
import com.filipmikolajzeglen.cqrs.core.PagedResult;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.security.ClientApi;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Fixed server-side bindings shared by the MVC controller and gRPC service. */
@Component
@Profile("client-api")
public record VideoApi(ClientApi api)
{
   public VideoDTO createRest(String client, String bearer, VideoCreateCommandDTO dto)
   {
      return api.execute(client, bearer, ApiRoute.rest("POST", "/videos"), dto);
   }

   public VideoDTO createGrpc(String client, String bearer, VideoCreateCommandDTO dto)
   {
      return api.execute(client, bearer, ApiRoute.grpc("/video.v1.Videos/Create"), dto);
   }

   public List<VideoDTO> findRest(String client, String bearer, VideoQueryDTO dto)
   {
      return api.perform(client, bearer, ApiRoute.rest("GET", "/videos"), dto, ResultStrategy.all());
   }

   public List<VideoDTO> findGrpc(String client, String bearer, VideoQueryDTO dto)
   {
      return api.perform(client, bearer, ApiRoute.grpc("/video.v1.Videos/Find"), dto, ResultStrategy.all());
   }

   public PagedResult<VideoDTO> pageRest(String client, String bearer, VideoQueryDTO dto, VideoPageRequest request)
   {
      return api.perform(client, bearer, ApiRoute.rest("GET", "/videos"), dto, request.strategy());
   }

   public PagedResult<VideoDTO> pageGrpc(String client, String bearer, VideoQueryDTO dto, VideoPageRequest request)
   {
      return api.perform(client, bearer, ApiRoute.grpc("/video.v1.Videos/Find"), dto, request.strategy());
   }

   public VideoDTO updateRest(String client, String bearer, VideoId pathId, VideoUpdateCommandDTO dto)
   {
      if (!dto.getId().equals(pathId)) throw new IllegalArgumentException("Video ID mismatch");
      return api.execute(client, bearer, ApiRoute.rest("PATCH", "/videos/{id}"), dto);
   }

   public VideoDTO updateGrpc(String client, String bearer, VideoUpdateCommandDTO dto)
   {
      return api.execute(client, bearer, ApiRoute.grpc("/video.v1.Videos/Update"), dto);
   }
}
