package com.fraudengine.fraudruleengine.controller;

import com.fraudengine.fraudruleengine.dto.FraudConfigurationDto;
import com.fraudengine.fraudruleengine.dto.FraudConfigurationVersionDto;
import com.fraudengine.fraudruleengine.dto.UpdateFraudConfigurationDto;
import com.fraudengine.fraudruleengine.service.FraudConfigurationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/fraud-configuration")
@Tag(
        name = "Fraud configuration",
        description = "Global fraud threshold applied to the cumulative weight of matching SOFT rules. "
                + "A transaction is flagged when that score is greater than or equal to the threshold (default 70). "
                + "HARD rules are independent of the threshold: a matching HARD rule always flags the transaction."
)
public class FraudConfigurationController {

    private final FraudConfigurationService fraudConfigurationService;

    public FraudConfigurationController(FraudConfigurationService fraudConfigurationService) {
        this.fraudConfigurationService = fraudConfigurationService;
    }

    @GetMapping
    @Operation(
            summary = "Get the current fraud configuration",
            description = "Returns the active fraud threshold, its version number and audit information. "
                    + "Available to RULE_ADMIN and RULE_VIEWER."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current fraud configuration",
                    content = @Content(schema = @Schema(implementation = FraudConfigurationDto.class))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token", content = @Content),
            @ApiResponse(responseCode = "403", description = "Caller lacks RULE_ADMIN or RULE_VIEWER", content = @Content)
    })
    public ResponseEntity<FraudConfigurationDto> getConfiguration() {

        return ResponseEntity.ok(fraudConfigurationService.getConfiguration());
    }

    @PutMapping
    @Operation(
            summary = "Update the fraud threshold",
            description = "Replaces the fraud threshold and records a new configuration version with the caller's "
                    + "identity and change reason. The threshold must be a whole JSON number from 1 to "
                    + "9007199254740991 inclusive; decimals (including 70.0), numeric strings and booleans are rejected. "
                    + "expectedVersion must equal the current versionNumber (optimistic concurrency control). "
                    + "Changing the threshold does not affect HARD rules. Available to RULE_ADMIN only."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Configuration updated; returns the new configuration",
                    content = @Content(schema = @Schema(implementation = FraudConfigurationDto.class))),
            @ApiResponse(responseCode = "400", description = "Invalid or malformed request body: threshold out of range "
                    + "or not a whole number, missing or non-positive expectedVersion, or missing, blank or over-long "
                    + "changeReason", content = @Content),
            @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token", content = @Content),
            @ApiResponse(responseCode = "403", description = "Caller lacks RULE_ADMIN", content = @Content),
            @ApiResponse(responseCode = "409", description = "expectedVersion is stale or the configuration was modified "
                    + "concurrently; retrieve the latest version and retry", content = @Content)
    })
    public ResponseEntity<FraudConfigurationDto> updateConfiguration(@Valid @RequestBody UpdateFraudConfigurationDto request) {

        return ResponseEntity.ok(fraudConfigurationService.updateConfiguration(request));
    }

    @GetMapping("/versions")
    @Operation(
            summary = "Get the fraud configuration history",
            description = "Returns every configuration version, newest first, including the initial default of 70. "
                    + "Available to RULE_ADMIN and RULE_VIEWER."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Configuration versions, newest first",
                    content = @Content(array = @ArraySchema(schema = @Schema(implementation = FraudConfigurationVersionDto.class)))),
            @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token", content = @Content),
            @ApiResponse(responseCode = "403", description = "Caller lacks RULE_ADMIN or RULE_VIEWER", content = @Content)
    })
    public ResponseEntity<List<FraudConfigurationVersionDto>> getConfigurationHistory() {

        return ResponseEntity.ok(fraudConfigurationService.getConfigurationHistory());
    }
}
