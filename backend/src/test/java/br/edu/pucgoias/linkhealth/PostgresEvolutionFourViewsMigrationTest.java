package br.edu.pucgoias.linkhealth;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.DriverManager;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/** Migra uma avaliacao real de tres posicoes sem renomear sua lateral ou alterar bytes existentes. */
@EnabledIfEnvironmentVariable(named="LINK_HEALTH_TEST_DB_URL",matches=".+")
class PostgresEvolutionFourViewsMigrationTest {
    @Test void v16PreservesLegacyAssessmentAndEnforcesFourPositionShapeForNewRows() throws Exception {
        try(var connection=DriverManager.getConnection(System.getenv("LINK_HEALTH_TEST_DB_URL"),
                System.getenv("LINK_HEALTH_TEST_DB_USERNAME"),System.getenv("LINK_HEALTH_TEST_DB_PASSWORD"))) {
            String schema="etapa5_"+UUID.randomUUID().toString().replace("-","");
            connection.createStatement().execute("create schema "+schema);connection.setSchema(schema);
            var datasource=new SingleConnectionDataSource(connection,true);var jdbc=new JdbcTemplate(datasource);
            Flyway.configure().dataSource(datasource).schemas(schema).defaultSchema(schema).target("15").load().migrate();
            UUID patient=UUID.randomUUID(),nutri=UUID.randomUUID(),weight=UUID.randomUUID(),assessment=UUID.randomUUID();
            jdbc.update("insert into user_accounts values(?,'Paciente anterior',null,'patient@example.org',null,'hash-fixture','PACIENTE',now())",patient);
            jdbc.update("insert into patients(user_id,cpf) values(?,'12345678900')",patient);
            insertWeight(jdbc,weight,patient);
            UUID front=photo(jdbc,patient),side=photo(jdbc,patient),back=photo(jdbc,patient);
            jdbc.update("insert into evolution_assessments(id,patient_id,weight_record_id,front_photo_id,side_photo_id,back_photo_id,recorded_at,request_digest) values(?,?,?,?,?,?,'2024-01-01T15:00:00Z',?)",
                    assessment,patient,weight,front,side,back,"a".repeat(64));
            String assessmentBefore=jdbc.queryForObject("select to_jsonb(a)::text from evolution_assessments a",String.class);
            String photosBefore=jdbc.queryForObject("select jsonb_agg(to_jsonb(p) order by id)::text from evolution_photo_records p",String.class);
            String filesBefore=jdbc.queryForObject("select jsonb_agg(to_jsonb(p) order by photo_id)::text from evolution_photo_files p",String.class);
            Flyway.configure().dataSource(datasource).schemas(schema).defaultSchema(schema).load().migrate();
            assertEquals(assessmentBefore,jdbc.queryForObject("select (to_jsonb(a)-'right_side_photo_id'-'left_side_photo_id')::text from evolution_assessments a",String.class));
            assertEquals(photosBefore,jdbc.queryForObject("select jsonb_agg(to_jsonb(p) order by id)::text from evolution_photo_records p",String.class));
            assertEquals(filesBefore,jdbc.queryForObject("select jsonb_agg(to_jsonb(p) order by photo_id)::text from evolution_photo_files p",String.class));
            assertEquals(side,jdbc.queryForObject("select side_photo_id from evolution_assessments where id=?",UUID.class,assessment));
            assertNull(jdbc.queryForObject("select right_side_photo_id from evolution_assessments where id=?",UUID.class,assessment));
            assertNull(jdbc.queryForObject("select left_side_photo_id from evolution_assessments where id=?",UUID.class,assessment));
            UUID secondWeight=UUID.randomUUID();insertWeight(jdbc,secondWeight,patient);
            UUID f=photo(jdbc,patient),b=photo(jdbc,patient),r=photo(jdbc,patient),l=photo(jdbc,patient);
            String sql="insert into evolution_assessments(id,patient_id,weight_record_id,front_photo_id,side_photo_id,back_photo_id,recorded_at,request_digest,right_side_photo_id,left_side_photo_id) values(?,?,?,?,?,?,now(),?,?,?)";
            assertThrows(DataIntegrityViolationException.class,()->jdbc.update(sql,UUID.randomUUID(),patient,secondWeight,f,null,b,"b".repeat(64),r,null));
            assertThrows(DataIntegrityViolationException.class,()->jdbc.update(sql,UUID.randomUUID(),patient,secondWeight,f,side,b,"b".repeat(64),r,l));
            assertThrows(DataIntegrityViolationException.class,()->jdbc.update(sql,UUID.randomUUID(),patient,secondWeight,f,null,b,"b".repeat(64),f,l));
            jdbc.update(sql,UUID.randomUUID(),patient,secondWeight,f,null,b,"b".repeat(64),r,l);
            assertEquals(2,jdbc.queryForObject("select count(*) from evolution_assessments",Integer.class));
        }
    }
    private void insertWeight(JdbcTemplate jdbc,UUID id,UUID patient) {
        jdbc.update("insert into weight_records(id,patient_id,weight_kg,measured_at,created_at,updated_at) values(?,?,72.5,now(),now(),now())",id,patient);
    }
    private UUID photo(JdbcTemplate jdbc,UUID patient) {
        UUID id=UUID.randomUUID();
        jdbc.update("insert into evolution_photo_records(id,patient_id,original_file_name,content_type,captured_at,upload_status,created_at,updated_at,storage_key) values(?,?,'anterior.png','image/png','2024-01-01T15:00:00Z','STORED',now(),now(),?)",id,patient,id.toString());
        byte[] encrypted=new byte[40];Arrays.fill(encrypted,(byte)12);
        jdbc.update("insert into evolution_photo_files(photo_id,encrypted_content,encryption_version,created_at) values(?,?,1,now())",id,encrypted);
        return id;
    }
}
