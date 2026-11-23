package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.enums.*;
import com.fraudengine.fraudruleengine.record.TransactionEvaluationInput;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Component
public class RuleEvaluator {

    private final TransactionFieldRetriever transactionFieldRetriever= new TransactionFieldRetriever();

    public boolean evaluate(TransactionEvaluationInput transactionEvaluationInput, RuleNode ruleNode) {

        if (ruleNode instanceof Condition condition) {
            // call evaluateCondition function
            return evaluateCondition(transactionEvaluationInput, condition);
        }

        if (ruleNode instanceof ConditionGroup conditionGroup) {

            // check if the condition group has children
            if ( conditionGroup.getChildren() == null || conditionGroup.getChildren().isEmpty()) {
                throw new IllegalArgumentException("Condition group cannot be empty");
            }


            // obtain the conditionGroup Operator
            String operator = conditionGroup.getOperator();

            // if it is an AND operator
            if (Objects.equals(operator, "AND")) {
                // get the conditionGroup children
                List<RuleNode> children = conditionGroup.getChildren();


                // for each child,
                for (int i = 0; i < children.size(); i++) {

                    // fetch the child
                    RuleNode child = children.get(i);

                    // call the evaluate function
                    boolean status = evaluate(transactionEvaluationInput, child);

                    // if status is false
                    if (!status) {
                        return false;
                    }

                }

                // if made it to end of loop, status is true
                return true;

            } else if (Objects.equals(operator, "OR")) {
                // get the condition group children
                List<RuleNode> children = conditionGroup.getChildren();

                // for each child
                for (int i = 0; i < children.size(); i++) {

                    // fetch the child
                    RuleNode child = children.get(i);

                    // call the evaluate function
                    boolean status = evaluate(transactionEvaluationInput, child);

                    // if status is true, return true
                    if (status) {
                        return true;
                    }

                }

                // outside of the loop, return false
                return false;



            }


        }

        throw new IllegalArgumentException("Unsupported rule node or condition value type");
    }

    private boolean evaluateCondition(TransactionEvaluationInput transactionEvaluationInput, Condition condition) {

        // get the field from condition object
        String conditionField = condition.getField();

        // obtain the condition operator
        String conditionOperator = condition.getOperator();

        //obtain the condition value
        Object conditionValue = condition.getValue();

        // use that field to get the field value from the transaction object
        Object transactionValue = transactionFieldRetriever.retrieve(transactionEvaluationInput, conditionField);

        // assess if the transaction value is null
        if ( transactionValue == null) {
            return false;
        }

        // assess if transaction meets the condition:

        // if transaction value is amount
        if (transactionValue instanceof BigDecimal transactionValueBigDecimal) {

            // if condition value is amount
            if (conditionValue instanceof Number number) {
                BigDecimal conditionalValueBigDecimal = new BigDecimal(conditionValue.toString());

                return switch (conditionOperator) {
                    case "GT" -> transactionValueBigDecimal.compareTo(conditionalValueBigDecimal) > 0;
                    case "GTE" -> transactionValueBigDecimal.compareTo(conditionalValueBigDecimal) >= 0;
                    case "EQ" -> transactionValueBigDecimal.compareTo(conditionalValueBigDecimal) == 0;
                    case "LT" -> transactionValueBigDecimal.compareTo(conditionalValueBigDecimal) < 0;
                    case "LTE" -> transactionValueBigDecimal.compareTo(conditionalValueBigDecimal) <= 0;
                    default ->
                            throw new IllegalArgumentException("Unsupported comparison operator: " + conditionOperator);
                };


            }

        }

        // if transaction value is a string
        if (transactionValue instanceof String transactionValueString) {
            if (conditionValue instanceof String conditionValueString) {

                return switch(conditionOperator) {
                    case "EQ" -> Objects.equals(transactionValueString, conditionValueString);
                    case "NEQ" -> (!Objects.equals(transactionValueString, conditionValueString));
                    default -> throw new IllegalArgumentException("Unsupported comparison operator: " + conditionOperator);
                };
            }
        }

        // if transaction value is a TransactionType enum
        if(transactionValue instanceof TransactionType transactionType) {
            if (conditionValue instanceof String conditionValueString) {
                TransactionType conditionValueTransactionType = TransactionType.valueOf(conditionValueString);

                return switch(conditionOperator) {
                    case "EQ" -> transactionType == conditionValueTransactionType;
                    case "NEQ" -> transactionType != conditionValueTransactionType;
                    default -> throw new IllegalArgumentException("Unsupported comparison operator: " + conditionOperator);
                };
            }
        }

        // if transaction value is a DeviceType enum
        if(transactionValue instanceof DeviceType deviceType) {
            if (conditionValue instanceof String conditionValueString) {
                DeviceType conditionValueDeviceType = DeviceType.valueOf(conditionValueString);

                return switch(conditionOperator) {
                    case "EQ" -> deviceType == conditionValueDeviceType;
                    case "NEQ" -> deviceType != conditionValueDeviceType;
                    default -> throw new IllegalArgumentException("Unsupported comparison operator: " + conditionOperator);
                };
            }
        }

        // if transaction value is a Category enum
        if(transactionValue instanceof Category category) {
            if (conditionValue instanceof String conditionValueString) {
                Category conditionValueCategory = Category.valueOf(conditionValueString);

                return switch(conditionOperator) {
                    case "EQ" -> category == conditionValueCategory;
                    case "NEQ" -> category != conditionValueCategory;
                    default -> throw new IllegalArgumentException("Unsupported comparison operator: " + conditionOperator);
                };
            }
        }

        // if transaction value is a Country enum
        if(transactionValue instanceof Country country) {
            if (conditionValue instanceof String conditionValueString) {
                Country conditionValueCountry = Country.valueOf(conditionValueString);

                return switch(conditionOperator) {
                    case "EQ" -> country == conditionValueCountry;
                    case "NEQ" -> country != conditionValueCountry;
                    default -> throw new IllegalArgumentException("Unsupported comparison operator: " + conditionOperator);
                };
            }
        }

        // if transaction value is a Currency enum
        if(transactionValue instanceof Currency currency) {
            if (conditionValue instanceof String conditionValueString) {
                Currency conditionValueCurrency = Currency.valueOf(conditionValueString);

                return switch(conditionOperator) {
                    case "EQ" -> currency == conditionValueCurrency;
                    case "NEQ" -> currency != conditionValueCurrency;
                    default -> throw new IllegalArgumentException("Unsupported comparison operator: " + conditionOperator);
                };
            }
        }

        // if transaction value is an Instant
        if (transactionValue instanceof Instant transactionTimestamp) {
            if (conditionValue instanceof String conditionValueString) {
                Instant conditionTimestamp = Instant.parse(conditionValueString);

                return switch(conditionOperator) {
                    case "GT" -> transactionTimestamp.compareTo(conditionTimestamp) > 0;
                    case "GTE" -> transactionTimestamp.compareTo(conditionTimestamp) >= 0;
                    case "EQ" -> transactionTimestamp.compareTo(conditionTimestamp) == 0;
                    case "LT" -> transactionTimestamp.compareTo(conditionTimestamp) < 0;
                    case "LTE" -> transactionTimestamp.compareTo(conditionTimestamp) <= 0;
                    default -> throw new IllegalArgumentException("Unsupported comparison operator: " + conditionOperator);
                };
            }
        }

        // if the condition value proves to be invalid, above blocks are skipped
        throw new IllegalArgumentException("Unsupported condition value for field: " + conditionField + ".Received: " + conditionValue);

    }
}
