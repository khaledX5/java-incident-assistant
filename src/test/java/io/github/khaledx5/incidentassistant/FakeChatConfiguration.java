package io.github.khaledx5.incidentassistant;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Stands in for the real chat model. Use it with {@code spring.ai.model.chat=none}. */
@TestConfiguration(proxyBeanMethods = false)
public class FakeChatConfiguration {

    @Bean
    FakeChatModel fakeChatModel() {
        return new FakeChatModel();
    }
}
