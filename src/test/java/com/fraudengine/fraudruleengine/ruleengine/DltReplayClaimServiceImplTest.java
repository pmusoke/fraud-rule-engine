package com.fraudengine.fraudruleengine.ruleengine;


import com.fraudengine.fraudruleengine.enums.ReplayStatus;
import com.fraudengine.fraudruleengine.models.DltReplayRequest;
import com.fraudengine.fraudruleengine.repository.DltReplayRequestRepository;
import com.fraudengine.fraudruleengine.service.impl.DltReplayClaimServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
public class DltReplayClaimServiceImplTest {

    @Autowired
    private DltReplayClaimServiceImpl dltReplayClaimService;

    @Autowired
    private DltReplayRequestRepository dltReplayRequestRepository;

    @BeforeEach
    void setUp() {
        dltReplayRequestRepository.findByTransactionId("TXN-COOLDOWN-001").ifPresent(dltReplayRequestRepository::delete);
    }

    @AfterEach
    void tearDown() {
        dltReplayRequestRepository.findByTransactionId("TXN-COOLDOWN-001").ifPresent(dltReplayRequestRepository::delete);
    }

    @Test
    void shouldRejectRetryWhenCooldownHasNotExpired() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now(), Instant.now(), null);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        boolean retryAllowed = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-001");

        assertFalse(retryAllowed);


    }

    @Test
    void shouldAllowRetryWhenCooldownHasExpired() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now().minusSeconds(600), Instant.now().minusSeconds(360), null);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        Instant beforeRetry = Instant.now();

        boolean retryAllowed = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-001");

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertTrue(retryAllowed);

        assertFalse(updatedClaim.getLastAttemptAt().isBefore(beforeRetry));

        assertEquals("attempt-001", updatedClaim.getReplayAttemptId());
    }

    @Test
    void shouldRejectRetryWhenClaimAlreadyPublished() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.PUBLISHED, Instant.now().minusSeconds(900), Instant.now().minusSeconds(600), null);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        boolean retryAllowed = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-001");

        assertFalse(retryAllowed);

    }

    @Test
    void shouldAllowRetryWhenLastAttemptIsNull() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now(), null, null);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        Instant beforeRetry = Instant.now();

        boolean retryAllowed = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-001");

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertTrue(retryAllowed);

        assertNotNull(updatedClaim.getLastAttemptAt());

        assertFalse(updatedClaim.getLastAttemptAt().isBefore(beforeRetry));

        assertEquals("attempt-001", updatedClaim.getReplayAttemptId());


    }

    @Test
    void shouldPreventImmediateSecondRetry() {
        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now().minusSeconds(900), Instant.now().minusSeconds(600), null);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        boolean firstAttempt = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-001");
        boolean secondAttempt = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-002");

        assertTrue(firstAttempt);
        assertFalse(secondAttempt);

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertEquals("attempt-001", updatedClaim.getReplayAttemptId());
    }

    @Test
    void shouldAllowOnlyOneConcurrentRetry() throws Exception {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now().minusSeconds(900), Instant.now().minusSeconds(600), null);

        CountDownLatch startLatch = new CountDownLatch(1);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        Callable<Boolean> firstRetryTask = () -> {startLatch.await(); return dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-001");};

        Callable<Boolean> secondRetryTask = () -> {startLatch.await(); return dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-002");};

        ExecutorService executorService = Executors.newFixedThreadPool(2);

        Future<Boolean> firstResult = executorService.submit(firstRetryTask);

        Future<Boolean> secondResult = executorService.submit(secondRetryTask);

        try {
            startLatch.countDown();

            boolean firstAttempt = firstResult.get(10, TimeUnit.SECONDS);
            boolean secondAttempt = secondResult.get(10, TimeUnit.SECONDS);

            assertTrue(firstAttempt^secondAttempt);

            DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

            String expectedAttemptId = firstAttempt ? "attempt-001" : "attempt-002";

            assertEquals(expectedAttemptId, updatedClaim.getReplayAttemptId());
        } finally {
            executorService.shutdownNow();
        }





    }

    @Test
    void shouldMarkPublishedClaimAsCompleted() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.PUBLISHED, Instant.now(), Instant.now(), "attempt-001");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markCompleted(savedClaim.getTransactionId(), "attempt-001");

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.COMPLETED, updatedClaim.getReplayStatus());
    }

    @Test
    void shouldMarkClaimedClaimAsCompleted() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now(), Instant.now(), "attempt-001");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markCompleted(savedClaim.getTransactionId(), "attempt-001");

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.COMPLETED, updatedClaim.getReplayStatus());
    }

    @Test
    void shouldRemainCompletedWhenMarkedCompletedTwice() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.PUBLISHED, Instant.now(), Instant.now(), "attempt-001");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markCompleted(savedClaim.getTransactionId(), "attempt-001");

        dltReplayClaimService.markCompleted(savedClaim.getTransactionId(), "attempt-001");

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.COMPLETED, updatedClaim.getReplayStatus());
    }

    @Test
    void shouldMarkPublishedClaimAsFailed() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.PUBLISHED, Instant.now(), Instant.now(), "attempt-001");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markFailed("TXN-COOLDOWN-001", "attempt-001");

        ReplayStatus updatedStatus = dltReplayRequestRepository.findReplayStatusById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.FAILED, updatedStatus);
    }

    @Test
    void shouldNotMarkCompletedClaimAsFailed() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.COMPLETED, Instant.now(), Instant.now(), "attempt-001");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markFailed("TXN-COOLDOWN-001", "attempt-001");

        ReplayStatus updatedStatus = dltReplayRequestRepository.findReplayStatusById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.COMPLETED, updatedStatus);

    }

    @Test
    void shouldRemainFailedWhenMarkedFailedTwice() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.PUBLISHED, Instant.now(), Instant.now(), "attempt-001");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markFailed("TXN-COOLDOWN-001", "attempt-001");

        dltReplayClaimService.markFailed("TXN-COOLDOWN-001", "attempt-001");

        ReplayStatus updatedStatus = dltReplayRequestRepository.findReplayStatusById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.FAILED, updatedStatus);

    }

    @Test
    void shouldAssignReplayAttemptIdToNewClaim() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now(), Instant.now(), null);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.assignReplayAttemptId(savedClaim.getId(), "attempt-001");

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertEquals("attempt-001", updatedClaim.getReplayAttemptId());
    }

    @Test
    void shouldNotOverwriteExistingReplayAttemptId() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now(), Instant.now(), null);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.assignReplayAttemptId(savedClaim.getId(), "attempt-001");

        assertThrows(IllegalStateException.class, () -> dltReplayClaimService.assignReplayAttemptId(savedClaim.getId(), "attempt-002"));

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertEquals("attempt-001", updatedClaim.getReplayAttemptId());
    }

    @Test
    void shouldIgnoreFailureFromPreviousReplayAttempt() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.PUBLISHED, Instant.now(), Instant.now(), "attemptB");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markFailed("TXN-COOLDOWN-001", "attempt-A");

        ReplayStatus updatedStatus = dltReplayRequestRepository.findReplayStatusById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.PUBLISHED, updatedStatus);
    }

    @Test
    void shouldIgnoreCompletionFromPreviousReplayAttempt() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.PUBLISHED, Instant.now(), Instant.now(), "attempt-B");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markCompleted("TXN-COOLDOWN-001", "attempt-A");

        ReplayStatus updatedStatus = dltReplayRequestRepository.findReplayStatusById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.PUBLISHED, updatedStatus);
    }

    @Test
    void shouldCompleteReplayWhenAttemptIdMatches() {

        DltReplayRequest claim = new DltReplayRequest("TXN-COOLDOWN-001", 0, 14L, ReplayStatus.PUBLISHED, Instant.now(), Instant.now(), "attempt-B");

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.markCompleted("TXN-COOLDOWN-001", "attempt-B");

        ReplayStatus updatedStatus = dltReplayRequestRepository.findReplayStatusById(savedClaim.getId()).orElseThrow();

        assertEquals(ReplayStatus.COMPLETED, updatedStatus);

    }
}