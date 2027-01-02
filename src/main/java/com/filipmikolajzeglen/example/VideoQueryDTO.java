package com.filipmikolajzeglen.example;

import java.util.List;

import com.filipmikolajzeglen.cqrs.core.Query;
import com.filipmikolajzeglen.values.Input;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.jackson.Jacksonized;

@Getter
@Jacksonized
@Builder(setterPrefix = "with")
public final class VideoQueryDTO extends Query<VideoDTO>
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
   private final Input<List<VideoColumn>> columns = Input.omitted();

   private VideoQueryDTO(@NonNull Input<VideoId> id, @NonNull Input<Boolean> active,
         @NonNull Input<VideoDuration> duration, @NonNull Input<VideoDuration> maxDuration,
         @NonNull Input<List<VideoColumn>> columns)
   {
      this.id = id;
      this.active = active;
      this.duration = duration;
      this.maxDuration = maxDuration;
      this.columns = columns.map(List::copyOf);
   }
}
