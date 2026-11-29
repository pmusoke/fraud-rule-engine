package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.*;
import com.fraudengine.fraudruleengine.exception.*;
import com.fraudengine.fraudruleengine.models.*;
import com.fraudengine.fraudruleengine.repository.*;
import com.fraudengine.fraudruleengine.service.impl.FraudConfigurationServiceImpl;
import org.junit.jupiter.api.*;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.OffsetDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class FraudConfigurationServiceImplTest {
    private FraudConfigurationRepository repository;
    private FraudConfigurationVersionRepository history;
    private FraudConfigurationServiceImpl service;
    private FraudConfiguration configuration;

    @BeforeEach void setUp() {
        repository = mock(FraudConfigurationRepository.class);
        history = mock(FraudConfigurationVersionRepository.class);
        service = new FraudConfigurationServiceImpl(repository, history);
        configuration = new FraudConfiguration(70L, OffsetDateTime.now(), "SYSTEM", "SYSTEM");
        when(repository.findById(1L)).thenReturn(Optional.of(configuration));
    }
    @AfterEach void tearDown() {
        SecurityContextHolder.clearContext();
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.clearSynchronization();
    }
    @Test void shouldCreateInitialHistory() {
        when(repository.insertInitialConfiguration(eq(1L), eq(70L), any())).thenReturn(1);
        when(history.existsByFraudConfiguration_IdAndVersionNumberAndFraudThreshold(1L, 1, 70L)).thenReturn(true);
        service.initializeConfiguration();
        verify(history).save(argThat(v -> v.getVersionNumber() == 1 && v.getFraudThreshold() == 70L));
    }
    @Test void shouldPreserveExistingConfiguration() {
        configuration.setFraudThreshold(100L);
        configuration.setVersionNumber(2);
        when(history.existsByFraudConfiguration_IdAndVersionNumberAndFraudThreshold(1L, 2, 100L)).thenReturn(true);
        service.initializeConfiguration();
        verify(history, never()).save(any());
        assertEquals(100L, service.getCurrentThreshold());
    }
    @Test void shouldRejectMissingOrInconsistentHistory() {
        assertThrows(IllegalStateException.class, service::initializeConfiguration);
    }
    @Test void shouldRetrieveConfiguration() {
        assertEquals(70L, service.getCurrentThreshold());
        assertEquals(70L, service.getConfiguration().getFraudThreshold());
        assertEquals(1, service.getConfiguration().getVersionNumber());
    }
    @Test void shouldRejectMissingConfiguration() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(IllegalStateException.class, service::getCurrentThreshold);
    }
    @Test void shouldRejectInvalidUpdates() {
        assertThrows(FraudConfigurationValidationException.class, () -> service.updateConfiguration(null));
        for (UpdateFraudConfigurationDto dto : List.of(
                new UpdateFraudConfigurationDto(null, 1, "reason"),
                new UpdateFraudConfigurationDto(0L, 1, "reason"),
                new UpdateFraudConfigurationDto(-1L, 1, "reason"),
                new UpdateFraudConfigurationDto(100L, null, "reason"),
                new UpdateFraudConfigurationDto(100L, 0, "reason"),
                new UpdateFraudConfigurationDto(100L, 1, null),
                new UpdateFraudConfigurationDto(100L, 1, " "),
                new UpdateFraudConfigurationDto(100L, 1, "x".repeat(256)))) {
            assertThrows(FraudConfigurationValidationException.class, () -> service.updateConfiguration(dto));
        }
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(history);
    }
    @Test void shouldRejectThresholdAboveMaximumOnDirectServiceCall() {
        // Bean Validation only runs at the controller boundary; the service must enforce the maximum itself.
        authenticateAdmin();
        for (long threshold : new long[] {9_007_199_254_740_992L, Long.MAX_VALUE}) {
            FraudConfigurationValidationException exception = assertThrows(FraudConfigurationValidationException.class,
                    () -> service.updateConfiguration(new UpdateFraudConfigurationDto(threshold, 1, "reason")));
            assertEquals("Fraud threshold must not exceed 9007199254740991", exception.getMessage());
        }
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(history);
        assertEquals(70L, configuration.getFraudThreshold());
    }
    @Test void shouldAcceptMaximumThresholdOnDirectServiceCall() {
        authenticateAdmin();
        when(repository.saveAndFlush(configuration)).thenReturn(configuration);
        TransactionSynchronizationManager.initSynchronization();
        FraudConfigurationDto result = service.updateConfiguration(new UpdateFraudConfigurationDto(9_007_199_254_740_991L, 1, "maximum"));
        assertEquals(9_007_199_254_740_991L, result.getFraudThreshold());
    }
    @Test void shouldTranslateOptimisticLockFailureIntoConfigurationConflict() {
        authenticateAdmin();
        when(repository.saveAndFlush(configuration)).thenThrow(
                new ObjectOptimisticLockingFailureException(FraudConfiguration.class, 1L));
        FraudConfigurationVersionConflictException exception = assertThrows(FraudConfigurationVersionConflictException.class,
                () -> service.updateConfiguration(new UpdateFraudConfigurationDto(100L, 1, "reason")));
        assertEquals("The fraud configuration was modified by another transaction. Please retrieve the latest version and try again.",
                exception.getMessage());
        verifyNoInteractions(history);
    }
    private void authenticateAdmin() {
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject("admin-subject")
                .claim("preferred_username", "admin").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
    @Test void shouldRejectStaleVersion() {
        assertThrows(FraudConfigurationVersionConflictException.class,
                () -> service.updateConfiguration(new UpdateFraudConfigurationDto(100L, 2, "reason")));
        verify(repository, never()).saveAndFlush(any());
    }
    @Test void shouldRejectMissingAuthentication() {
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class,
                () -> service.updateConfiguration(new UpdateFraudConfigurationDto(100L, 1, "reason")));
        verify(repository, never()).saveAndFlush(any());
    }
    @Test void shouldUpdateAndRecordHistory() {
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject("admin-subject")
                .claim("preferred_username", "admin").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        when(repository.saveAndFlush(configuration)).thenReturn(configuration);
        TransactionSynchronizationManager.initSynchronization();
        FraudConfigurationDto result = service.updateConfiguration(new UpdateFraudConfigurationDto(100L, 1, " revised appetite "));
        assertEquals(100L, result.getFraudThreshold());
        assertEquals(2, result.getVersionNumber());
        assertEquals("admin-subject", result.getUpdatedBySubject());
        verify(history).save(argThat(v -> v.getVersionNumber() == 2 && v.getFraudThreshold() == 100L
                && "revised appetite".equals(v.getChangeReason())));
        assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
    }
    @Test void shouldMapHistoryInRepositoryOrder() {
        var now = OffsetDateTime.now();
        when(history.findByFraudConfiguration_IdOrderByVersionNumberDesc(1L)).thenReturn(List.of(
                new FraudConfigurationVersion(configuration, 2, 100L, now, "admin", "admin", "change"),
                new FraudConfigurationVersion(configuration, 1, 70L, now, "SYSTEM", "SYSTEM", "Initial configuration")));
        assertEquals(List.of(2, 1), service.getConfigurationHistory().stream().map(FraudConfigurationVersionDto::getVersionNumber).toList());
    }
}
