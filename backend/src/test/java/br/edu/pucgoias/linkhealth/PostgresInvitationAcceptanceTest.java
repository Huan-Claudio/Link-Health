package br.edu.pucgoias.linkhealth;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import java.util.UUID;

@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named="LINK_HEALTH_TEST_DB_URL",matches=".+")
@TestPropertySource(properties={"spring.datasource.url=${LINK_HEALTH_TEST_DB_URL}",
        "spring.datasource.username=${LINK_HEALTH_TEST_DB_USERNAME}","spring.datasource.password=${LINK_HEALTH_TEST_DB_PASSWORD:}"})
class PostgresInvitationAcceptanceTest extends InvitationAcceptanceContract {
    @Autowired JdbcTemplate jdbc;
    @Test void failedNoticeRollsBackAcceptanceAndAllowsASafeRetry() throws Exception {
        String id=invite(n,p),suffix=UUID.randomUUID().toString().replace("-","");
        String function="reject_notice_"+suffix,trigger="reject_notice_"+suffix;
        jdbc.execute("create function "+function+"() returns trigger language plpgsql as $$ begin raise exception 'Synthetic outbox failure'; end; $$");
        jdbc.execute("create trigger "+trigger+" before insert on invitation_acceptance_notices for each row when (new.follow_up_id = '"+id+"'::uuid) execute function "+function+"()");
        try {
            respond(id,p,true,500);
            assertEquals("PENDENTE",jdbc.queryForObject("select status from follow_ups where id=?",String.class,UUID.fromString(id)));
            assertEquals(0,inbox(n).size());
        } finally { jdbc.execute("drop trigger "+trigger+" on invitation_acceptance_notices");jdbc.execute("drop function "+function+"()"); }
        respond(id,p,true,200);assertEquals(1,inbox(n).size());
    }
}
