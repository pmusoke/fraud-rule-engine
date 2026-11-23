package com.fraudengine.fraudruleengine.service;

import com.fraudengine.fraudruleengine.models.DltReplayRequest;

import java.util.Optional;

public interface DltReplayClaimService {

    DltReplayRequest claim(DltReplayRequest dltReplayRequest);

    Optional<DltReplayRequest> findByTransactionId(String transactionId);

    void markPublished(Long claimId);

    void markCompleted(String transactionId, String replayAttemptId);

    void markFailed(String transactionId, String attemptId);

    boolean acquireRetry(Long claimId, String attemptId);

    boolean acquireFailedRetry(Long claimId, String attemptId);

    void assignReplayAttemptId(Long claimId, String attemptId);
}
