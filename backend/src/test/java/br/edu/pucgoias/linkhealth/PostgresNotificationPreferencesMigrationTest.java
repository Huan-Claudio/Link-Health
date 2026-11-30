package br.edu.pucgoias.linkhealth;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

@EnabledIfEnvironmentVariable(named="LINK_HEALTH_TEST_DB_URL",matches=".+")
class PostgresNotificationPreferencesMigrationTest {
    @Test void v17PreservesAccountsAndKeepsPreferenceUniqueAndOwned() throws Exception {
        try(var connection=DriverManager.getConnection(System.getenv("LINK_HEALTH_TEST_DB_URL"),
                System.getenv("LINK_HEALTH_TEST_DB_USERNAME"),System.getenv("LINK_HEALTH_TEST_DB_PASSWORD"))) {
            String schema="notifications_"+UUID.randomUUID().toString().replace("-","");
            connection.createStatement().execute("create schema "+schema);connection.setSchema(schema);
            var dataSource=new SingleConnectionDataSource(connection,true);var jdbc=new JdbcTemplate(dataSource);
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("16").load().migrate();
            UUID patient=UUID.randomUUID();
            jdbc.update("insert into user_accounts values(?,'Paciente anterior',null,'patient@example.org',null,'hash-fixture','PACIENTE',now())",patient);
            jdbc.update("insert into patients(user_id,cpf) values(?,'12345678900')",patient);
            String before=jdbc.queryForObject("select to_jsonb(u)::text from user_accounts u",String.class);
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
            assertEquals(before,jdbc.queryForObject("select to_jsonb(u)::text from user_accounts u",String.class));
            assertEquals(0,jdbc.queryForObject("select count(*) from notification_preferences",Integer.class));
            jdbc.update("insert into notification_preferences values(?,false,now())",patient);
            assertThrows(DataIntegrityViolationException.class,()->jdbc.update("insert into notification_preferences values(?,true,now())",patient));
            assertThrows(DataIntegrityViolationException.class,()->jdbc.update("insert into notification_preferences values(?,true,now())",UUID.randomUUID()));
            assertFalse(jdbc.queryForObject("select enabled from notification_preferences where user_id=?",Boolean.class,patient));
        }
    }
}
