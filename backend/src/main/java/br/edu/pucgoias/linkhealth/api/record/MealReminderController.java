package br.edu.pucgoias.linkhealth.api.record;
import br.edu.pucgoias.linkhealth.service.MealReminderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/me")
public class MealReminderController {
    private final MealReminderService service;
    public MealReminderController(MealReminderService service) { this.service=service; }
    public record Request(@NotNull Boolean enabled) {}
    @GetMapping("/notification-preferences")
    public MealReminderService.Preference preferences() { return service.preference(); }
    @PatchMapping("/notification-preferences")
    public MealReminderService.Preference save(@Valid @RequestBody Request request) { return service.save(request.enabled()); }
    @GetMapping("/meal-reminders")
    public MealReminderService.Snapshot snapshot() { return service.snapshot(); }
}
