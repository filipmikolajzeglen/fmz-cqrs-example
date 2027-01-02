package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.cqrs.core.Command;
import com.filipmikolajzeglen.values.Choice;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.extern.jackson.Jacksonized;

@Getter
@Jacksonized
@Builder(setterPrefix = "with")
public final class VideoCreateCommandDTO extends Command<VideoDTO>
{
   @NonNull
   @NotBlank
   private final String title;
   @NonNull
   private final VideoDuration duration;
   @NonNull
   @Builder.Default
   private final Choice<@NotNull Boolean> active = Choice.useDefault();
}
