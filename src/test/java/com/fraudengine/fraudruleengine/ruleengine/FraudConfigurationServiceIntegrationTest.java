package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.UpdateFraudConfigurationDto;
import com.fraudengine.fraudruleengine.exception.FraudConfigurationVersionConflictException;
import com.fraudengine.fraudruleengine.service.FraudConfigurationService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class FraudConfigurationServiceIntegrationTest {
    @Autowired private FraudConfigurationService service;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private void clearConfiguration() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.update("DELETE FROM fraud_configuration_versions WHERE configuration_id = 1");
            jdbc.update("DELETE FROM fraud_configuration WHERE id = 1");
        });
    }
    @BeforeEach void setUp() {
        // Refuse destructive cleanup outside the dedicated test database.
        assertEquals("frauddb_test", jdbc.queryForObject("SELECT current_database()", String.class));
        clearConfiguration();
        service.initializeConfiguration();
    }
    @AfterEach void tearDown() {
        SecurityContextHolder.clearContext();
        if ("frauddb_test".equals(jdbc.queryForObject("SELECT current_database()", String.class))) {
            clearConfiguration();
            service.initializeConfiguration();
        }
    }
    private void authenticate() {
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject("admin-subject")
                .claim("preferred_username", "admin").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
    private long historyCount() {
        return jdbc.queryForObject("SELECT count(*) FROM fraud_configuration_versions WHERE configuration_id = 1", Long.class);
    }
    @Test void shouldPersistDefaultAndInitializeIdempotently() {
        service.initializeConfiguration();
        assertEquals(70L, service.getCurrentThreshold());
        assertEquals(1, service.getConfiguration().getVersionNumber());
        assertEquals(1L, historyCount());
    }
    @Test void shouldPersistUpdateAndPreserveItOnInitialization() {
        authenticate();
        service.updateConfiguration(new UpdateFraudConfigurationDto(100L, 1, "Revised appetite"));
        service.initializeConfiguration();
        assertEquals(100L, service.getCurrentThreshold());
        assertEquals(2, service.getConfiguration().getVersionNumber());
        assertEquals(2L, historyCount());
        var latest = service.getConfigurationHistory().getFirst();
        assertEquals(100L, latest.getFraudThreshold());
        assertEquals("admin-subject", latest.getChangedBySubject());
        assertEquals("Revised appetite", latest.getChangeReason());
    }
    @Test void shouldRejectInconsistentHistory() {
        jdbc.update("UPDATE fraud_configuration_versions SET fraud_threshold = 80 WHERE configuration_id = 1 AND version_number = 1");
        assertThrows(IllegalStateException.class, service::initializeConfiguration);
    }
    @Test void shouldRejectMissingHistory() {
        jdbc.update("DELETE FROM fraud_configuration_versions WHERE configuration_id = 1");
        assertThrows(IllegalStateException.class, service::initializeConfiguration);
    }
    @Test void shouldInitializeConcurrentlyWithoutDuplicates() throws Exception {
        clearConfiguration();
        runTogether(() -> { service.initializeConfiguration(); return true; },
                    () -> { service.initializeConfiguration(); return true; });
        assertEquals(70L, service.getCurrentThreshold());
        assertEquals(1L, historyCount());
    }
    @Test void shouldAllowOnlyOneConcurrentUpdate() throws Exception {
        List<Boolean> results = runTogether(() -> attemptUpdate(100L), () -> attemptUpdate(120L));
        assertTrue(results.get(0) ^ results.get(1));
        assertEquals(results.get(0) ? 100L : 120L, service.getCurrentThreshold());
        assertEquals(2, service.getConfiguration().getVersionNumber());
        assertEquals(2L, historyCount());
    }
    private boolean attemptUpdate(long threshold) {
        authenticate();
        try {
            service.updateConfiguration(new UpdateFraudConfigurationDto(threshold, 1, "Concurrent update"));
            return true;
        } catch (FraudConfigurationVersionConflictException ex) {
            // Optimistic lock failures must be translated; an untranslated ObjectOptimisticLockingFailureException fails the test.
            assertFalse(ex.getMessage().contains("rule"));
            return false;
        } finally { SecurityContextHolder.clearContext(); }
    }
    @Test void shouldRollbackConfigurationWhenHistoryInsertFails() {
        // Preoccupy version 2 so the service's history insert violates the unique constraint.
        jdbc.update("""
                INSERT INTO fraud_configuration_versions
                (configuration_id, version_number, fraud_threshold, changed_at, changed_by_subject, change_reason)
                VALUES (1, 2, 90, CURRENT_TIMESTAMP, 'SYSTEM', 'Test conflict')
                """);
        authenticate();
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> service.updateConfiguration(new UpdateFraudConfigurationDto(100L, 1, "Must roll back")));
        assertEquals(70L, service.getCurrentThreshold());
        assertEquals(1, service.getConfiguration().getVersionNumber());
        assertEquals(2L, historyCount());
    }
    private <T> List<T> runTogether(Callable<T> first, Callable<T> second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<T> a = executor.submit(() -> { ready.countDown(); start.await(); return first.call(); });
            Future<T> b = executor.submit(() -> { ready.countDown(); start.await(); return second.call(); });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(20, TimeUnit.SECONDS));
        }
    }
}
