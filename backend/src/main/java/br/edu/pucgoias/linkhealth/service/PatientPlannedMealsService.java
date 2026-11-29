package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.domain.FollowUpRepository;
import br.edu.pucgoias.linkhealth.domain.FollowUpStatus;
import br.edu.pucgoias.linkhealth.domain.MealPlan;
import br.edu.pucgoias.linkhealth.domain.MealPlanRepository;
import br.edu.pucgoias.linkhealth.domain.PlannedMeal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Consulta prescrições publicadas e seus períodos de vigência, sem alterar as versões. */
@Service
public class PatientPlannedMealsService {
    private final FollowUpRepository followUps;
    private final MealPlanRepository plans;
    private final UserAccountService accounts;
    private final PatientAccessService access;

    public PatientPlannedMealsService(FollowUpRepository followUps, MealPlanRepository plans,
            UserAccountService accounts, PatientAccessService access) {
        this.followUps = followUps;
        this.plans = plans;
        this.accounts = accounts;
        this.access = access;
    }

    public List<PlannedMeal> list(UUID patientId) {
        access.ensureCanAccess(patientId);
        accounts.requirePatient(patientId);
        return followUps.findByPatientId(patientId).stream()
                .filter(f -> f.status() == FollowUpStatus.ATIVO)
                .flatMap(f -> plans.findByFollowUpId(f.id()).stream())
                .filter(MealPlan::active).flatMap(p -> p.meals().stream())
                .sorted(Comparator.comparing(PlannedMeal::time).thenComparing(PlannedMeal::id)).toList();
    }

    public record Version(MealPlan plan, Instant end) {}

    public List<Version> versions(UUID patientId) {
        access.ensureCanAccess(patientId);
        accounts.requirePatient(patientId);
        return followUps.findByPatientId(patientId).stream()
                .flatMap(f -> plans.findByFollowUpId(f.id()).stream()
                        .filter(MealPlan::published)
                        .map(p -> new Version(p, earlier(p.validUntil(), f.endedAt()))))
                .toList();
    }

    /** A última versão vigente no dia define o plano do diário; versões substituídas ficam intactas. */
    public Optional<MealPlan> onDay(List<Version> versions, LocalDate day, ZoneId zone) {
        Instant start = day.atStartOfDay(zone).toInstant();
        Instant end = day.plusDays(1).atStartOfDay(zone).toInstant();
        return versions.stream()
                .filter(v -> v.plan().publishedAt() != null && v.plan().publishedAt().isBefore(end)
                        && (v.end() == null
                            || (v.end().isAfter(start) && v.end().isAfter(v.plan().publishedAt()))))
                .max(Comparator.comparing((Version v) -> v.plan().publishedAt())
                        .thenComparing(v -> v.end() == null ? Instant.MAX : v.end())
                        .thenComparing(v -> v.plan().id()))
                .map(Version::plan);
    }

    /** Gera também dias sem registros, sem depender de uma tarefa executada à meia-noite. */
    public Set<LocalDate> dates(List<Version> versions, LocalDate today, ZoneId zone) {
        Set<LocalDate> dates = new TreeSet<>();
        for (Version version : versions) {
            if (version.plan().publishedAt() == null) continue;
            LocalDate first = version.plan().publishedAt().atZone(zone).toLocalDate();
            LocalDate last = version.end() == null
                    ? today : version.end().minusNanos(1).atZone(zone).toLocalDate();
            if (last.isAfter(today)) last = today;
            for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) dates.add(date);
        }
        return dates;
    }

    public Optional<PlannedMeal> referenced(List<Version> versions, UUID id) {
        if (id == null) return Optional.empty();
        return versions.stream().flatMap(v -> v.plan().meals().stream())
                .filter(m -> m.id().equals(id)).findFirst();
    }

    public PlannedMeal forCompletion(UUID patientId, UUID mealId, LocalDate date) {
        List<Version> versions = versions(patientId);
        PlannedMeal supplied = referenced(versions, mealId)
                .orElseThrow(() -> new InvalidRequestException("A refeição não pertence a este paciente."));
        List<PlannedMeal> expected = onDay(versions, date, RecordDates.zone(RecordDates.DEFAULT_ZONE))
                .map(MealPlan::meals).orElse(List.of());
        return expected.stream().filter(m -> m.logicalId().equals(supplied.logicalId())).findFirst()
                .orElseThrow(() -> new InvalidRequestException(
                        "A refeição não faz parte do plano deste dia. Atualize a tela."));
    }

    private Instant earlier(Instant first, Instant second) {
        if (first == null) return second;
        if (second == null) return first;
        return first.isBefore(second) ? first : second;
    }
}
