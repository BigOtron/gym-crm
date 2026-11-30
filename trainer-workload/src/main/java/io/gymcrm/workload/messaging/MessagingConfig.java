package io.gymcrm.workload.messaging;

import lombok.extern.slf4j.Slf4j;
import org.apache.activemq.RedeliveryPolicy;
import org.springframework.boot.activemq.autoconfigure.ActiveMQConnectionFactoryCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@EnableConfigurationProperties(MessagingProperties.class)
public class MessagingConfig {

    /**
     * When the listener fails, its transaction is rolled back and ActiveMQ delivers the message again after a
     * growing delay (1 s, 2 s, 4 s, ... with the defaults, never more than max-redelivery-delay). Meanwhile the
     * single consumer waits, so the messages behind it keep their order.
     * <p>
     * ActiveMQ itself retries without limit: the listener decides when to give up. A message that fails to
     * process goes to the dead letter queue on attempt max-attempts; one that fails only because the database
     * is unreachable is retried until the database is back.
     */
    @Bean
    public ActiveMQConnectionFactoryCustomizer redeliveryPolicy(MessagingProperties properties) {
        return factory -> {
            RedeliveryPolicy policy = factory.getRedeliveryPolicy();
            policy.setMaximumRedeliveries(RedeliveryPolicy.NO_MAXIMUM_REDELIVERIES);
            policy.setInitialRedeliveryDelay(properties.redeliveryDelay().toMillis());
            policy.setRedeliveryDelay(properties.redeliveryDelay().toMillis());
            policy.setUseExponentialBackOff(true);
            policy.setBackOffMultiplier(properties.backOffMultiplier());
            policy.setMaximumRedeliveryDelay(properties.maxRedeliveryDelay().toMillis());
            log.info("Workload queue {}: {} attempts per message, then dead letter queue {}; retried without "
                    + "limit while the database is unreachable", properties.queue(), properties.maxAttempts(),
                    properties.deadLetterQueue());
        };
    }
}
