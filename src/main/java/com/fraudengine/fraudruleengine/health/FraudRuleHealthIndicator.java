package com.fraudengine.fraudruleengine.health;

import com.fraudengine.fraudruleengine.repository.RuleRepository;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Component
public class FraudRuleHealthIndicator implements HealthIndicator {

    private final RuleRepository ruleRepository;

    public FraudRuleHealthIndicator(RuleRepository ruleRepository) {
        this.ruleRepository = ruleRepository;
    }

    @Override
    public Health health() {

        try {
            ruleRepository.findRulesByActive(true);

            return Health.up().build();

        } catch (Exception exception) {

            return Health.down(exception).build();
        }
    }
}