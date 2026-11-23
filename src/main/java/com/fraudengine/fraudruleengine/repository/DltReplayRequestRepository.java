package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.enums.ReplayStatus;
import com.fraudengine.fraudruleengine.models.DltReplayRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface DltReplayRequestRepository extends JpaRepository<DltReplayRequest, Long> {

    Optional<DltReplayRequest> findByTransactionId(String transactionId);


    @Modifying
    @Query("UPDATE DltReplayRequest d SET d.replayStatus = :newStatus WHERE d.id = :claimId AND d.replayStatus = :expectedStatus")
    int updateStatusIfCurrent(@Param("claimId") Long claimId, @Param("expectedStatus") ReplayStatus expectedStatus, @Param("newStatus") ReplayStatus newStatus);

    @Query("SELECT d.replayStatus FROM DltReplayRequest  d WHERE d.id = :claimId")
    Optional<ReplayStatus> findReplayStatusById(@Param("claimId") Long claimId);

    @Modifying
    @Query("UPDATE DltReplayRequest d SET d.lastAttemptAt = :attemptTime, d.replayAttemptId = :attemptId WHERE d.id = :claimId AND d.replayStatus = :expectedStatus AND (d.lastAttemptAt is NULL OR d.lastAttemptAt < :cutoffTime)")
    int acquireRetry(@Param("claimId") Long claimId, @Param("expectedStatus") ReplayStatus expectedStatus, @Param("attemptTime") Instant attemptTime, @Param("cutoffTime") Instant cutoffTime, @Param("attemptId") String attemptId);

    @Modifying
    @Query("UPDATE DltReplayRequest d SET d.replayStatus = :newStatus, d.lastAttemptAt = :attemptTime, d.replayAttemptId = :attemptId WHERE d.id = :claimId AND d.replayStatus = :expectedStatus")
    int acquireFailedRetry(@Param("claimId") Long claimId, @Param("expectedStatus") ReplayStatus expectedStatus, @Param("newStatus") ReplayStatus newStatus, @Param("attemptTime") Instant attemptTime, @Param("attemptId") String attemptId);

    @Modifying
    @Query("UPDATE DltReplayRequest d set d.replayAttemptId = :attemptId WHERE d.id = :claimId AND d.replayStatus = :expectedStatus AND d.replayAttemptId IS NULL")
    int assignReplayAttemptId(@Param("claimId") Long claimId, @Param("expectedStatus") ReplayStatus expectedStatus, @Param("attemptId") String attemptId);

    @Modifying
    @Query("UPDATE DltReplayRequest d set d.replayStatus = :newStatus WHERE d.id = :claimId AND d.replayStatus = :expectedStatus AND d.replayAttemptId = :attemptId")
    int updateStatusIfCurrentAttempt(@Param("claimId") Long claimId, @Param("expectedStatus") ReplayStatus expectedStatus, @Param("newStatus") ReplayStatus newStatus, @Param("attemptId") String attemptId);

}
