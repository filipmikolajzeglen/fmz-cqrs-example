package com.filipmikolajzeglen.example;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;

import com.filipmikolajzeglen.security.ClientDirectory;
import io.grpc.*;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("client-api")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
final class ExampleGrpcServer implements AutoCloseable
{
   private static final Metadata.Key<String> CLIENT = Metadata.Key.of("x-client-id", Metadata.ASCII_STRING_MARSHALLER);
   private static final Metadata.Key<String> AUTH = Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
   static final Context.Key<ClientHeaders> HEADERS = Context.key("fmz-client-headers");
   private final Server server;

   ExampleGrpcServer(ExampleEntityApi api, @Value("${fmz.grpc.port}") int port) throws IOException
   {
      server = NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", port))
            .addService(new ExampleEntityGrpcService(api))
            .intercept(new HeaderInterceptor())
            .build().start();
   }

   int port()
   {
      return server.getPort();
   }

   @Override
   public void close()
   {
      server.shutdown();
      try
      {
         if (!server.awaitTermination(5, TimeUnit.SECONDS)) server.shutdownNow();
      }
      catch (InterruptedException stopped)
      {
         server.shutdownNow();
         Thread.currentThread().interrupt();
      }
   }

   private static final class HeaderInterceptor implements ServerInterceptor
   {
      @Override
      public <Q, R> ServerCall.Listener<Q> interceptCall(ServerCall<Q, R> call, Metadata metadata, ServerCallHandler<Q, R> next)
      {
         ClientHeaders credentials;
         try
         {
            credentials = ClientHeaders.from(metadata.getAll(CLIENT), metadata.getAll(AUTH));
         }
         catch (ClientDirectory.Unauthorized missing)
         {
            call.close(Status.UNAUTHENTICATED, new Metadata());
            return new ServerCall.Listener<>() {};
         }
         return Contexts.interceptCall(Context.current().withValue(HEADERS, credentials), call, metadata, next);
      }
   }
}
