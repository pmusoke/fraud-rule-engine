package com.fraudengine.fraudruleengine.models;

import jakarta.persistence.*;
import org.hibernate.annotations.Check;

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "fraud_configuration_versions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fraud_configuration_version",
                        columnNames = {
                                "configuration_id",
                                "version_number"
                        }
                )
        }
)
@Check(constraints = "fraud_threshold > 0 AND version_number > 0")
public class FraudConfigurationVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "configuration_id", nullable = false)
    private FraudConfiguration fraudConfiguration;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Column(name = "fraud_threshold", nullable = false)
    private Long fraudThreshold;

    @Column(name = "changed_at", nullable = false)
    private OffsetDateTime changedAt;

    @Column(name = "changed_by_subject", nullable = false)
    private String changedBySubject;

    @Column(name = "changed_by_username")
    private String changedByUsername;

    @Column(name = "change_reason", nullable = false)
    private String changeReason;

    protected FraudConfigurationVersion() {
    }

    public FraudConfigurationVersion(
            FraudConfiguration fraudConfiguration, Integer versionNumber, Long fraudThreshold, OffsetDateTime changedAt, String changedBySubject, String changedByUsername, String changeReason) {

        this.fraudConfiguration = fraudConfiguration;
        this.versionNumber = versionNumber;
        this.fraudThreshold = fraudThreshold;
        this.changedAt = changedAt;
        this.changedBySubject = changedBySubject;
        this.changedByUsername = changedByUsername;
        this.changeReason = changeReason;
    }

    public Long getId() {
        return id;
    }

    public FraudConfiguration getFraudConfiguration() {
        return fraudConfiguration;
    }

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public Long getFraudThreshold() {
        return fraudThreshold;
    }

    public OffsetDateTime getChangedAt() {
        return changedAt;
    }

    public String getChangedBySubject() {
        return changedBySubject;
    }

    public String getChangedByUsername() {
        return changedByUsername;
    }

    public String getChangeReason() {
        return changeReason;
    }
}
