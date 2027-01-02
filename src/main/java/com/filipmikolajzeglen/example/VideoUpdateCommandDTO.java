package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.values.Input;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.jackson.Jacksonized;

@Getter
@Jacksonized
@Builder(setterPrefix = "with")
public final class VideoUpdateCommandDTO extends Command<VideoDTO>
{
   @NonNull
   private final VideoId id;
   @NonNull
   @Builder.Default
   private final Input<@NotBlank String> title = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<@NotNull VideoDuration> duration = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<@NotNull Boolean> active = Input.omitted();
   @NonNull
   @Builder.Default
   private final Input<String> description = Input.omitted();
}
