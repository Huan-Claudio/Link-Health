package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.record.DailyMealResponse;
import br.edu.pucgoias.linkhealth.domain.DailyNote;
import br.edu.pucgoias.linkhealth.domain.MealItem;
import br.edu.pucgoias.linkhealth.domain.MealPlan;
import br.edu.pucgoias.linkhealth.domain.MealRecord;
import br.edu.pucgoias.linkhealth.domain.MealRecordRepository;
import br.edu.pucgoias.linkhealth.domain.PlannedMeal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Combina versões imutáveis do plano, marcações por dia e anotações, sem reescrever dias antigos. */
@Service
public class MealHistoryService {
    private final PatientPlannedMealsService plans;
    private final MealRecordRepository records;
    private final DailyNoteService dailyNotes;
    private final Clock clock;

    public MealHistoryService(PatientPlannedMealsService plans, MealRecordRepository records,
            DailyNoteService dailyNotes, Clock clock) {
        this.plans = plans;
        this.records = records;
        this.dailyNotes = dailyNotes;
        this.clock = clock;
    }

    public record Day(List<DailyMealResponse> meals, String notes, boolean planKnown, int plannedCount) {
        public long completedCount() {
            return meals.stream().filter(DailyMealResponse::completed).count();
        }
    }

    public Map<LocalDate, Day> history(UUID patientId, ZoneId zone) {
        var versions = plans.versions(patientId);
        List<MealRecord> all = mealRecords(patientId);
        Set<LocalDate> dates = plans.dates(versions, LocalDate.now(clock.withZone(zone)), zone);
        for (MealRecord record : all) dates.add(record.consumedAt().atZone(zone).toLocalDate());
        Map<LocalDate, String> notes = new HashMap<>();
        for (DailyNote note : dailyNotes.list(patientId)) {
            dates.add(note.date());
            notes.put(note.date(), note.notes());
        }
        Map<LocalDate, Day> result = new TreeMap<>();
        for (LocalDate date : dates) {
            result.put(date, day(versions, all, date, zone, notes.getOrDefault(date, "")));
        }
        return result;
    }

    public Day day(UUID patientId, LocalDate date, ZoneId zone) {
        var versions = plans.versions(patientId);
        String note = dailyNotes.list(patientId).stream().filter(n -> n.date().equals(date))
                .map(DailyNote::notes).findFirst().orElse("");
        return day(versions, mealRecords(patientId), date, zone, note);
    }

    private List<MealRecord> mealRecords(UUID patientId) {
        return records.findByPatientId(patientId).stream().filter(r -> !DailyNoteService.legacyNote(r)).toList();
    }

    private Day day(List<PatientPlannedMealsService.Version> versions, List<MealRecord> all,
            LocalDate date, ZoneId zone, String annotation) {
        List<MealRecord> entries = all.stream()
                .filter(r -> r.consumedAt().atZone(zone).toLocalDate().equals(date))
                .sorted(Comparator.comparing(MealRecord::updatedAt).thenComparing(MealRecord::id)).toList();
        Map<UUID, MealRecord> byMeal = new LinkedHashMap<>();
        for (MealRecord record : entries) {
            UUID logicalId = record.logicalMealId() != null ? record.logicalMealId()
                    : plans.referenced(versions, record.mealPlanItemId()).map(PlannedMeal::logicalId).orElse(record.id());
            byMeal.put(logicalId, record);
        }
        var plan = plans.onDay(versions, date, zone);
        List<PlannedMeal> expected = plan.map(MealPlan::meals).orElse(List.of());
        List<DailyMealResponse> meals = new ArrayList<>();
        for (PlannedMeal meal : expected) meals.add(response(meal, byMeal.remove(meal.logicalId())));

        // Registros avulsos, refeições removidas e dados legados não são descartados.
        for (MealRecord record : byMeal.values()) {
            PlannedMeal source = plans.referenced(versions, record.mealPlanItemId()).orElse(null);
            meals.add(new DailyMealResponse(record.mealPlanItemId(), record.logicalMealId(), record.mealName(),
                    source == null ? record.consumedAt().atZone(zone).toLocalTime() : source.time(),
                    source == null ? List.of() : foods(source), record.completed(), record.notes()));
        }
        StringBuilder notes = new StringBuilder(annotation);
        for (MealRecord record : entries) {
            if (record.notes() == null || record.notes().isBlank()) continue;
            if (!notes.isEmpty()) notes.append('\n');
            notes.append(record.mealName()).append(": ").append(record.notes());
        }
        return new Day(List.copyOf(meals), notes.toString(), plan.isPresent(), expected.size());
    }

    private DailyMealResponse response(PlannedMeal meal, MealRecord record) {
        return new DailyMealResponse(meal.id(), meal.logicalId(), meal.name(), meal.time(), foods(meal),
                record != null && record.completed(), record == null ? null : record.notes());
    }

    private List<String> foods(PlannedMeal meal) {
        return meal.items().stream().map(MealItem::description).toList();
    }
}
