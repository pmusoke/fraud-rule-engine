package com.fraudengine.fraudruleengine.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Historical fraud configuration version")
public class FraudConfigurationVersionDto {

    @Schema(description = "Configuration version number", example = "1")
    private Integer versionNumber;
    @Schema(description = "Fraud threshold in effect for this version", type = "integer", format = "int64", minimum = "1", maximum = "9007199254740991", example = "70")
    private Long fraudThreshold;
    @Schema(description = "When this version was created")
    private OffsetDateTime changedAt;
    @Schema(description = "JWT subject of the user who created this version, or SYSTEM", example = "SYSTEM")
    private String changedBySubject;
    @Schema(description = "preferred_username of the user who created this version, if present", example = "SYSTEM")
    private String changedByUsername;
    @Schema(description = "Reason recorded for the change (maximum 255 characters)", example = "Initial configuration")
    private String changeReason;

    public FraudConfigurationVersionDto() {
    }

    public FraudConfigurationVersionDto(Integer versionNumber, Long fraudThreshold, OffsetDateTime changedAt, String changedBySubject, String changedByUsername, String changeReason) {

        this.versionNumber = versionNumber;
        this.fraudThreshold = fraudThreshold;
        this.changedAt = changedAt;
        this.changedBySubject = changedBySubject;
        this.changedByUsername = changedByUsername;
        this.changeReason = changeReason;
    }

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(Integer versionNumber) {
        this.versionNumber = versionNumber;
    }

    public Long getFraudThreshold() {
        return fraudThreshold;
    }

    public void setFraudThreshold(Long fraudThreshold) {
        this.fraudThreshold = fraudThreshold;
    }

    public OffsetDateTime getChangedAt() {
        return changedAt;
    }

    public void setChangedAt(OffsetDateTime changedAt) {
        this.changedAt = changedAt;
    }

    public String getChangedBySubject() {
        return changedBySubject;
    }

    public void setChangedBySubject(String changedBySubject) {
        this.changedBySubject = changedBySubject;
    }

    public String getChangedByUsername() {
        return changedByUsername;
    }

    public void setChangedByUsername(String changedByUsername) {
        this.changedByUsername = changedByUsername;
    }

    public String getChangeReason() {
        return changeReason;
    }

    public void setChangeReason(String changeReason) {
        this.changeReason = changeReason;
    }
}
