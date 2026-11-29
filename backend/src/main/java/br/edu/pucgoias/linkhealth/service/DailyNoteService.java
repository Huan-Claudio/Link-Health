package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.domain.DailyNote;
import br.edu.pucgoias.linkhealth.domain.DailyNoteRepository;
import br.edu.pucgoias.linkhealth.domain.MealRecord;
import br.edu.pucgoias.linkhealth.domain.MealRecordRepository;
import br.edu.pucgoias.linkhealth.domain.PatientRecordLock;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DailyNoteService {
    public static final String LEGACY_NAME = "Anotação do dia";
    private final DailyNoteRepository repository;
    private final MealRecordRepository meals;
    private final PatientAccessService access;
    private final UserAccountService accounts;
    private final PatientRecordLock lock;
    private final Clock clock;

    public DailyNoteService(DailyNoteRepository repository, MealRecordRepository meals, PatientAccessService access,
            UserAccountService accounts, PatientRecordLock lock, Clock clock) {
        this.repository = repository;
        this.meals = meals;
        this.access = access;
        this.accounts = accounts;
        this.lock = lock;
        this.clock = clock;
    }

    public static boolean legacyNote(MealRecord record) {
        return record.mealPlanItemId() == null && LEGACY_NAME.equals(record.mealName());
    }

    public List<DailyNote> list(UUID patientId) {
        access.ensureCanAccess(patientId);
        accounts.requirePatient(patientId);
        Map<LocalDate, DailyNote> result = new TreeMap<>(Comparator.reverseOrder());
        var zone = RecordDates.zone(RecordDates.DEFAULT_ZONE);
        meals.findByPatientId(patientId).stream().filter(DailyNoteService::legacyNote)
                .sorted(Comparator.comparing(MealRecord::createdAt).thenComparing(MealRecord::id)).forEach(record -> {
                    LocalDate date = record.consumedAt().atZone(zone).toLocalDate();
                    String old = result.containsKey(date) ? result.get(date).notes() : "";
                    String note = record.notes() == null ? "" : record.notes();
                    result.put(date, new DailyNote(patientId, date, old.isEmpty() ? note : old + "\n" + note,
                            record.updatedAt()));
                });
        // A edição nova substitui a anotação exibida, sem apagar os registros legados.
        for (DailyNote note : repository.findByPatientId(patientId)) result.put(note.date(), note);
        return List.copyOf(result.values());
    }

    @Transactional
    public synchronized DailyNote save(UUID patientId, LocalDate requestedDate, String notes) {
        access.ensureCanWriteRecords(patientId);
        accounts.requirePatient(patientId);
        lock.lock(patientId);
        LocalDate today = LocalDate.now(clock.withZone(RecordDates.zone(RecordDates.DEFAULT_ZONE)));
        LocalDate date = requestedDate == null ? today : requestedDate;
        if (date.isAfter(today)) throw new InvalidRequestException("A anotação não pode ser de um dia futuro.");
        if (notes == null || notes.length() > 500) {
            throw new InvalidRequestException("Use até 500 caracteres na anotação.");
        }
        return repository.save(new DailyNote(patientId, date, notes.trim(), clock.instant()));
    }
}
