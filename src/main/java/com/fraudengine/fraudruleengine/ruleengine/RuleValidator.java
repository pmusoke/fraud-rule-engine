package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.enums.*;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Component
public class RuleValidator {

    public void validateRuleMetadata(RuleType ruleType, Integer weight) {

        if (ruleType == null) {
            throw new IllegalArgumentException("Rule type cannot be null");
        }

        if (ruleType == RuleType.SOFT) {

            if (weight == null || weight <= 0) {
                throw new IllegalArgumentException("Weight must be positive for soft rule");
            }
        }

        if (ruleType == RuleType.HARD) {

            if (weight != null) {
                throw new IllegalArgumentException("Hard rule should not have a weight");
            }


        }
    }

    public void validateRule(RuleNode ruleNode) {

        if (ruleNode == null) {
            throw new IllegalArgumentException("Rule node cannot be null");
        }

        if (ruleNode instanceof ConditionGroup conditionGroup) {

            // obtain the operator of the condition group
            String operator = conditionGroup.getOperator();

            // check if the operator is an AND or an OR. throw exception if it is neither
            if ( !Objects.equals(operator, "AND") && !Objects.equals(operator, "OR")) {
                throw new IllegalArgumentException("Unsupported operator: " + operator);
            }

            // determine if the condition group has no children or the children or null. throw exception
            if (conditionGroup.getChildren() == null || conditionGroup.getChildren().isEmpty()) {
                throw new IllegalArgumentException("Condition group cannot be empty or null");
            }

            // obtain the children of the condition group
            List<RuleNode> children = conditionGroup.getChildren();

            // for each child, validate the rule
            for (int i = 0; i < children.size(); i++) {
                RuleNode child = children.get(i);
                validateRule(child);
            }
        } else if (ruleNode instanceof Condition condition) {

            // obtain the condition field
            String conditionField = condition.getField();

            // validate the field
            validateField(conditionField);

            // obtain the operator
            String conditionOperator = condition.getOperator();

            // validate the operator
            validateOperator(conditionField, conditionOperator);

            // obtain the value
            Object conditionValue = condition.getValue();

            // validate the value
            validateValue(conditionField, conditionValue);



        } else {
            throw new IllegalArgumentException("Unsupported rule node type: " + ruleNode.getClass().getSimpleName());
        }


    }

    private void validateField(String field) {

        if (field == null) {
            throw new IllegalArgumentException("Transaction field cannot be null.");
        }

        switch (field) {
            case "customerId", "amount", "currency", "transactionType", "timestamp", "deviceId", "deviceType",
                 "location", "country", "ipAddress", "merchantId", "category":
                return;
            default:
                throw new IllegalArgumentException("unsupported transaction field: " + field);
        }
    }

    private void validateOperator(String field, String operator) {

        if (operator == null) {
            throw new IllegalArgumentException("Rule operator cannot be null.");
        }

        switch (field) {
            case "amount", "timestamp":
                switch (operator) {
                    case "GT", "GTE", "EQ", "LT", "LTE":
                        return;

                    default:
                        throw new IllegalArgumentException("Unsupported Rule Operator: " + operator + " for field: " + field);
                }

            default:
                switch (operator) {
                    case "EQ", "NEQ":
                        return;

                    default:
                        throw new IllegalArgumentException("Unsupported Rule Operator: " + operator + " for field: " + field);
                }

        }
    }

    private void validateValue(String field, Object value) {

        if (value == null) {
            throw new IllegalArgumentException("Rule value cannot be null");
        }

        switch (field) {
            case "amount":
                if (value instanceof Number number) {
                    return;
                } else {
                    throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                }

            case "timestamp":
                if (value instanceof String valueString) {

                    try {
                        Instant.parse(valueString);
                        return;
                    } catch (DateTimeException dte) {
                        throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                    }

                } else {
                    throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                }

            case "customerId", "deviceId", "location", "ipAddress", "merchantId":
                if (value instanceof String) {
                    return;
                } else {
                    throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                }

            case "category":
                if (value instanceof String valueString) {
                    try {
                        Category.valueOf(valueString);
                        return;
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("Category " + valueString + " is not valid");
                    }
                } else {
                    throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                }

            case "deviceType":
                if (value instanceof String valueString) {
                    try {
                        DeviceType.valueOf(valueString);
                        return;
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("deviceType " + valueString + " is not valid");
                    }
                } else {
                    throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                }

            case "transactionType":
                if (value instanceof String valueString) {
                    try {
                        TransactionType.valueOf(valueString);
                        return;
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("transactionType " + valueString + " is not valid");
                    }
                } else {
                    throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                }

            case "country":
                if (value instanceof String valueString) {
                    try {
                        Country.valueOf(valueString);
                        return;
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("Country " + valueString + " is not valid");
                    }
                } else {
                    throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                }


            case "currency":
                if (value instanceof String valueString) {
                    try {
                        Currency.valueOf(valueString);
                        return;
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("Currency " + valueString + " is not valid");
                    }
                } else {
                    throw new IllegalArgumentException("Value: " + value + " is invalid for field: " + field);
                }



            default:
                throw new IllegalArgumentException("unsupported transaction field: " + field);

        }
    }
}
