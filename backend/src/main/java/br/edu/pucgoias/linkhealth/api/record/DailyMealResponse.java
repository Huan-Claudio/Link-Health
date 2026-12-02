package br.edu.pucgoias.linkhealth.api.record;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
public record DailyMealResponse(UUID id, UUID logicalId, String name, LocalTime time,
        List<String> foods, boolean completed, String notes) {}
