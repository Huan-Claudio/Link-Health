package br.edu.pucgoias.linkhealth.infrastructure.postgres;

import br.edu.pucgoias.linkhealth.domain.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Repository;

@Repository
@Profile("postgres")
public class PostgresInvitationAcceptanceNoticeRepository implements InvitationAcceptanceNoticeRepository {
    private final JdbcTemplate jdbc;
    public PostgresInvitationAcceptanceNoticeRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private final RowMapper<InvitationAcceptanceNotice> mapper=(r,index)->new InvitationAcceptanceNotice(
            r.getObject("id",UUID.class),r.getObject("follow_up_id",UUID.class),r.getObject("nutritionist_id",UUID.class),
            r.getObject("patient_id",UUID.class),r.getTimestamp("accepted_at").toInstant(),
            r.getTimestamp("acknowledged_at")==null?null:r.getTimestamp("acknowledged_at").toInstant());
    public void create(InvitationAcceptanceNotice n) {
        jdbc.update("insert into invitation_acceptance_notices values(?,?,?,?,?,?) on conflict(follow_up_id) do nothing",
                n.id(),n.followUpId(),n.nutritionistId(),n.patientId(),Timestamp.from(n.acceptedAt()),
                n.acknowledgedAt()==null?null:Timestamp.from(n.acknowledgedAt()));
    }
    public Optional<InvitationAcceptanceNotice> find(UUID id) {
        return jdbc.query("select * from invitation_acceptance_notices where id=?",mapper,id).stream().findFirst();
    }
    public List<InvitationAcceptanceNotice> pending(UUID id) {
        return jdbc.query("select * from invitation_acceptance_notices where nutritionist_id=? and acknowledged_at is null order by accepted_at,id limit 100",mapper,id);
    }
    public void acknowledge(UUID id,UUID nutritionistId,Instant at) {
        jdbc.update("update invitation_acceptance_notices set acknowledged_at=? where id=? and nutritionist_id=? and acknowledged_at is null",Timestamp.from(at),id,nutritionistId);
    }
    public void dismissPending(UUID id,Instant at) {
        jdbc.update("update invitation_acceptance_notices set acknowledged_at=? where nutritionist_id=? and acknowledged_at is null",Timestamp.from(at),id);
    }
}
