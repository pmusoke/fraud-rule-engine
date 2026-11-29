package com.fraudengine.fraudruleengine.models;

import jakarta.persistence.*;
import org.hibernate.annotations.Check;

import java.time.OffsetDateTime;

@Entity
@Table(name = "fraud_configuration")
@Check(constraints = "id = 1 AND fraud_threshold > 0 AND version_number > 0")
public class FraudConfiguration {

    @Id
    private Long id;

    @Column(name = "fraud_threshold", nullable = false)
    private Long fraudThreshold;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber = 1;

    @Version
    @Column(name = "lock_version", nullable = false)
    private Long lockVersion;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "updated_by_subject", nullable = false)
    private String updatedBySubject;

    @Column(name = "updated_by_username")
    private String updatedByUsername;

    protected FraudConfiguration() {
    }

    public FraudConfiguration(Long fraudThreshold, OffsetDateTime updatedAt, String updatedBySubject, String updatedByUsername) {
        this.id = 1L;
        this.fraudThreshold = fraudThreshold;
        this.updatedAt = updatedAt;
        this.updatedBySubject = updatedBySubject;
        this.updatedByUsername = updatedByUsername;
    }

    public Long getId() {
        return id;
    }


    public Long getFraudThreshold() {
        return fraudThreshold;
    }

    public void setFraudThreshold(Long fraudThreshold) {
        this.fraudThreshold = fraudThreshold;
    }

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(Integer versionNumber) {
        this.versionNumber = versionNumber;
    }

    public Long getLockVersion() {
        return lockVersion;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getUpdatedBySubject() {
        return updatedBySubject;
    }

    public void setUpdatedBySubject(String updatedBySubject) {
        this.updatedBySubject = updatedBySubject;
    }

    public String getUpdatedByUsername() {
        return updatedByUsername;
    }

    public void setUpdatedByUsername(String updatedByUsername) {
        this.updatedByUsername = updatedByUsername;
    }
}