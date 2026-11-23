package com.fraudengine.fraudruleengine.models;

import com.fraudengine.fraudruleengine.enums.ReplayStatus;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "dlt_replay_requests", uniqueConstraints = {
        @UniqueConstraint(
                name = "uk_dlt_replay_transaction",
                columnNames = "transaction_id"
        )
})
public class DltReplayRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_id", nullable = false)
    private String transactionId;

    @Column(name = "dlt_partition", nullable = false)
    private Integer dltPartition;

    @Column(name = "dlt_offset", nullable = false)
    private Long dltOffset;

    @Enumerated(EnumType.STRING)
    @Column(name = "replay_status", nullable = false)
    private ReplayStatus replayStatus;

    @Column(name = "claimed_at", nullable = false)
    private Instant claimedAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "replay_attempt_id")
    private String replayAttemptId;

    public DltReplayRequest(String transactionId, Integer dltPartition, Long dltOffset, ReplayStatus replayStatus, Instant claimedAt, Instant lastAttemptAt, String replayAttemptId) {
        this.transactionId = transactionId;
        this.dltPartition = dltPartition;
        this.dltOffset = dltOffset;
        this.replayStatus = replayStatus;
        this.claimedAt = claimedAt;
        this.lastAttemptAt = lastAttemptAt;
        this.replayAttemptId = replayAttemptId;
    }

    public DltReplayRequest() {
    }

    public Long getId() {
        return id;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public Integer getDltPartition() {
        return dltPartition;
    }

    public void setDltPartition(Integer dltPartition) {
        this.dltPartition = dltPartition;
    }

    public Long getDltOffset() {
        return dltOffset;
    }

    public void setDltOffset(Long dltOffset) {
        this.dltOffset = dltOffset;
    }

    public ReplayStatus getReplayStatus() {
        return replayStatus;
    }

    public void setReplayStatus(ReplayStatus replayStatus) {
        this.replayStatus = replayStatus;
    }

    public Instant getClaimedAt() {
        return claimedAt;
    }

    public void setClaimedAt(Instant claimedAt) {
        this.claimedAt = claimedAt;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public void setLastAttemptAt(Instant lastAttemptAt) {
        this.lastAttemptAt = lastAttemptAt;
    }

    public String getReplayAttemptId() {
        return replayAttemptId;
    }

    public void setReplayAttemptId(String replayAttemptId) {
        this.replayAttemptId = replayAttemptId;
    }
}
