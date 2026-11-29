package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.UpdateFraudConfigurationDto;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exercises UpdateFraudConfigurationDto through real Jackson 3 deserialisation followed by Jakarta Bean Validation,
 * mirroring what happens to a PUT /api/v1/fraud-configuration request body before it reaches the service.
 * <p>
 * Two rejection mechanisms are distinguished:
 * <ul>
 *     <li>Deserialisation: non-integer JSON tokens and values outside the Java type's range never produce a DTO.</li>
 *     <li>Validation: well-formed integers outside the business range produce constraint violations.</li>
 * </ul>
 */
class UpdateFraudConfigurationDtoValidationTest {

    private static final long MAX_THRESHOLD = 9_007_199_254_740_991L;

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    // ---------------------------------------------------------------------
    // fraudThreshold
    // ---------------------------------------------------------------------

    @ParameterizedTest(name = "threshold {0} is accepted")
    @ValueSource(strings = {"1", "70", "100", "9007199254740991"})
    void shouldAcceptThresholdsWithinRange(String threshold) {

        UpdateFraudConfigurationDto dto = deserialize(body(threshold, "1", "\"Reason\""));

        assertEquals(Long.parseLong(threshold), dto.getFraudThreshold());
        assertTrue(validator.validate(dto).isEmpty());
    }

    @ParameterizedTest(name = "threshold {0} fails validation")
    @ValueSource(strings = {"0", "-1", "-70", "null", "9007199254740992", "9223372036854775807"})
    void shouldRejectThresholdsOutsideRangeOrNull(String threshold) {

        UpdateFraudConfigurationDto dto = deserialize(body(threshold, "1", "\"Reason\""));

        assertOnlyViolationOn(dto, "fraudThreshold");
    }

    @Test
    void shouldRejectMissingThreshold() {

        UpdateFraudConfigurationDto dto = deserialize("{\"expectedVersion\":1,\"changeReason\":\"Reason\"}");

        assertNull(dto.getFraudThreshold());
        assertOnlyViolationOn(dto, "fraudThreshold");
    }

    @Test
    void shouldReportMaximumThresholdMessage() {

        UpdateFraudConfigurationDto dto = deserialize(body("9007199254740992", "1", "\"Reason\""));

        Set<ConstraintViolation<UpdateFraudConfigurationDto>> violations = validator.validate(dto);

        assertEquals(1, violations.size());
        assertEquals("Fraud threshold must not exceed 9007199254740991", violations.iterator().next().getMessage());
    }

    @ParameterizedTest(name = "threshold {0} cannot be deserialised")
    @ValueSource(strings = {
            "9223372036854775808",           // Long.MAX_VALUE + 1
            "99999999999999999999999999",    // far beyond Long range
            "-9223372036854775809",          // Long.MIN_VALUE - 1
            "70.5",
            "70.0",
            "7e1",
            "1E2",
            "\"70\"",
            "\"9007199254740991\"",
            "true",
            "false",
            "[70]",
            "{\"value\":70}"
    })
    void shouldRejectNonIntegerOrOverflowingThresholdTokens(String threshold) {

        assertThrows(JacksonException.class, () -> deserialize(body(threshold, "1", "\"Reason\"")));
    }

    // ---------------------------------------------------------------------
    // expectedVersion
    // ---------------------------------------------------------------------

    @ParameterizedTest(name = "expectedVersion {0} is accepted")
    @ValueSource(strings = {"1", "2", "2147483647"})
    void shouldAcceptPositiveExpectedVersions(String expectedVersion) {

        UpdateFraudConfigurationDto dto = deserialize(body("70", expectedVersion, "\"Reason\""));

        assertEquals(Integer.parseInt(expectedVersion), dto.getExpectedVersion());
        assertTrue(validator.validate(dto).isEmpty());
    }

    @ParameterizedTest(name = "expectedVersion {0} fails validation")
    @ValueSource(strings = {"0", "-1", "null"})
    void shouldRejectNonPositiveOrNullExpectedVersion(String expectedVersion) {

        UpdateFraudConfigurationDto dto = deserialize(body("70", expectedVersion, "\"Reason\""));

        assertOnlyViolationOn(dto, "expectedVersion");
    }

    @Test
    void shouldRejectMissingExpectedVersion() {

        UpdateFraudConfigurationDto dto = deserialize("{\"fraudThreshold\":70,\"changeReason\":\"Reason\"}");

        assertOnlyViolationOn(dto, "expectedVersion");
    }

    @ParameterizedTest(name = "expectedVersion {0} cannot be deserialised")
    @ValueSource(strings = {
            "2147483648",                    // Integer.MAX_VALUE + 1
            "-2147483649",                   // Integer.MIN_VALUE - 1
            "9223372036854775808",
            "1.5",
            "1.0",
            "\"1\"",
            "true",
            "[1]"
    })
    void shouldRejectNonIntegerOrOverflowingExpectedVersionTokens(String expectedVersion) {

        assertThrows(JacksonException.class, () -> deserialize(body("70", expectedVersion, "\"Reason\"")));
    }

    // ---------------------------------------------------------------------
    // changeReason
    // ---------------------------------------------------------------------

    @Test
    void shouldAcceptChangeReasonOfMaximumLength() {

        UpdateFraudConfigurationDto dto = deserialize(body("70", "1", "\"" + "x".repeat(255) + "\""));

        assertTrue(validator.validate(dto).isEmpty());
    }

    @ParameterizedTest(name = "changeReason {0} fails validation")
    @ValueSource(strings = {"null", "\"\"", "\"   \""})
    void shouldRejectMissingOrBlankChangeReason(String changeReason) {

        UpdateFraudConfigurationDto dto = deserialize(body("70", "1", changeReason));

        assertOnlyViolationOn(dto, "changeReason");
    }

    @Test
    void shouldRejectChangeReasonAboveMaximumLength() {

        UpdateFraudConfigurationDto dto = deserialize(body("70", "1", "\"" + "x".repeat(256) + "\""));

        assertOnlyViolationOn(dto, "changeReason");
    }

    // ---------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------

    private static String body(String fraudThreshold, String expectedVersion, String changeReason) {
        return "{\"fraudThreshold\":" + fraudThreshold
                + ",\"expectedVersion\":" + expectedVersion
                + ",\"changeReason\":" + changeReason + "}";
    }

    private UpdateFraudConfigurationDto deserialize(String json) {
        return objectMapper.readValue(json, UpdateFraudConfigurationDto.class);
    }

    private static void assertOnlyViolationOn(UpdateFraudConfigurationDto dto, String field) {

        Set<ConstraintViolation<UpdateFraudConfigurationDto>> violations = validator.validate(dto);

        assertFalse(violations.isEmpty(), "expected a violation on " + field);
        violations.forEach(violation ->
                assertEquals(field, violation.getPropertyPath().toString(), violation.toString()));
    }
}
