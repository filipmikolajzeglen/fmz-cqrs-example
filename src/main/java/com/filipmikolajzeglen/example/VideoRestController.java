package com.filipmikolajzeglen.example;

import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.filipmikolajzeglen.security.ClientDirectory;
import com.filipmikolajzeglen.values.Input;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("client-api")
@RequestMapping("/videos")
final class VideoRestController
{
   private final VideoApi api;
   private final ObjectMapper mapper;

   VideoRestController(VideoApi api, ObjectMapper mapper)
   {
      this.api = api;
      this.mapper = mapper;
   }

   @PostMapping
   @ResponseStatus(HttpStatus.CREATED)
   VideoDTO create(HttpServletRequest request, @RequestBody VideoCreateCommandDTO dto)
   {
      var headers = headers(request);
      return api.createRest(headers.client(), headers.authorization(), dto);
   }

   @GetMapping
   List<VideoDTO> find(HttpServletRequest request,
         @RequestParam(name = "id", required = false) Long id,
         @RequestParam(name = "active", required = false) Boolean active,
         @RequestParam(name = "duration", required = false) Integer duration,
         @RequestParam(name = "columns", required = false) List<VideoColumn> columns)
   {
      var headers = headers(request);
      // Spring also routes HEAD to @GetMapping. The catalog grants only the declared verb.
      if (!"GET".equals(request.getMethod())) throw new ClientDirectory.Forbidden();
      var builder = VideoQueryDTO.builder();
      if (id != null) builder.withId(Input.of(new VideoId(id)));
      if (active != null) builder.withActive(Input.of(active));
      if (duration != null) builder.withDuration(Input.of(new VideoDuration(duration)));
      if (columns != null) builder.withColumns(Input.of(columns));
      return api.findRest(headers.client(), headers.authorization(), builder.build());
   }

   @PatchMapping("/{id}")
   VideoDTO update(HttpServletRequest request, @PathVariable("id") long id,
         @RequestBody ObjectNode body) throws JsonProcessingException
   {
      var headers = headers(request);
      if (!body.has("id")) body.put("id", id);
      var dto = mapper.treeToValue(body, VideoUpdateCommandDTO.class);
      return api.updateRest(headers.client(), headers.authorization(), new VideoId(id), dto);
   }

   private static ClientHeaders headers(HttpServletRequest request)
   {
      return ClientHeaders.from(Collections.list(request.getHeaders("X-Client-Id")),
            Collections.list(request.getHeaders(HttpHeaders.AUTHORIZATION)));
   }

   @ExceptionHandler(ClientDirectory.Unauthorized.class)
   ResponseEntity<Void> unauthorized()
   {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer").build();
   }

   @ExceptionHandler(SecurityException.class)
   @ResponseStatus(HttpStatus.FORBIDDEN)
   void forbidden() {}

   @ExceptionHandler(ClientDirectory.Unavailable.class)
   @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
   void unavailable() {}

   @ExceptionHandler({IllegalArgumentException.class, ConstraintViolationException.class,
         JsonProcessingException.class, HttpMessageNotReadableException.class})
   @ResponseStatus(HttpStatus.BAD_REQUEST)
   void badRequest() {}

   @ExceptionHandler(NoSuchElementException.class)
   @ResponseStatus(HttpStatus.NOT_FOUND)
   void missing() {}
}
