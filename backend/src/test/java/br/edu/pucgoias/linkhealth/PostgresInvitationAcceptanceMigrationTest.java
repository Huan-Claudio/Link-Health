package br.edu.pucgoias.linkhealth;
import static org.junit.jupiter.api.Assertions.*;
import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

@EnabledIfEnvironmentVariable(named="LINK_HEALTH_TEST_DB_URL",matches=".+")
class PostgresInvitationAcceptanceMigrationTest {
    @Test void migrationPreservesActiveLinksAndDoesNotNotifyOldAcceptances() throws Exception {
        try(var c=DriverManager.getConnection(System.getenv("LINK_HEALTH_TEST_DB_URL"),System.getenv("LINK_HEALTH_TEST_DB_USERNAME"),System.getenv("LINK_HEALTH_TEST_DB_PASSWORD"))) {
            String schema="acceptances_"+UUID.randomUUID().toString().replace("-","");c.createStatement().execute("create schema "+schema);c.setSchema(schema);
            var ds=new SingleConnectionDataSource(c,true);var jdbc=new JdbcTemplate(ds);
            Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema).target("17").load().migrate();
            UUID p=UUID.randomUUID(),n=UUID.randomUUID(),f=UUID.randomUUID();
            jdbc.update("insert into user_accounts values(?,'Paciente',null,'p@example.org',null,'hash','PACIENTE',now()),(?,'Nutricionista',null,'n@example.org',null,'hash','NUTRICIONISTA',now())",p,n);
            jdbc.update("insert into patients(user_id,cpf) values(?,'12345678900')",p);
            jdbc.update("insert into nutritionists(user_id,professional_registration) values(?,'CRN-123')",n);
            jdbc.update("insert into follow_ups(id,nutritionist_id,patient_id,status,invited_at) values(?,?,?,'ATIVO',now())",f,n,p);
            String before=jdbc.queryForObject("select to_jsonb(f)::text from follow_ups f",String.class);
            Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema).load().migrate();
            assertEquals(before,jdbc.queryForObject("select to_jsonb(f)::text from follow_ups f",String.class));
            assertEquals(0,jdbc.queryForObject("select count(*) from invitation_acceptance_notices",Integer.class));
        }
    }
}
