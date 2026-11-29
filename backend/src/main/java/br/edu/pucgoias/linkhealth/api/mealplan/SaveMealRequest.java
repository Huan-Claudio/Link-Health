package br.edu.pucgoias.linkhealth.api.mealplan;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
public record SaveMealRequest(UUID mealId, @NotBlank @Size(max=50) String name, @NotNull LocalTime time,
        @NotEmpty @Size(max=100) List<@Valid Item> items) {
    public record Item(UUID id, @NotBlank @Size(max=150) String description) {}
}
