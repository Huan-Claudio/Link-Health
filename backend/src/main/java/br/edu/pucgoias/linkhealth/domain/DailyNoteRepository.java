package br.edu.pucgoias.linkhealth.domain;
import java.util.List;
import java.util.UUID;
public interface DailyNoteRepository {
    List<DailyNote> findByPatientId(UUID patientId);
    DailyNote save(DailyNote note);
}
