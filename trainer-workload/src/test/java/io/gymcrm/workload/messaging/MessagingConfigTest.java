package io.gymcrm.workload.messaging;

import org.apache.activemq.ActiveMQConnectionFactory;
import org.apache.activemq.RedeliveryPolicy;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagingConfigTest {

    @Test
    void redeliversWithoutLimitWithAGrowingDelayUpToTheMaximum() {
        MessagingProperties properties = new MessagingProperties("updates", "updates.DLQ", 4,
                Duration.ofSeconds(1), 2, Duration.ofMinutes(1));
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory();

        new MessagingConfig().redeliveryPolicy(properties).customize(factory);

        RedeliveryPolicy policy = factory.getRedeliveryPolicy();
        assertEquals(RedeliveryPolicy.NO_MAXIMUM_REDELIVERIES, policy.getMaximumRedeliveries(),
                "the listener decides when a message goes to the dead letter queue");
        assertEquals(1000, policy.getInitialRedeliveryDelay());
        assertTrue(policy.isUseExponentialBackOff());
        assertEquals(2000, policy.getNextRedeliveryDelay(1000));
        assertEquals(60_000, policy.getNextRedeliveryDelay(40_000), "never more than the maximum");
    }
}
