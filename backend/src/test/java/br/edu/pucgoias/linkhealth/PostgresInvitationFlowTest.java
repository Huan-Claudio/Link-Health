package br.edu.pucgoias.linkhealth;
import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.domain.*;
import br.edu.pucgoias.linkhealth.service.*;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "LINK_HEALTH_TEST_DB_URL", matches = ".+")
@TestPropertySource(properties = {
    "spring.datasource.url=${LINK_HEALTH_TEST_DB_URL}",
    "spring.datasource.username=${LINK_HEALTH_TEST_DB_USERNAME}",
    "spring.datasource.password=${LINK_HEALTH_TEST_DB_PASSWORD:}"
})
class PostgresInvitationFlowTest extends InvitationFlowContract {
    @Autowired FollowUpRepository repository;
    @Autowired UserAccountService accounts;
    @Autowired FollowUpService service;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired JdbcTemplate jdbc;

    private TransactionTemplate transaction() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager); tx.setTimeout(15); return tx;
    }
    private void awaitDatabaseLock() throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(7);
        while (System.nanoTime() < end) {
            Long waiting = jdbc.queryForObject("select count(*) from pg_stat_activity where datname=current_database() and wait_event_type='Lock' and pid<>pg_backend_pid()", Long.class);
            if (waiting != null && waiting > 0) return;
            Thread.sleep(25);
        }
        fail("A segunda transacao nao chegou ao bloqueio esperado no PostgreSQL.");
    }
    private void hold(CountDownLatch changed, CountDownLatch release) {
        changed.countDown();
        try { assertTrue(release.await(12, TimeUnit.SECONDS)); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
    }
    @Test void concurrentAcceptanceAndRefusalCannotOverwriteTheFirstResponse() throws Exception {
        Account n = account("NUTRICIONISTA"), p = account("PACIENTE");
        UUID id = UUID.fromString(invite(n, p)), patient = UUID.fromString(p.id());
        // Instancias diferentes: o synchronized de uma JVM nao pode esconder a disputa no banco.
        FollowUpService firstService = new FollowUpService(repository, accounts), secondService = new FollowUpService(repository, accounts);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch changed = new CountDownLatch(1), release = new CountDownLatch(1);
        try {
            Future<FollowUp> first = workers.submit(() -> transaction().execute(tx -> {
                FollowUp result = firstService.respond(id, patient, true); hold(changed, release); return result;
            }));
            assertTrue(changed.await(7, TimeUnit.SECONDS));
            Future<FollowUp> second = workers.submit(() -> {
                try { return transaction().execute(tx -> secondService.respond(id, patient, false)); }
                catch (InvalidRequestException rejected) { return null; }
            });
            awaitDatabaseLock(); release.countDown();
            assertEquals(FollowUpStatus.ATIVO, first.get(7, TimeUnit.SECONDS).status());
            assertNull(second.get(7, TimeUnit.SECONDS), "A segunda resposta deve ser recusada, sem mudar o aceite.");
            assertEquals(FollowUpStatus.ATIVO, repository.findById(id).orElseThrow().status());
        } finally { release.countDown(); workers.shutdownNow(); }
    }
    @Test void concurrentInvitationsKeepOnlyOneOpenPair() throws Exception {
        Account n = account("NUTRICIONISTA"), p = account("PACIENTE");
        UUID nutritionist = UUID.fromString(n.id()), patient = UUID.fromString(p.id());
        FollowUpService firstService = new FollowUpService(repository, accounts), secondService = new FollowUpService(repository, accounts);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch changed = new CountDownLatch(1), release = new CountDownLatch(1);
        try {
            Future<FollowUp> first = workers.submit(() -> transaction().execute(tx -> {
                FollowUp result = firstService.invite(nutritionist, patient, null, null); hold(changed, release); return result;
            }));
            assertTrue(changed.await(7, TimeUnit.SECONDS));
            Future<FollowUp> second = workers.submit(() -> {
                try { return transaction().execute(tx -> secondService.invite(nutritionist, patient, null, null)); }
                catch (InvalidRequestException rejected) { return null; }
            });
            awaitDatabaseLock(); release.countDown();
            assertNotNull(first.get(7, TimeUnit.SECONDS)); assertNull(second.get(7, TimeUnit.SECONDS));
            assertEquals(1, repository.findByNutritionistId(nutritionist).size());
        } finally { release.countDown(); workers.shutdownNow(); }
    }
    @Test void failedTransactionRollsBackAcceptanceAndKeepsTheInvitationUsable() throws Exception {
        Account n = account("NUTRICIONISTA"), p = account("PACIENTE");
        UUID id = UUID.fromString(invite(n, p)), patient = UUID.fromString(p.id());
        UUID otherInvitation = UUID.fromString(invite(account("NUTRICIONISTA"), p));
        assertThrows(IllegalStateException.class, () -> transaction().executeWithoutResult(tx -> {
            service.respond(id, patient, true); throw new IllegalStateException("Falha simulada apos a resposta.");
        }));
        assertEquals(FollowUpStatus.PENDENTE, repository.findById(id).orElseThrow().status());
        assertEquals(FollowUpStatus.PENDENTE, repository.findById(otherInvitation).orElseThrow().status());
        assertEquals(FollowUpStatus.ATIVO, service.respond(id, patient, true).status());
        assertEquals(FollowUpStatus.INATIVO, repository.findById(otherInvitation).orElseThrow().status());
    }
    @Test void concurrentAcceptancesOfDifferentInvitationsKeepOnlyOneNutritionist() throws Exception {
        Account p = account("PACIENTE");
        UUID firstId = UUID.fromString(invite(account("NUTRICIONISTA"), p));
        UUID secondId = UUID.fromString(invite(account("NUTRICIONISTA"), p));
        UUID patient = UUID.fromString(p.id());
        FollowUpService firstService = new FollowUpService(repository, accounts), secondService = new FollowUpService(repository, accounts);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch changed = new CountDownLatch(1), release = new CountDownLatch(1);
        try {
            Future<FollowUp> first = workers.submit(() -> transaction().execute(tx -> {
                FollowUp result = firstService.respond(firstId, patient, true); hold(changed, release); return result;
            }));
            assertTrue(changed.await(7, TimeUnit.SECONDS));
            Future<FollowUp> second = workers.submit(() -> {
                try { return transaction().execute(tx -> secondService.respond(secondId, patient, true)); }
                catch (InvalidRequestException rejected) { return null; }
            });
            awaitDatabaseLock(); release.countDown();
            assertEquals(FollowUpStatus.ATIVO, first.get(7, TimeUnit.SECONDS).status()); assertNull(second.get(7, TimeUnit.SECONDS));
            assertEquals(1, repository.findByPatientId(patient).stream().filter(f -> f.status() == FollowUpStatus.ATIVO).count());
            assertEquals(FollowUpStatus.INATIVO, repository.findById(secondId).orElseThrow().status());
        } finally { release.countDown(); workers.shutdownNow(); }
    }
    @Test void invitationRacingWithAcceptanceCannotArriveAfterThePatientBecomesLinked() throws Exception {
        Account p = account("PACIENTE"), n2 = account("NUTRICIONISTA");
        UUID id = UUID.fromString(invite(account("NUTRICIONISTA"), p)), patient = UUID.fromString(p.id());
        FollowUpService firstService = new FollowUpService(repository, accounts), secondService = new FollowUpService(repository, accounts);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch changed = new CountDownLatch(1), release = new CountDownLatch(1);
        try {
            Future<FollowUp> first = workers.submit(() -> transaction().execute(tx -> {
                FollowUp result = firstService.respond(id, patient, true); hold(changed, release); return result;
            }));
            assertTrue(changed.await(7, TimeUnit.SECONDS));
            Future<FollowUp> second = workers.submit(() -> {
                try { return transaction().execute(tx -> secondService.invite(UUID.fromString(n2.id()), patient, null, null)); }
                catch (InvalidRequestException rejected) { return null; }
            });
            awaitDatabaseLock(); release.countDown();
            assertEquals(FollowUpStatus.ATIVO, first.get(7, TimeUnit.SECONDS).status()); assertNull(second.get(7, TimeUnit.SECONDS));
            assertEquals(1, repository.findByPatientId(patient).size());
        } finally { release.countDown(); workers.shutdownNow(); }
    }
}
