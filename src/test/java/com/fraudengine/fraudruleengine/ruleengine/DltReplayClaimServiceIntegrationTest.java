package com.fraudengine.fraudruleengine.ruleengine;


import com.fraudengine.fraudruleengine.enums.ReplayStatus;
import com.fraudengine.fraudruleengine.models.DltReplayRequest;
import com.fraudengine.fraudruleengine.repository.DltReplayRequestRepository;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.concurrent.*;

import jakarta.persistence.EntityManager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class DltReplayClaimServiceIntegrationTest {

    @Autowired
    private DltReplayClaimService dltReplayClaimService;

    @Autowired
    private DltReplayRequestRepository dltReplayRequestRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldPreventImmediateSecondRetry() {
        DltReplayRequest claim = new DltReplayRequest();

        claim.setTransactionId("TXN-RETRY-TEST-001");
        claim.setDltPartition(0);
        claim.setDltOffset(999L);
        claim.setReplayStatus(ReplayStatus.CLAIMED);
        claim.setClaimedAt(Instant.now().minusSeconds(600));
        claim.setLastAttemptAt(Instant.now().minusSeconds(600));

        DltReplayRequest savedClaim = dltReplayRequestRepository.saveAndFlush(claim);

        boolean firstAttempt = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-001");
        boolean secondAttempt = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-002");

        assertTrue(firstAttempt);
        assertFalse(secondAttempt);

        entityManager.clear();

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertEquals("attempt-001", updatedClaim.getReplayAttemptId());
    }

    @Test
    void shouldRejectRetryForCompletedClaim() {

        DltReplayRequest claim = new DltReplayRequest();

        claim.setTransactionId("TXN-RETRY-TEST-002");
        claim.setDltPartition(0);
        claim.setDltOffset(1000L);
        claim.setReplayStatus(ReplayStatus.COMPLETED);
        claim.setClaimedAt(Instant.now().minusSeconds(600));
        claim.setLastAttemptAt(Instant.now().minusSeconds(600));

        DltReplayRequest savedClaim = dltReplayRequestRepository.saveAndFlush(claim);

        boolean acquired = dltReplayClaimService.acquireRetry(savedClaim.getId(), "attempt-001");

        assertFalse(acquired);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldAllowOnlyOneConcurrentRetry() throws Exception {

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        Long claimId = transactionTemplate.execute(status -> {

            DltReplayRequest claim = new DltReplayRequest();

            claim.setTransactionId("TXN-CONCURRENT-RETRY-001");
            claim.setDltPartition(0);
            claim.setDltOffset(1001L);
            claim.setReplayStatus(ReplayStatus.CLAIMED);
            claim.setClaimedAt(Instant.now().minusSeconds(600));
            claim.setLastAttemptAt(Instant.now().minusSeconds(600));

            return dltReplayRequestRepository.saveAndFlush(claim).getId();
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        try {
            Future<Boolean> first = executor.submit(() -> {
                startLatch.await();
                return dltReplayClaimService.acquireRetry(claimId, "attempt-001");
            });

            Future<Boolean> second = executor.submit(() -> {
                startLatch.await();
                return dltReplayClaimService.acquireRetry(claimId, "attempt-002");
            });

            startLatch.countDown();

            boolean firstResult = first.get(10, TimeUnit.SECONDS);
            boolean secondResult = second.get(10, TimeUnit.SECONDS);

            System.out.println("First administrator acquired retry: " + firstResult);
            System.out.println("Second administrator acquired retry: " + secondResult);

            assertTrue(firstResult ^ secondResult);

            DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(claimId).orElseThrow();

            String expectedAttemptId = firstResult ? "attempt-001" : "attempt-002";

            assertEquals(expectedAttemptId, updatedClaim.getReplayAttemptId());
        } finally {
            executor.shutdownNow();

            transactionTemplate.executeWithoutResult(status -> dltReplayRequestRepository.deleteById(claimId));
        }
    }
}
