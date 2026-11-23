package com.fraudengine.fraudruleengine.service.impl;

import com.fraudengine.fraudruleengine.enums.ReplayStatus;
import com.fraudengine.fraudruleengine.models.DltReplayRequest;
import com.fraudengine.fraudruleengine.repository.DltReplayRequestRepository;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

@Service
public class DltReplayClaimServiceImpl implements DltReplayClaimService {
    private final DltReplayRequestRepository dltReplayRequestRepository;

    public DltReplayClaimServiceImpl(DltReplayRequestRepository dltReplayRequestRepository) {
        this.dltReplayRequestRepository = dltReplayRequestRepository;
    }



    @Transactional
    @Override
    public DltReplayRequest claim(DltReplayRequest dltReplayRequest) {
        // save the replay claim and flush pending changes to postgresql.
        // flush synchronises pending jpa changes with postgresql
        return dltReplayRequestRepository.saveAndFlush(dltReplayRequest);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DltReplayRequest> findByTransactionId(String transactionId) {
        // finding the replay claim using a transactionId.
        return dltReplayRequestRepository.findByTransactionId(transactionId);
    }

    @Override
    @Transactional
    public void markPublished(Long claimId) {

        // change the replay status from claimed to publish but only if the claim is still on claimed status.
        int updated = dltReplayRequestRepository.updateStatusIfCurrent(claimId, ReplayStatus.CLAIMED, ReplayStatus.PUBLISHED);

        // if exactly one role was updated, the transition succeeded
        if (updated == 1) {
            return;
        }

        // Claimed to publish did not update successfully. obtain the claims current status to determine why
        ReplayStatus currentStatus = dltReplayRequestRepository.findReplayStatusById(claimId).orElseThrow(() -> new IllegalStateException("Replay claim not found: " + claimId));

        // Claim is already published or completed, do not overwrite these statuses
        if (currentStatus == ReplayStatus.COMPLETED || currentStatus == ReplayStatus.PUBLISHED) {
            return;
        }

        // reject unexpected status transition
        throw new IllegalStateException("Replay claim cannot be marked Published from status: " + currentStatus);
    }


    @Override
    @Transactional
    public void markCompleted(String transactionId, String replayAttemptId) {

        // ignore completion notifications that do not identify a specific replay attempt
        if (replayAttemptId == null) {
            return;
        }


        // find the replay claim associated with this transaction
        Optional<DltReplayRequest> existingClaim = dltReplayRequestRepository.findByTransactionId(transactionId);

        // if no replay claim exists, theres nothing to mark as completed
        if (existingClaim.isEmpty()) {
            return;
        }

        // extract the existing replay claim connected to the transaction id
        DltReplayRequest claim = existingClaim.get();

        // attempt to mark the replay as completed while it is still claimed. only the matching replay attempt is
        // to update the claim
        int updated = dltReplayRequestRepository.updateStatusIfCurrentAttempt(claim.getId(), ReplayStatus.CLAIMED, ReplayStatus.COMPLETED, replayAttemptId);

        // if the claim was not updated, try the published state instead. The consumer may finish before or after the
        // producer marks it as published
        if (updated == 0) {
            updated = dltReplayRequestRepository.updateStatusIfCurrentAttempt(claim.getId(), ReplayStatus.PUBLISHED, ReplayStatus.COMPLETED, replayAttemptId);
        }

        // the update succeeded if its 1, ie claim is marked as complete. so function returns
        if (updated == 1) {
            return;
        }

        // obtain the claim, as changes may have been made while method was executing
        DltReplayRequest currentClaim = dltReplayRequestRepository.findByTransactionId(transactionId).orElseThrow();


        // if the replay attempt provided by Kafka doesn't match the stored replay attempt, return
        if (!Objects.equals(replayAttemptId, currentClaim.getReplayAttemptId())) {
            return;
        }

        // obtain the replay status after both conditional updates failed
        ReplayStatus currentStatus = dltReplayRequestRepository.findReplayStatusById(claim.getId()).orElseThrow();

        // if replay status is already marked as complete, then return
        if (currentStatus == ReplayStatus.COMPLETED) {
            return;
        }

        // rejects unexpected status transitions
        throw new IllegalStateException("Replay claim cannot be marked Completed from status: " + currentStatus);
    }

    @Override
    @Transactional
    public void markFailed(String transactionId, String attemptId) {

        // find the replay claim associated with the transaction
        Optional<DltReplayRequest> existingClaim = dltReplayRequestRepository.findByTransactionId(transactionId);

        // if no replay claim found, return
        if (existingClaim.isEmpty()) {
            return;
        }

        // get the replay claim
        DltReplayRequest claim = existingClaim.get();

        // mark the replay as failed only if its currently published and belongs to the specified replay attempt
        int updated = dltReplayRequestRepository.updateStatusIfCurrentAttempt(claim.getId(), ReplayStatus.PUBLISHED, ReplayStatus.FAILED, attemptId);

        // update was successful, return 1
        if (updated == 1) {
            return;
        }

        // obtain the claim again, as changes may have been made while method was executing
        DltReplayRequest currentClaim = dltReplayRequestRepository.findByTransactionId(transactionId).orElseThrow();

        // if the replay attempt provided by Kafka doesn't match the stored replay attempt, return, as attempt id is outdated
        if (!Objects.equals(attemptId, currentClaim.getReplayAttemptId())) {
            return;
        }

        // obtain the replay status after both conditional updates failed
        ReplayStatus currentStatus = dltReplayRequestRepository.findReplayStatusById(claim.getId()).orElseThrow();

        // if replay status is already marked as failed, then return. also, claim cant go from completed to failed
        if (currentStatus == ReplayStatus.FAILED || currentStatus == ReplayStatus.COMPLETED) {
            return;
        }

        // reject an unexpected status transition
        throw new IllegalStateException("Replay claim cannot be marked Failed from status: " + currentStatus);

    }

    @Override
    @Transactional
    public boolean acquireRetry(Long claimId, String attemptId) {

        // obtaining the attempt time
        Instant attemptTime = Instant.now();

        // calculate the cutoff time for a potentially stale claim. Claims attempted before this time may be
        // eligible for retry.
        Instant cutoffTime = attemptTime.minus(Duration.ofMinutes(5));

        // Atomically acquire a stale claimed replay request. update the last attempt timestamp and assign a new attempt
        // ID. Only claims with no previous attempt time or an attempt older than the five-minute cutoff are eligible
        int updated = dltReplayRequestRepository.acquireRetry(claimId, ReplayStatus.CLAIMED, attemptTime, cutoffTime, attemptId);

        // returns true if database successfully acquired the claim
        return updated == 1;
    }

    @Override
    @Transactional
    public boolean acquireFailedRetry(Long claimId, String attemptId) {

        // obtain the attempt time
        Instant attemptTime = Instant.now();

        // atomically acquire a failed replay claim. change its status to claimed, refresh its timestamp, and assign
        // a new replay attempt id. Where clause prevents another worker from acquiring a claim that is no longer
        // in a failed state
        int updated = dltReplayRequestRepository.acquireFailedRetry(claimId, ReplayStatus.FAILED, ReplayStatus.CLAIMED, attemptTime, attemptId);

        // return true only if the claim was successfully acquired
        return updated == 1;
    }

    @Override
    @Transactional
    public void assignReplayAttemptId(Long claimId, String attemptId) {

        // assign an attmpet id to an existing claimed replay request. The reposiotry only allows assignment when the
        // current replay attempt id is null
        int updated = dltReplayRequestRepository.assignReplayAttemptId(claimId, ReplayStatus.CLAIMED, attemptId);

        if (updated != 1) {
            throw new IllegalStateException("Unable to assign replay attempt ID to claim: " + claimId);
        }

    }
}
