package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.api.error.ResourceNotFoundException;
import br.edu.pucgoias.linkhealth.domain.MealRecord;
import br.edu.pucgoias.linkhealth.domain.MealRecordRepository;
import br.edu.pucgoias.linkhealth.domain.PatientRecordLock;
import br.edu.pucgoias.linkhealth.domain.PlannedMeal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MealRecordService {

    private final MealRecordRepository repository;
    private final UserAccountService accounts;
    private final PatientAccessService access;
    private final PatientPlannedMealsService plannedMeals;
    private final PatientRecordLock lock;
    private final Clock clock;

    public MealRecordService(MealRecordRepository repository, UserAccountService accounts,
            PatientAccessService access, PatientPlannedMealsService plannedMeals, PatientRecordLock lock, Clock clock) {
        this.repository = repository;
        this.accounts = accounts;
        this.access = access;
        this.plannedMeals = plannedMeals;
        this.lock = lock;
        this.clock = clock;
    }

    public List<MealRecord> list(UUID patientId) {
        access.ensureCanAccess(patientId);
        accounts.requirePatient(patientId);
        return repository.findByPatientId(patientId);
    }

    @Transactional
    public synchronized MealRecord create(
            UUID patientId,
            UUID mealPlanItemId,
            String mealName,
            Instant consumedAt,
            String notes) {
        prepareWrite(patientId);
        PlannedMeal linked = mealPlanItemId == null ? null : plannedMeals.list(patientId).stream()
                .filter(m -> m.id().equals(mealPlanItemId)).findFirst().orElse(null);
        if (mealPlanItemId != null && linked == null) {
            throw new InvalidRequestException("A refeição informada não pertence a um plano ativo deste paciente.");
        }
        Instant now = clock.instant();
        Instant effectiveConsumedAt = defaultToNow(consumedAt);
        if (linked != null) plannedMeals.forCompletion(patientId, mealPlanItemId,
                effectiveConsumedAt.atZone(RecordDates.zone(RecordDates.DEFAULT_ZONE)).toLocalDate());
        requireUniqueCompletion(patientId, null, linked == null ? null : linked.logicalId(), effectiveConsumedAt);
        MealRecord record = new MealRecord(
                UUID.randomUUID(), patientId, mealPlanItemId, mealName.trim(), effectiveConsumedAt,
                trimToNull(notes), now, now, linked == null ? null : linked.logicalId(), true);
        return repository.save(record);
    }

    @Transactional
    public synchronized MealRecord update(
            UUID patientId,
            UUID recordId,
            String mealName,
            Instant consumedAt,
            String notes) {
        prepareWrite(patientId);
        if (mealName == null && consumedAt == null && notes == null) {
            throw new InvalidRequestException("Informe ao menos um campo para atualizar a refeição.");
        }

        MealRecord current = find(patientId, recordId);
        if (consumedAt != null && current.mealPlanItemId() != null) {
            plannedMeals.forCompletion(patientId, current.mealPlanItemId(),
                    consumedAt.atZone(RecordDates.zone(RecordDates.DEFAULT_ZONE)).toLocalDate());
        }
        requireUniqueCompletion(patientId, recordId, current.logicalMealId(),
                consumedAt == null ? current.consumedAt() : consumedAt);
        MealRecord updated = new MealRecord(
                current.id(), current.patientId(), current.mealPlanItemId(),
                mealName == null ? current.mealName() : mealName.trim(),
                consumedAt == null ? current.consumedAt() : consumedAt,
                notes == null ? current.notes() : trimToNull(notes),
                current.createdAt(), clock.instant(), current.logicalMealId(), current.completed());
        return repository.save(updated);
    }

    @Transactional
    public synchronized void delete(UUID patientId, UUID recordId) {
        prepareWrite(patientId);
        repository.delete(find(patientId, recordId));
    }

    private void prepareWrite(UUID patientId) {
        access.ensureCanWriteRecords(patientId);
        accounts.requirePatient(patientId);
        lock.lock(patientId);
    }

    private void requireUniqueCompletion(UUID patientId, UUID ignoredId, UUID plannedMealId, Instant consumedAt) {
        if (plannedMealId == null) return;
        var zone = RecordDates.zone(RecordDates.DEFAULT_ZONE);
        var day = consumedAt.atZone(zone).toLocalDate();
        if (repository.findByPatientId(patientId).stream().anyMatch(r -> !r.id().equals(ignoredId)
                && plannedMealId.equals(r.logicalMealId()) && r.consumedAt().atZone(zone).toLocalDate().equals(day))) {
            throw new InvalidRequestException("Esta refeição do plano já foi marcada como realizada neste dia.");
        }
    }

    private MealRecord find(UUID patientId, UUID recordId) {
        return repository.findByIdAndPatientId(recordId, patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Registro de refeição não encontrado."));
    }

    private Instant defaultToNow(Instant value) {
        return value == null ? clock.instant() : value;
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Define o estado, sem alternar nem apagar observacoes. Repetir o mesmo envio e idempotente. */
    @Transactional
    public synchronized MealRecord complete(UUID patientId, UUID plannedMealId, LocalDate requestedDay, boolean completed) {
        prepareWrite(patientId);
        var zone = RecordDates.zone(RecordDates.DEFAULT_ZONE);
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate day = requestedDay == null ? today : requestedDay;
        if (day.isAfter(today)) throw new InvalidRequestException("A refeição não pode ser marcada em um dia futuro.");
        PlannedMeal meal = plannedMeals.forCompletion(patientId, plannedMealId, day);
        MealRecord current = repository.findByPatientId(patientId).stream()
                .filter(r -> meal.logicalId().equals(r.logicalMealId()) && r.consumedAt().atZone(zone).toLocalDate().equals(day))
                .max(Comparator.comparing(MealRecord::updatedAt).thenComparing(MealRecord::id)).orElse(null);
        Instant now = clock.instant();
        if (current != null) {
            return repository.save(new MealRecord(current.id(), patientId, current.mealPlanItemId(), current.mealName(),
                    current.consumedAt(), current.notes(), current.createdAt(), now, meal.logicalId(), completed));
        }
        Instant consumed = day.equals(today) ? now : day.atTime(12, 0).atZone(zone).toInstant();
        return repository.save(new MealRecord(UUID.randomUUID(), patientId, meal.id(), meal.name(), consumed,
                null, now, now, meal.logicalId(), completed));
    }
}
