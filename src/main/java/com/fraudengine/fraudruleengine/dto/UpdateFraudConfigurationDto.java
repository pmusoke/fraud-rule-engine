package com.fraudengine.fraudruleengine.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;


import jakarta.validation.constraints.Max;

import tools.jackson.databind.annotation.JsonDeserialize;
import com.fraudengine.fraudruleengine.deserializer.StrictLongDeserializer;
import com.fraudengine.fraudruleengine.deserializer.StrictIntegerDeserializer;

import static com.fraudengine.fraudruleengine.constants.FraudConfigurationConstants.MAX_FRAUD_THRESHOLD;

@Schema(description = "Request to replace the fraud threshold")
public class UpdateFraudConfigurationDto {

    @Schema(
            description = "New fraud threshold. Must be a whole JSON number from 1 to 9007199254740991 inclusive; "
                    + "decimals such as 70.0, numeric strings and booleans are rejected. The default threshold is 70. "
                    + "Applies to the cumulative weight of matching SOFT rules only; HARD rules are unaffected.",
            type = "integer",
            types = {"integer"},
            format = "int64",
            minimum = "1",
            maximum = "9007199254740991",
            example = "70",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    @NotNull
    @Positive
    @Max(value = MAX_FRAUD_THRESHOLD,
            message = "Fraud threshold must not exceed 9007199254740991")
    @JsonDeserialize(using = StrictLongDeserializer.class)
    private Long fraudThreshold;

    @Schema(
            description = "The versionNumber the client last read. The update is rejected with 409 if the "
                    + "configuration has since changed (optimistic concurrency control). Must be a positive whole JSON number.",
            type = "integer",
            types = {"integer"},
            format = "int32",
            minimum = "1",
            example = "1",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    @NotNull
    @Positive
    @JsonDeserialize(using = StrictIntegerDeserializer.class)
    private Integer expectedVersion;

    @Schema(
            description = "Mandatory, non-blank reason for the change, recorded in the configuration history. "
                    + "Maximum 255 characters; leading and trailing whitespace is removed before storage.",
            maxLength = 255,
            example = "Reduce false positives after Q4 review",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    @NotBlank
    @Size(max = 255)
    private String changeReason;

    public UpdateFraudConfigurationDto() {
    }

    public UpdateFraudConfigurationDto(
            Long fraudThreshold,
            Integer expectedVersion,
            String changeReason) {

        this.fraudThreshold = fraudThreshold;
        this.expectedVersion = expectedVersion;
        this.changeReason = changeReason;
    }

    public Long getFraudThreshold() {
        return fraudThreshold;
    }

    public void setFraudThreshold(Long fraudThreshold) {
        this.fraudThreshold = fraudThreshold;
    }

    public Integer getExpectedVersion() {
        return expectedVersion;
    }

    public void setExpectedVersion(Integer expectedVersion) {
        this.expectedVersion = expectedVersion;
    }

    public String getChangeReason() {
        return changeReason;
    }

    public void setChangeReason(String changeReason) {
        this.changeReason = changeReason;
    }
}
