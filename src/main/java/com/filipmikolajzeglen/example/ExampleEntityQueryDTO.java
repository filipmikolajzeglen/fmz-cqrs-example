package com.filipmikolajzeglen.example;

import java.util.List;

import com.filipmikolajzeglen.cqrs.core.Query;
import lombok.Builder;
import lombok.Getter;
import lombok.Singular;

@Getter
@Builder(setterPrefix = "with")
public final class ExampleEntityQueryDTO extends Query<ExampleEntityDTO>
{
   private final Long id;
   private final Boolean active;
   @Singular
   private final List<ExampleEntityColumn> columns;
}
