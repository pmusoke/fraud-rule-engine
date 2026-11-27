package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.dto.TransactionResponseDto;
import com.fraudengine.fraudruleengine.enums.Category;
import com.fraudengine.fraudruleengine.enums.Country;
import com.fraudengine.fraudruleengine.enums.Currency;
import com.fraudengine.fraudruleengine.enums.DeviceType;
import com.fraudengine.fraudruleengine.enums.EvaluationStatus;
import com.fraudengine.fraudruleengine.enums.TransactionType;
import com.fraudengine.fraudruleengine.exception.RuleEvaluationException;
import com.fraudengine.fraudruleengine.exception.TransactionConflictException;
import com.fraudengine.fraudruleengine.metrics.FraudMetrics;
import com.fraudengine.fraudruleengine.models.Transaction;
import com.fraudengine.fraudruleengine.record.TransactionCreationResultRecord;
import com.fraudengine.fraudruleengine.repository.TransactionRepository;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import com.fraudengine.fraudruleengine.service.TransactionEvaluationService;
import com.fraudengine.fraudruleengine.service.impl.TransactionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class TransactionServiceImplTest {

    private static final String TRANSACTION_ID = "TXN-1001";
    private static final String REPLAY_ATTEMPT_ID = "replay-7";

    private static final Instant TIMESTAMP = Instant.parse("2026-11-24T08:30:00.123456Z");
    private static final Instant RECEIVED_AT = Instant.parse("2026-11-24T08:30:05Z");
    private static final Instant EXISTING_RECEIVED_AT = Instant.parse("2026-11-24T08:29:00Z");

    private TransactionRepository transactionRepository;
    private TransactionEvaluationService transactionEvaluationService;
    private DltReplayClaimService dltReplayClaimService;
    private TransactionServiceImpl transactionService;
    private FraudMetrics fraudMetrics;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        transactionEvaluationService = mock(TransactionEvaluationService.class);
        dltReplayClaimService = mock(DltReplayClaimService.class);
        fraudMetrics = mock(FraudMetrics.class);

        transactionService = new TransactionServiceImpl(transactionRepository, transactionEvaluationService, dltReplayClaimService, fraudMetrics);
    }


    // =====================================================================
    // Category A: isSameTransaction
    // =====================================================================

    @Test
    void shouldTreatTransactionWithAllFieldsIdenticalAsSame() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertTrue(same);
    }

    @Test
    void shouldTreatDifferentCustomerIdAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setCustomerId("CUST-002");

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentAmountAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setAmount(new BigDecimal("1500.01"));

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentCurrencyAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setCurrency(Currency.USD);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentTransactionTypeAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setTransactionType(TransactionType.PAYMENT);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentTimestampAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setTimestamp(TIMESTAMP.plusNanos(1000));

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentDeviceIdAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setDeviceId("DEVICE-002");

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentDeviceTypeAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setDeviceType(DeviceType.DESKTOP);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentLocationAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setLocation("Cape Town");

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentCountryAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setCountry(Country.NG);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentIpAddressAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setIpAddress("196.25.1.11");

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentMerchantIdAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setMerchantId("MERCHANT-002");

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDifferentCategoryAsDifferentTransactions() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setCategory(Category.RETAIL);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @ParameterizedTest(name = "stored 1500.0000 vs incoming {0}")
    @ValueSource(strings = {"1500", "1500.00"})
    void shouldTreatNumericallyEqualAmountsWithDifferentScalesAsSame(String incomingAmount) {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setAmount(new BigDecimal(incomingAmount));

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertTrue(same);
    }

    @Test
    void shouldTreatTransactionsWithAllOptionalFieldsNullOnBothSidesAsSame() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        existing.setDeviceId(null);
        existing.setDeviceType(null);
        existing.setLocation(null);
        existing.setCountry(null);
        existing.setIpAddress(null);
        existing.setMerchantId(null);
        existing.setCategory(null);
        incoming.setDeviceId(null);
        incoming.setDeviceType(null);
        incoming.setLocation(null);
        incoming.setCountry(null);
        incoming.setIpAddress(null);
        incoming.setMerchantId(null);
        incoming.setCategory(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertTrue(same);
    }

    @Test
    void shouldTreatDeviceIdNullOnExistingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        existing.setDeviceId(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDeviceIdNullOnIncomingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setDeviceId(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDeviceTypeNullOnExistingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        existing.setDeviceType(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatDeviceTypeNullOnIncomingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setDeviceType(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatLocationNullOnExistingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        existing.setLocation(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatLocationNullOnIncomingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setLocation(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatCountryNullOnExistingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        existing.setCountry(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatCountryNullOnIncomingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setCountry(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatIpAddressNullOnExistingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        existing.setIpAddress(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatIpAddressNullOnIncomingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setIpAddress(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatMerchantIdNullOnExistingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        existing.setMerchantId(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatMerchantIdNullOnIncomingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setMerchantId(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatCategoryNullOnExistingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        existing.setCategory(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    @Test
    void shouldTreatCategoryNullOnIncomingOnlyAsDifferent() {
        // Arrange
        Transaction existing = existingTransaction(EvaluationStatus.COMPLETED);
        TransactionRequestDto incoming = incomingRequest();
        incoming.setCategory(null);

        // Act
        boolean same = transactionService.isSameTransaction(existing, incoming);

        // Assert
        assertFalse(same);
    }

    // =====================================================================
    // Category B: createTransaction
    // =====================================================================

    @Test
    void shouldCreateEvaluateAndReturnNewTransaction() {
        // Arrange
        when(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID)).thenReturn(Optional.empty());

        // Check the state at save time, before evaluation changes it.
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> {
            Transaction toSave = invocation.getArgument(0);
            assertEquals(EvaluationStatus.PENDING, toSave.getEvaluationStatus());
            assertEquals(RECEIVED_AT, toSave.getReceivedAt());
            assertAllRequestFieldsMapped(toSave);
            return toSave;
        });

        // real evaluation marks the transaction COMPLETED
        when(transactionEvaluationService.evaluateTransaction(any(Transaction.class)))
                .thenAnswer(invocation -> {
                    Transaction transaction = invocation.getArgument(0);
                    transaction.setEvaluationStatus(EvaluationStatus.COMPLETED);
                    return null; // The service under test does not use the evaluation DTO.
                });

        // Act
        TransactionCreationResultRecord result = transactionService.createTransaction(incomingRequest(), RECEIVED_AT);

        // Assert
        assertTrue(result.newlyCreated());

        ArgumentCaptor<Transaction> savedCaptor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(savedCaptor.capture());

        // lookup, save, evaluate the saved instance, then notify the replay claim service
        InOrder inOrder = inOrder(transactionRepository, transactionEvaluationService, dltReplayClaimService);
        inOrder.verify(transactionRepository).findTransactionByTransactionId(TRANSACTION_ID);
        inOrder.verify(transactionRepository).save(any(Transaction.class));
        inOrder.verify(transactionEvaluationService).evaluateTransaction(same(savedCaptor.getValue()));
        inOrder.verify(dltReplayClaimService).markCompleted(TRANSACTION_ID, null);

        // the response is built after evaluation
        assertResponse(result.transactionResponseDto(), RECEIVED_AT, EvaluationStatus.COMPLETED);
        verifyNoInteractions(fraudMetrics);
    }

    @Test
    void shouldReturnIdenticalCompletedTransactionWithoutReprocessing() {
        // Arrange
        when(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID)).thenReturn(Optional.of(existingTransaction(EvaluationStatus.COMPLETED)));

        // Act
        TransactionCreationResultRecord result = transactionService.createTransaction(incomingRequest(), RECEIVED_AT);

        // Assert
        assertFalse(result.newlyCreated());

        // the original receivedAt is kept, not the receivedAt of the duplicate request
        assertResponse(result.transactionResponseDto(), EXISTING_RECEIVED_AT, EvaluationStatus.COMPLETED);

        verify(transactionRepository, never()).save(any());
        verifyNoInteractions(transactionEvaluationService);
        verify(dltReplayClaimService).markCompleted(TRANSACTION_ID, null);
        verify(fraudMetrics).recordDuplicateTransaction();
    }

    /**
     * Characterization test: describes the CURRENT implementation, not the desired long-term behaviour.
     *
     * An identical duplicate of a transaction that is not COMPLETED is returned as-is, without
     * re-evaluation and without marking any replay claim completed. Whether an unevaluated
     * transaction should be re-evaluated or reported differently is an open lifecycle question;
     * update this test when that behaviour is decided.
     */
    @ParameterizedTest(name = "existing status {0}")
    @EnumSource(value = EvaluationStatus.class, names = {"PENDING", "FAILED"})
    void characterizesIdenticalUnevaluatedDuplicateReturnedWithoutReevaluation(EvaluationStatus existingStatus) {
        // Arrange
        when(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID)).thenReturn(Optional.of(existingTransaction(existingStatus)));

        // Act
        TransactionCreationResultRecord result = transactionService.createTransaction(incomingRequest(), RECEIVED_AT);

        // Assert
        assertFalse(result.newlyCreated());
        assertResponse(result.transactionResponseDto(), EXISTING_RECEIVED_AT, existingStatus);

        verify(transactionRepository, never()).save(any());
        verifyNoInteractions(transactionEvaluationService);
        verify(dltReplayClaimService, never()).markCompleted(any(), any());
        verify(fraudMetrics).recordDuplicateTransaction();
    }

    @Test
    void shouldRejectExistingTransactionIdWithConflictingDetails() {
        // Arrange
        when(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID)).thenReturn(Optional.of(existingTransaction(EvaluationStatus.COMPLETED)));

        TransactionRequestDto conflicting = incomingRequest();
        conflicting.setAmount(new BigDecimal("9999.00"));

        // Act
        TransactionConflictException exception = assertThrows(TransactionConflictException.class,
                () -> transactionService.createTransaction(conflicting, RECEIVED_AT));

        // Assert
        assertEquals("Transaction ID already exists with different details", exception.getMessage());

        verify(transactionRepository, never()).save(any());
        verifyNoInteractions(transactionEvaluationService);
        verify(dltReplayClaimService, never()).markCompleted(any(), any());
        verifyNoInteractions(fraudMetrics);
    }

    @Test
    void shouldPropagateEvaluationFailureWithoutMarkingReplayCompleted() {
        // Arrange
        when(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID)).thenReturn(Optional.empty());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RuleEvaluationException failure = new RuleEvaluationException("Failed to evaluate rule: High Value", new IllegalStateException("boom"));
        doThrow(failure).when(transactionEvaluationService).evaluateTransaction(any(Transaction.class));

        // Act
        RuleEvaluationException thrown = assertThrows(RuleEvaluationException.class,
                () -> transactionService.createTransaction(incomingRequest(), RECEIVED_AT, REPLAY_ATTEMPT_ID));

        // Assert
        assertSame(failure, thrown);

        // This mock-based test does not prove database rollback.
        verify(transactionRepository).save(any(Transaction.class));
        verify(dltReplayClaimService, never()).markCompleted(any(), any());
        verifyNoInteractions(fraudMetrics);
    }

    @Test
    void shouldPropagateReplayAttemptIdWhenCreatingNewTransaction() {
        // Arrange
        when(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID)).thenReturn(Optional.empty());
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        TransactionCreationResultRecord result = transactionService.createTransaction(incomingRequest(), RECEIVED_AT, REPLAY_ATTEMPT_ID);

        // Assert
        assertTrue(result.newlyCreated());
        verify(transactionEvaluationService).evaluateTransaction(any(Transaction.class));
        verify(dltReplayClaimService).markCompleted(TRANSACTION_ID, REPLAY_ATTEMPT_ID);
        verifyNoMoreInteractions(dltReplayClaimService);
        verifyNoInteractions(fraudMetrics);
    }

    @Test
    void shouldPropagateReplayAttemptIdForIdenticalCompletedTransaction() {
        // Arrange
        when(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID)).thenReturn(Optional.of(existingTransaction(EvaluationStatus.COMPLETED)));

        // Act
        TransactionCreationResultRecord result = transactionService.createTransaction(incomingRequest(), RECEIVED_AT, REPLAY_ATTEMPT_ID);

        // Assert
        assertFalse(result.newlyCreated());
        assertResponse(result.transactionResponseDto(), EXISTING_RECEIVED_AT, EvaluationStatus.COMPLETED);

        verify(transactionRepository, never()).save(any());
        verifyNoInteractions(transactionEvaluationService);
        verify(dltReplayClaimService).markCompleted(TRANSACTION_ID, REPLAY_ATTEMPT_ID);
        verifyNoMoreInteractions(dltReplayClaimService);
        verify(fraudMetrics).recordDuplicateTransaction();
    }

    @Test
    void shouldReturnIdenticalDuplicateWhenMetricRecordingFails() {
        // Arrange
        when(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(existingTransaction(EvaluationStatus.COMPLETED)));

        doThrow(new IllegalStateException("Simulated metric recording failure"))
                .when(fraudMetrics).recordDuplicateTransaction();

        // Act
        TransactionCreationResultRecord result =
                transactionService.createTransaction(incomingRequest(), RECEIVED_AT);

        // Assert
        assertFalse(result.newlyCreated());

        assertResponse(
                result.transactionResponseDto(),
                EXISTING_RECEIVED_AT,
                EvaluationStatus.COMPLETED
        );

        verify(fraudMetrics).recordDuplicateTransaction();
        verify(transactionRepository, never()).save(any());
        verifyNoInteractions(transactionEvaluationService);
        verify(dltReplayClaimService).markCompleted(TRANSACTION_ID, null);
    }


    // =====================================================================
    // Test helpers
    // =====================================================================

    /** An incoming request with every field populated. */
    private static TransactionRequestDto incomingRequest() {
        TransactionRequestDto request = new TransactionRequestDto();
        request.setTransactionId(TRANSACTION_ID);
        request.setCustomerId("CUST-001");
        request.setAmount(new BigDecimal("1500.00"));
        request.setCurrency(Currency.ZAR);
        request.setTransactionType(TransactionType.TRANSFER);
        request.setTimestamp(TIMESTAMP);
        request.setDeviceId("DEVICE-001");
        request.setDeviceType(DeviceType.MOBILE);
        request.setLocation("Johannesburg");
        request.setCountry(Country.ZA);
        request.setIpAddress("196.25.1.10");
        request.setMerchantId("MERCHANT-001");
        request.setCategory(Category.ONLINE);
        return request;
    }

    /**
     * A stored transaction matching {@link #incomingRequest()}, built independently of the mapper.
     * The amount uses the database column scale of 4.
     */
    private static Transaction existingTransaction(EvaluationStatus status) {
        Transaction transaction = new Transaction();
        transaction.setTransactionId(TRANSACTION_ID);
        transaction.setCustomerId("CUST-001");
        transaction.setAmount(new BigDecimal("1500.0000"));
        transaction.setCurrency(Currency.ZAR);
        transaction.setTransactionType(TransactionType.TRANSFER);
        transaction.setTimestamp(TIMESTAMP);
        transaction.setDeviceId("DEVICE-001");
        transaction.setDeviceType(DeviceType.MOBILE);
        transaction.setLocation("Johannesburg");
        transaction.setCountry(Country.ZA);
        transaction.setIpAddress("196.25.1.10");
        transaction.setMerchantId("MERCHANT-001");
        transaction.setCategory(Category.ONLINE);
        transaction.setReceivedAt(EXISTING_RECEIVED_AT);
        transaction.setEvaluationStatus(status);
        return transaction;
    }

    private static void assertAllRequestFieldsMapped(Transaction saved) {
        assertEquals(TRANSACTION_ID, saved.getTransactionId());
        assertEquals("CUST-001", saved.getCustomerId());
        assertEquals(new BigDecimal("1500.00"), saved.getAmount());
        assertEquals(Currency.ZAR, saved.getCurrency());
        assertEquals(TransactionType.TRANSFER, saved.getTransactionType());
        assertEquals(TIMESTAMP, saved.getTimestamp());
        assertEquals("DEVICE-001", saved.getDeviceId());
        assertEquals(DeviceType.MOBILE, saved.getDeviceType());
        assertEquals("Johannesburg", saved.getLocation());
        assertEquals(Country.ZA, saved.getCountry());
        assertEquals("196.25.1.10", saved.getIpAddress());
        assertEquals("MERCHANT-001", saved.getMerchantId());
        assertEquals(Category.ONLINE, saved.getCategory());
    }

    private static void assertResponse(TransactionResponseDto response, Instant expectedReceivedAt, EvaluationStatus expectedStatus) {
        assertEquals(TRANSACTION_ID, response.getTransactionId());
        assertEquals(expectedReceivedAt, response.getReceivedAt());
        assertEquals(expectedStatus, response.getEvaluationStatus());
    }
}
