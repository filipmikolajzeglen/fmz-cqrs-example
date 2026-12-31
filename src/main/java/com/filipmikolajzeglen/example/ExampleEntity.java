package com.filipmikolajzeglen.example;

import java.util.Objects;

import com.filipmikolajzeglen.values.Input;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;

@Entity
@Getter
@Table(check = @CheckConstraint(constraint = "minutes > 0 and length(trim(label)) > 0"))
public class ExampleEntity
{
   @Id
   @GeneratedValue(strategy = GenerationType.IDENTITY)
   private Long id;
   @Version
   private Long version;
   @Column(nullable = false)
   @Convert(converter = ExampleLabelConverter.class)
   private ExampleLabel label;
   @Column(nullable = false)
   @Convert(converter = ExampleMinutesConverter.class)
   private ExampleMinutes minutes;
   @Column(nullable = false)
   private Boolean active;
   private String description;

   protected ExampleEntity() {}

   ExampleEntity(ExampleLabel label, ExampleMinutes minutes, boolean active)
   {
      this.label = Objects.requireNonNull(label);
      this.minutes = Objects.requireNonNull(minutes);
      this.active = active;
   }

   void update(Input<ExampleLabel> label, Input<ExampleMinutes> minutes, Input<Boolean> active, Input<String> description)
   {
      var newLabel = label.orNotNull(this.label);
      var newMinutes = minutes.orNotNull(this.minutes);
      var newActive = active.orNotNull(this.active);
      this.label = newLabel;
      this.minutes = newMinutes;
      this.active = newActive;
      description.ifSupplied(value -> this.description = value);
   }
}
