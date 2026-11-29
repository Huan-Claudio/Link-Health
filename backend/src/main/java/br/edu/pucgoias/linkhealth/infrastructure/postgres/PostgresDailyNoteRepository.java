package br.edu.pucgoias.linkhealth.infrastructure.postgres;

import br.edu.pucgoias.linkhealth.domain.DailyNote;
import br.edu.pucgoias.linkhealth.domain.DailyNoteRepository;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("postgres")
public class PostgresDailyNoteRepository implements DailyNoteRepository {
    private final JdbcTemplate jdbc;

    public PostgresDailyNoteRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<DailyNote> findByPatientId(UUID patientId) {
        return jdbc.query("select record_date, notes, updated_at from patient_daily_notes "
                        + "where patient_id = ? order by record_date desc",
                (row, index) -> new DailyNote(patientId, row.getObject(1, LocalDate.class),
                        row.getString(2), row.getTimestamp(3).toInstant()), patientId);
    }

    @Override
    public DailyNote save(DailyNote note) {
        jdbc.update("insert into patient_daily_notes(patient_id, record_date, notes, updated_at) values (?, ?, ?, ?) "
                        + "on conflict(patient_id, record_date) do update set notes = excluded.notes, updated_at = excluded.updated_at",
                note.patientId(), note.date(), note.notes(), Timestamp.from(note.updatedAt()));
        return note;
    }
}
