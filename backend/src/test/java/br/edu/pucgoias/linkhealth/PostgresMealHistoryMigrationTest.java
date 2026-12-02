package br.edu.pucgoias.linkhealth;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** Aplica V15 sobre dados V14 em um schema exclusivo; nunca remove schemas ou tabelas. */
@EnabledIfEnvironmentVariable(named="LINK_HEALTH_TEST_DB_URL",matches=".+")
class PostgresMealHistoryMigrationTest {
    @Test void migrationPreservesLegacyRowsAndBackfillsOnlyKnownIdentitiesAndCurrentCoverage() throws Exception {
        var connection=DriverManager.getConnection(System.getenv("LINK_HEALTH_TEST_DB_URL"),
                System.getenv("LINK_HEALTH_TEST_DB_USERNAME"),System.getenv("LINK_HEALTH_TEST_DB_PASSWORD"));
        try(connection) {
            String schema="etapa4_"+UUID.randomUUID().toString().replace("-","");
            connection.createStatement().execute("create schema "+schema);
            connection.setSchema(schema);
            var datasource=new SingleConnectionDataSource(connection,true);
            var jdbc=new JdbcTemplate(datasource);
            Flyway.configure().dataSource(datasource).schemas(schema).defaultSchema(schema).target("14").load().migrate();
            UUID p=UUID.randomUUID(),n=UUID.randomUUID(),link=UUID.randomUUID(),active=UUID.randomUUID(),
                    old=UUID.randomUUID(),meal=UUID.randomUUID(),record=UUID.randomUUID(),note=UUID.randomUUID();
            jdbc.update("insert into user_accounts values(?, 'Paciente antigo', null, 'patient@example.org', null, 'hash-fixture', 'PACIENTE', now())",p);
            jdbc.update("insert into user_accounts values(?, 'Nutri antigo', null, 'nutri@example.org', null, 'hash-fixture', 'NUTRICIONISTA', now())",n);
            jdbc.update("insert into patients(user_id,cpf) values(?,'12345678900')",p);
            jdbc.update("insert into nutritionists(user_id,professional_registration) values(?,'CRN-123')",n);
            jdbc.update("insert into follow_ups(id,nutritionist_id,patient_id,status,invited_at) values(?,?,?,'ATIVO',now())",link,n,p);
            jdbc.update("insert into meal_plans(id,follow_up_id,active,published) values(?,?,true,true),(?,?,false,true)",active,link,old,link);
            jdbc.update("insert into planned_meals values(?,?,'Café antigo','08:00:00',0)",meal,active);
            jdbc.update("insert into meal_plan_items values(?,?,'Pão antigo',0)",UUID.randomUUID(),meal);
            jdbc.update("insert into meal_records values(?,?,?,'Café antigo','2020-01-01T15:00:00Z','Observação antiga',now(),now())",record,p,meal);
            jdbc.update("insert into meal_records values(?,?,null,'Anotação do dia','2020-01-01T15:00:00Z','Anotação antiga',now(),now())",note,p);
            String before=jdbc.queryForObject("select jsonb_agg(to_jsonb(r) order by id)::text from meal_records r",String.class);
            Flyway.configure().dataSource(datasource).schemas(schema).defaultSchema(schema).load().migrate();
            assertEquals(before,jdbc.queryForObject("select jsonb_agg(to_jsonb(r)-'logical_meal_id'-'completed' order by id)::text from meal_records r",String.class));
            assertEquals(meal,jdbc.queryForObject("select logical_id from planned_meals where id=?",UUID.class,meal));
            assertEquals(meal,jdbc.queryForObject("select logical_meal_id from meal_records where id=?",UUID.class,record));
            assertNull(jdbc.queryForObject("select logical_meal_id from meal_records where id=?",UUID.class,note));
            assertEquals(2,jdbc.queryForObject("select count(*) from meal_records where completed",Integer.class));
            assertNotNull(jdbc.queryForObject("select published_at from meal_plans where id=?",java.sql.Timestamp.class,active));
            assertNull(jdbc.queryForObject("select published_at from meal_plans where id=?",java.sql.Timestamp.class,old));
            assertEquals(0,jdbc.queryForObject("select count(*) from patient_daily_notes",Integer.class));
        }
    }
}
