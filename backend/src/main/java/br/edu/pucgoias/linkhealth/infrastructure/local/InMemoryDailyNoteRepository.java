package br.edu.pucgoias.linkhealth.infrastructure.local;

import br.edu.pucgoias.linkhealth.domain.DailyNote;
import br.edu.pucgoias.linkhealth.domain.DailyNoteRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

@Repository
@Profile("local")
public class InMemoryDailyNoteRepository implements DailyNoteRepository {
    private record Key(UUID patientId, LocalDate date) {}
    private final Map<Key, DailyNote> values = new ConcurrentHashMap<>();

    @Override
    public List<DailyNote> findByPatientId(UUID patientId) {
        return values.values().stream().filter(n -> n.patientId().equals(patientId)).toList();
    }

    @Override
    public DailyNote save(DailyNote note) {
        values.put(new Key(note.patientId(), note.date()), note);
        return note;
    }
}
