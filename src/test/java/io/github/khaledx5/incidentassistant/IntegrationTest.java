package io.github.khaledx5.incidentassistant;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * The whole application against a real Kafka and PostgreSQL, with fake models.
 *
 * <p>Tests with only this annotation share one application context, so the containers start once.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
        properties = {"spring.ai.model.embedding=none", "spring.ai.model.chat=none", "messaging.retry.delay=50ms"})
@AutoConfigureMockMvc
// Tests get no Prometheus registry otherwise.
@AutoConfigureMetrics(export = true)
@Import({
    KafkaTestConfiguration.class,
    PostgresTestConfiguration.class,
    FakeEmbeddingConfiguration.class,
    FakeChatConfiguration.class
})
public @interface IntegrationTest {}
