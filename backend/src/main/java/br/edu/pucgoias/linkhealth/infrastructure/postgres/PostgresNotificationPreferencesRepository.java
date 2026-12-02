package br.edu.pucgoias.linkhealth.infrastructure.postgres;
import br.edu.pucgoias.linkhealth.domain.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
@Repository
@Profile("postgres")
public class PostgresNotificationPreferencesRepository implements NotificationPreferencesRepository {
    private final JdbcTemplate jdbc;
    public PostgresNotificationPreferencesRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public void lockAccount(UUID id) {
        jdbc.queryForObject("select id from user_accounts where id=? for update",UUID.class,id);
    }
    public Optional<NotificationPreferences> find(UUID id) {
        return jdbc.query("select enabled, updated_at from notification_preferences where user_id=?",
                (row,index)->new NotificationPreferences(id,row.getBoolean(1),row.getTimestamp(2).toInstant()),id).stream().findFirst();
    }
    public NotificationPreferences save(NotificationPreferences value) {
        jdbc.update("insert into notification_preferences(user_id,enabled,updated_at) values(?,?,?) "
                +"on conflict(user_id) do update set enabled=excluded.enabled,updated_at=excluded.updated_at",
                value.userId(),value.enabled(),Timestamp.from(value.updatedAt()));
        return value;
    }
}
