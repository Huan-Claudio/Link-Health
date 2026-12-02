package br.edu.pucgoias.linkhealth.api.record;

import br.edu.pucgoias.linkhealth.domain.DailyNote;
import br.edu.pucgoias.linkhealth.service.DailyNoteService;
import br.edu.pucgoias.linkhealth.service.MealRecordService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/patients/{patientId}")
public class DailyMealsController {
    private final MealRecordService meals;
    private final DailyNoteService notes;

    public DailyMealsController(MealRecordService meals, DailyNoteService notes) {
        this.meals = meals;
        this.notes = notes;
    }

    public record Completion(@NotNull UUID plannedMealId, LocalDate date, @NotNull Boolean completed) {}
    public record Note(LocalDate date, @NotNull @Size(max = 500) String notes) {}

    @PostMapping("/meal-completions")
    public MealRecordResponse complete(@PathVariable UUID patientId, @Valid @RequestBody Completion request) {
        return MealRecordResponse.from(meals.complete(patientId, request.plannedMealId(), request.date(), request.completed()));
    }

    @GetMapping("/daily-notes")
    public List<DailyNote> notes(@PathVariable UUID patientId) {
        return notes.list(patientId);
    }

    @PostMapping("/daily-notes")
    public DailyNote save(@PathVariable UUID patientId, @Valid @RequestBody Note request) {
        return notes.save(patientId, request.date(), request.notes());
    }
}
