package br.edu.pucgoias.linkhealth.infrastructure.postgres;

import br.edu.pucgoias.linkhealth.domain.MobileSessionRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("postgres")
public class PostgresMobileSessionRepository implements MobileSessionRepository {
    private final JdbcTemplate jdbc;
    public PostgresMobileSessionRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void save(Stored s) {
        jdbc.update("INSERT INTO mobile_sessions(token_hash, account_id, expires_at) VALUES (?, ?, ?)",
                s.tokenHash(), s.accountId(), Timestamp.from(s.expiresAt()));
    }
    public Optional<Stored> find(String hash) {
        return jdbc.query("SELECT account_id, expires_at FROM mobile_sessions WHERE token_hash = ?",
                (rs, n) -> new Stored(hash, rs.getObject("account_id", UUID.class),
                        rs.getTimestamp("expires_at").toInstant()), hash).stream().findFirst();
    }
    public void delete(String hash) { jdbc.update("DELETE FROM mobile_sessions WHERE token_hash = ?", hash); }
    public void deleteByAccount(UUID id) { jdbc.update("DELETE FROM mobile_sessions WHERE account_id = ?", id); }
    public void deleteExpired(Instant now) { jdbc.update("DELETE FROM mobile_sessions WHERE expires_at <= ?", Timestamp.from(now)); }
}
