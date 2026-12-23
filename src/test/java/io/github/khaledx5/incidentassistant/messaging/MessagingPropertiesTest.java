package io.github.khaledx5.incidentassistant.messaging;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class MessagingPropertiesTest {

    @Test
    void needsAtLeastOneAttempt() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new MessagingProperties.Retry(0, Duration.ZERO, 1, Duration.ZERO))
                .withMessageContaining("messaging.retry.attempts");
    }
}
