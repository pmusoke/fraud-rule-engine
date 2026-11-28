package com.fraudengine.fraudruleengine.startup;

import com.fraudengine.fraudruleengine.repository.RuleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.stereotype.Component;

@Component
public class FraudEngineStartupRunner implements ApplicationRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(FraudEngineStartupRunner.class);

    private final RuleRepository ruleRepository;
    private final KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;
    private final boolean kafkaListenerAutoStartup;

    public FraudEngineStartupRunner(
            RuleRepository ruleRepository,
            KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry,
            @Value("${spring.kafka.listener.auto-startup:true}")
            boolean kafkaListenerAutoStartup) {

        this.ruleRepository = ruleRepository;
        this.kafkaListenerEndpointRegistry = kafkaListenerEndpointRegistry;
        this.kafkaListenerAutoStartup = kafkaListenerAutoStartup;
    }

    @Override
    public void run(ApplicationArguments args) {

        try {
            ruleRepository.findRulesByActive(true);

            logger.info("STARTUP_RULE_RETRIEVAL_SUCCESSFUL");

        } catch (Exception exception) {

            logger.error("STARTUP_RULE_RETRIEVAL_FAILED", exception);

            throw new IllegalStateException(
                    "Unable to retrieve fraud rules during startup",
                    exception);
        }

        if (kafkaListenerAutoStartup) {

            kafkaListenerEndpointRegistry.getListenerContainers()
                    .forEach(container -> container.start());

            logger.info("KAFKA_LISTENER_START_REQUESTED");

        } else {

            logger.info("KAFKA_LISTENER_STARTUP_DISABLED");
        }
    }
}
