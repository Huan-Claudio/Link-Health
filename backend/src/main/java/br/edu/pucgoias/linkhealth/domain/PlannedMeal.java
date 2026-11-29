package br.edu.pucgoias.linkhealth.domain;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record PlannedMeal(UUID id, String name, LocalTime time, List<MealItem> items, UUID logicalId) {
    public PlannedMeal(UUID id, String name, LocalTime time, List<MealItem> items) {
        this(id, name, time, items, id);
    }
    public PlannedMeal {
        items = List.copyOf(items);
        if (logicalId == null) logicalId = id;
    }
}
