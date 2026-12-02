package br.edu.pucgoias.linkhealth.service;
import br.edu.pucgoias.linkhealth.api.error.ForbiddenOperationException;
import br.edu.pucgoias.linkhealth.domain.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Preferencia por conta e somente refeicoes publicadas do proprio paciente autenticado. */
@Service
public class MealReminderService {
    private final NotificationPreferencesRepository preferences;
    private final ClinicalAccessService access;
    private final UserAccountService accounts;
    private final PatientPlannedMealsService plans;
    private final Clock clock;
    private final InvitationAcceptanceNoticeRepository acceptances;
    public MealReminderService(NotificationPreferencesRepository preferences,ClinicalAccessService access,
            UserAccountService accounts,PatientPlannedMealsService plans,Clock clock,InvitationAcceptanceNoticeRepository acceptances) {
        this.preferences=preferences;this.access=access;this.accounts=accounts;this.plans=plans;this.clock=clock;
        this.acceptances=acceptances;
    }
    public record Preference(boolean enabled) {}
    public record Meal(UUID id,UUID logicalId,String name,LocalTime time) {}
    public record Snapshot(UUID patientId,boolean enabled,String zoneId,String revision,List<Meal> meals) {}

    @Transactional(readOnly=true)
    public Preference preference() {
        UUID id=access.current().accountId();accounts.find(id);
        return new Preference(preferences.find(id).map(NotificationPreferences::enabled).orElse(true));
    }
    @Transactional
    public Preference save(boolean enabled) {
        UUID id=access.current().accountId();accounts.find(id);
        preferences.lockAccount(id);
        preferences.save(new NotificationPreferences(id,enabled,clock.instant()));
        if(!enabled)acceptances.dismissPending(id,clock.instant());
        return new Preference(enabled);
    }
    @Transactional(readOnly=true)
    public Snapshot snapshot() {
        var current=access.current();
        if(current.role()!=AccountRole.PACIENTE) throw new ForbiddenOperationException("Lembretes de refeições pertencem ao paciente.");
        UUID id=current.accountId();
        List<Meal> meals=plans.list(id).stream().map(m->new Meal(m.id(),m.logicalId(),m.name(),m.time())).toList();
        return new Snapshot(id,preference().enabled(),RecordDates.DEFAULT_ZONE,revision(meals),meals);
    }
    private String revision(List<Meal> meals) {
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for(Meal meal:meals) digest.update((meal.id()+"|"+meal.logicalId()+"|"+meal.time()+"|"+meal.name()+"\n").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch(java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
