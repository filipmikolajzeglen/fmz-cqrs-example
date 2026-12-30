package com.filipmikolajzeglen.example;

import com.filipmikolajzeglen.values.Input;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import lombok.Getter;

@Entity
@Getter
public class ExampleEntity
{
   @Id
   @GeneratedValue(strategy = GenerationType.IDENTITY)
   private Long id;
   @Version
   private Long version;
   private String label;
   private Integer minutes;
   private Boolean active;
   private String description;

   protected ExampleEntity() {}

   ExampleEntity(String label, int minutes, boolean active)
   {
      setRequiredFields(label, minutes, active);
   }

   void update(Input<String> label, Input<Integer> minutes, Input<Boolean> active, Input<String> description)
   {
      setRequiredFields(label.orNotNull(this.label), minutes.orNotNull(this.minutes), active.orNotNull(this.active));
      description.ifSupplied(value -> this.description = value);
   }

   private void setRequiredFields(String label, int minutes, boolean active)
   {
      if (label == null || label.isBlank() || minutes <= 0)
      {
         throw new IllegalArgumentException("Expected a label and a positive number of minutes");
      }
      this.label = label.strip();
      this.minutes = minutes;
      this.active = active;
   }
}
