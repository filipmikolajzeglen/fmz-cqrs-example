package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Access;
import java.util.Collection;
import java.util.List;

import com.filipmikolajzeglen.cqrs.core.AutonomousQuery;
import com.filipmikolajzeglen.cqrs.core.AutonomousQueryContext;
import com.filipmikolajzeglen.cqrs.core.Order;
import com.filipmikolajzeglen.cqrs.core.ResultStrategy;
import com.filipmikolajzeglen.cqrs.persistence.database.DatabaseQuery;
import com.filipmikolajzeglen.cqrs.persistence.database.PropertyBuilder.Getter;
import com.filipmikolajzeglen.values.Input;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.NonNull;

@Builder(setterPrefix = "with")
@Access
public final class VideoQuery extends AutonomousQuery<Video>
{
   @NonNull
   @Builder.Default
   private final Input<@NotNull VideoId> id = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<Boolean> active = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<VideoDuration> duration = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<@NotNull VideoDuration> maxDuration = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<Collection<Getter<Video, ?>>> columns = Input.omitted();

   private VideoQuery(@NonNull Input<VideoId> id, @NonNull Input<Boolean> active,
         @NonNull Input<VideoDuration> duration, @NonNull Input<VideoDuration> maxDuration,
         @NonNull Input<Collection<Getter<Video, ?>>> columns)
   {
      this.id = id;
      this.active = active;
      this.duration = duration;
      this.maxDuration = maxDuration;
      this.columns = columns.map(List::copyOf);
   }

   @Override
   protected <R> R perform(AutonomousQueryContext context, ResultStrategy<Video, R> resultStrategy)
   {
      var query = DatabaseQuery.builder(Video.class)
            .optionally().columns(columns)
            .property(Video::getId).optionally().equalTo(id.map(VideoId::value))
            .property(Video::getDuration).optionally().equalTo(duration)
            .property(Video::getActive).optionally().equalTo(active)
            .orderBy(Video::getTitle, Order.Direction.ASC);

      maxDuration.ifSupplied(limit -> query.withRestriction((cb, root) ->
            cb.lessThanOrEqualTo(root.<VideoDuration>get("duration"), limit)));

      return context.perform(query.build(), resultStrategy);
   }
}
