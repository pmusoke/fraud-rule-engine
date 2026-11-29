package com.fraudengine.fraudruleengine.service.impl;

import com.fraudengine.fraudruleengine.dto.FraudConfigurationDto;
import com.fraudengine.fraudruleengine.dto.FraudConfigurationVersionDto;
import com.fraudengine.fraudruleengine.dto.UpdateFraudConfigurationDto;
import com.fraudengine.fraudruleengine.exception.FraudConfigurationValidationException;
import com.fraudengine.fraudruleengine.models.FraudConfiguration;
import com.fraudengine.fraudruleengine.models.FraudConfigurationVersion;
import com.fraudengine.fraudruleengine.repository.FraudConfigurationRepository;
import com.fraudengine.fraudruleengine.repository.FraudConfigurationVersionRepository;
import com.fraudengine.fraudruleengine.service.FraudConfigurationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.OffsetDateTime;
import java.util.List;

import com.fraudengine.fraudruleengine.exception.FraudConfigurationVersionConflictException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static com.fraudengine.fraudruleengine.mapper.FraudConfigurationMapper.mapToFraudConfigurationDto;
import static com.fraudengine.fraudruleengine.mapper.FraudConfigurationMapper.mapToFraudConfigurationVersionDto;
import static com.fraudengine.fraudruleengine.constants.FraudConfigurationConstants.MAX_FRAUD_THRESHOLD;

@Service
public class FraudConfigurationServiceImpl implements FraudConfigurationService {

    private static final long CONFIGURATION_ID = 1L;
    private static final long DEFAULT_FRAUD_THRESHOLD = 70L;
    private static final Logger log = LoggerFactory.getLogger(FraudConfigurationServiceImpl.class);

    private final FraudConfigurationRepository fraudConfigurationRepository;
    private final FraudConfigurationVersionRepository fraudConfigurationVersionRepository;

    public FraudConfigurationServiceImpl(
            FraudConfigurationRepository fraudConfigurationRepository,
            FraudConfigurationVersionRepository fraudConfigurationVersionRepository
    ) {
        this.fraudConfigurationRepository = fraudConfigurationRepository;
        this.fraudConfigurationVersionRepository = fraudConfigurationVersionRepository;
    }

    @Override
    @Transactional
    public void initializeConfiguration() {

        OffsetDateTime now = OffsetDateTime.now();

        int rowsInserted = fraudConfigurationRepository.insertInitialConfiguration(CONFIGURATION_ID, DEFAULT_FRAUD_THRESHOLD, now);

        if (rowsInserted == 1) {

            FraudConfiguration configuration = fraudConfigurationRepository.findById(CONFIGURATION_ID).orElseThrow(() -> new IllegalStateException("Unable to retrieve initial fraud configuration"));

            FraudConfigurationVersion initialVersion = new FraudConfigurationVersion(configuration, configuration.getVersionNumber(), configuration.getFraudThreshold(), configuration.getUpdatedAt(), configuration.getUpdatedBySubject(), configuration.getUpdatedByUsername(), "Initial configuration");

            fraudConfigurationVersionRepository.save(initialVersion);
        }

        // NEW: Verify configuration history integrity

        FraudConfiguration currentConfiguration = findConfigurationOrThrow();

        boolean matchingHistoryExists = fraudConfigurationVersionRepository.existsByFraudConfiguration_IdAndVersionNumberAndFraudThreshold(CONFIGURATION_ID, currentConfiguration.getVersionNumber(), currentConfiguration.getFraudThreshold());

        if (!matchingHistoryExists) {
            throw new IllegalStateException("Current fraud configuration does not have a matching historical version");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public long getCurrentThreshold() {
        return findConfigurationOrThrow().getFraudThreshold();
    }

    @Override
    @Transactional(readOnly = true)
    public FraudConfigurationDto getConfiguration() {
        return mapToFraudConfigurationDto(findConfigurationOrThrow()
        );
    }

    @Override
    @Transactional
    public FraudConfigurationDto updateConfiguration(UpdateFraudConfigurationDto updateDto) {

        validateUpdateConfiguration(updateDto);

        FraudConfiguration configuration = findConfigurationOrThrow();

        Integer currentVersion = configuration.getVersionNumber();
        Integer expectedVersion = updateDto.getExpectedVersion();

        if (!currentVersion.equals(expectedVersion)) {

            log.atWarn()
                    .addKeyValue("event", "FRAUD_CONFIGURATION_VERSION_CONFLICT")
                    .addKeyValue("expectedVersion", expectedVersion)
                    .addKeyValue("currentVersion", currentVersion)
                    .log("Fraud configuration update rejected due to version conflict");

            throw new FraudConfigurationVersionConflictException("Fraud configuration version conflict. Expected version: " + expectedVersion + ", current version: " + currentVersion);
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication) || !jwtAuthentication.isAuthenticated()) {

            throw new AccessDeniedException("Authenticated JWT is required to update fraud configuration");
        }

        String updatedBySubject = jwtAuthentication.getToken().getSubject();

        String updatedByUsername = jwtAuthentication.getToken().getClaimAsString("preferred_username");

        if (updatedBySubject == null || updatedBySubject.isBlank()) {
            throw new AccessDeniedException("Authenticated JWT must contain a subject");
        }

        Long previousThreshold = configuration.getFraudThreshold();

        OffsetDateTime now = OffsetDateTime.now();

        configuration.setFraudThreshold(updateDto.getFraudThreshold());
        configuration.setVersionNumber(currentVersion + 1);

        configuration.setUpdatedAt(now);
        configuration.setUpdatedBySubject(updatedBySubject);
        configuration.setUpdatedByUsername(updatedByUsername);

        FraudConfiguration savedConfiguration;

        try {
            savedConfiguration = fraudConfigurationRepository.saveAndFlush(configuration);

        } catch (ObjectOptimisticLockingFailureException exception) {

            log.atWarn()
                    .addKeyValue("event", "FRAUD_CONFIGURATION_OPTIMISTIC_LOCK_CONFLICT")
                    .addKeyValue("expectedVersion", expectedVersion)
                    .log("Concurrent fraud configuration update rejected");

            throw new FraudConfigurationVersionConflictException("The fraud configuration was modified by another transaction. " + "Please retrieve the latest version and try again.");
        }

        FraudConfigurationVersion configurationVersion = new FraudConfigurationVersion(savedConfiguration, savedConfiguration.getVersionNumber(), savedConfiguration.getFraudThreshold(), savedConfiguration.getUpdatedAt(), savedConfiguration.getUpdatedBySubject(), savedConfiguration.getUpdatedByUsername(), updateDto.getChangeReason().strip());

        fraudConfigurationVersionRepository.save(configurationVersion);

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        log.atInfo()
                                .addKeyValue("event", "FRAUD_CONFIGURATION_UPDATED")
                                .addKeyValue("previousThreshold", previousThreshold)
                                .addKeyValue("newThreshold", savedConfiguration.getFraudThreshold())
                                .addKeyValue("previousVersion", currentVersion)
                                .addKeyValue("newVersion", savedConfiguration.getVersionNumber())
                                .addKeyValue("updatedBySubject", updatedBySubject)
                                .log("Fraud configuration successfully updated");
                    }
                }
        );

        return mapToFraudConfigurationDto(savedConfiguration);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FraudConfigurationVersionDto> getConfigurationHistory() {

        findConfigurationOrThrow();

        List<FraudConfigurationVersion> versions = fraudConfigurationVersionRepository.findByFraudConfiguration_IdOrderByVersionNumberDesc(CONFIGURATION_ID);

        return versions.stream().map(version -> mapToFraudConfigurationVersionDto(version)).toList();
    }

    private FraudConfiguration findConfigurationOrThrow() {
        return fraudConfigurationRepository.findById(CONFIGURATION_ID).orElseThrow(() -> new IllegalStateException("Fraud configuration has not been initialized"));
    }

    private void validateUpdateConfiguration(UpdateFraudConfigurationDto updateDto) {

        if (updateDto == null) {
            throw new FraudConfigurationValidationException("Configuration update cannot be null");
        }

        if (updateDto.getFraudThreshold() == null || updateDto.getFraudThreshold() <= 0) {
            throw new FraudConfigurationValidationException("Fraud threshold must be positive");
        }

        if (updateDto.getExpectedVersion() == null || updateDto.getExpectedVersion() <= 0) {
            throw new FraudConfigurationValidationException("Expected version must be positive");
        }

        if (updateDto.getChangeReason() == null || updateDto.getChangeReason().isBlank()) {
            throw new FraudConfigurationValidationException("Change reason is required");
        }

        if (updateDto.getChangeReason().length() > 255) {
            throw new FraudConfigurationValidationException("Change reason must not exceed 255 characters");
        }

        if (updateDto.getFraudThreshold() > MAX_FRAUD_THRESHOLD) {
            throw new FraudConfigurationValidationException("Fraud threshold must not exceed " + MAX_FRAUD_THRESHOLD);
        }
    }
}
