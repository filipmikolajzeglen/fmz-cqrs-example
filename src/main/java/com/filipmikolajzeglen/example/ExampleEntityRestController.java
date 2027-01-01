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
@RequestMapping("/entities")
final class ExampleEntityRestController
{
   private final ExampleEntityApi api;
   private final ObjectMapper mapper;

   ExampleEntityRestController(ExampleEntityApi api, ObjectMapper mapper)
   {
      this.api = api;
      this.mapper = mapper;
   }

   @PostMapping
   @ResponseStatus(HttpStatus.CREATED)
   ExampleEntityDTO create(HttpServletRequest request, @RequestBody ExampleEntityCreateCommandDTO dto)
   {
      var headers = headers(request);
      return api.createRest(headers.client(), headers.authorization(), dto);
   }

   @GetMapping
   List<ExampleEntityDTO> find(HttpServletRequest request,
         @RequestParam(name = "id", required = false) Long id,
         @RequestParam(name = "active", required = false) Boolean active,
         @RequestParam(name = "minutes", required = false) Integer minutes,
         @RequestParam(name = "columns", required = false) List<ExampleEntityColumn> columns)
   {
      var headers = headers(request);
      // Spring also routes HEAD to @GetMapping. The catalog grants only the declared verb.
      if (!"GET".equals(request.getMethod())) throw new ClientDirectory.Forbidden();
      var builder = ExampleEntityQueryDTO.builder();
      if (id != null) builder.withId(Input.of(new ExampleEntityId(id)));
      if (active != null) builder.withActive(Input.of(active));
      if (minutes != null) builder.withMinutes(Input.of(new ExampleMinutes(minutes)));
      if (columns != null) builder.withColumns(Input.of(columns));
      return api.findRest(headers.client(), headers.authorization(), builder.build());
   }

   @PatchMapping("/{id}")
   ExampleEntityDTO update(HttpServletRequest request, @PathVariable("id") long id,
         @RequestBody ObjectNode body) throws JsonProcessingException
   {
      var headers = headers(request);
      if (!body.has("id")) body.put("id", id);
      var dto = mapper.treeToValue(body, ExampleEntityUpdateCommandDTO.class);
      return api.updateRest(headers.client(), headers.authorization(), new ExampleEntityId(id), dto);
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
