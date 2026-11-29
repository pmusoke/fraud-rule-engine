package com.fraudengine.fraudruleengine.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Current fraud configuration")
public class FraudConfigurationDto {

    @Schema(description = "Active fraud threshold (1 to 9007199254740991; default 70). A transaction is flagged when the cumulative weight of matching SOFT rules is greater than or equal to this value. HARD rules are unaffected.", type = "integer", format = "int64", minimum = "1", maximum = "9007199254740991", example = "70")
    private Long fraudThreshold;
    @Schema(description = "Current configuration version. Send it as expectedVersion when updating.", example = "1")
    private Integer versionNumber;
    @Schema(description = "When the configuration was last changed")
    private OffsetDateTime updatedAt;
    @Schema(description = "JWT subject of the last updater, or SYSTEM for the initial default", example = "SYSTEM")
    private String updatedBySubject;
    @Schema(description = "preferred_username of the last updater, if present", example = "SYSTEM")
    private String updatedByUsername;

    public FraudConfigurationDto() {
    }

    public FraudConfigurationDto(Long fraudThreshold, Integer versionNumber, OffsetDateTime updatedAt, String updatedBySubject, String updatedByUsername) {

        this.fraudThreshold = fraudThreshold;
        this.versionNumber = versionNumber;
        this.updatedAt = updatedAt;
        this.updatedBySubject = updatedBySubject;
        this.updatedByUsername = updatedByUsername;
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
