package rx.processor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import rx.common.Events;
import tools.jackson.databind.ObjectMapper;

@Testcontainers
@SpringBootTest(properties = {"rx.jwt.secret=test-secret-test-secret-test-secret",
        "rx.retry.initial-ms=100", "rx.retry.max-elapsed-ms=2000"})
@AutoConfigureMockMvc
class ProcessorFlowTest {
    @Container @ServiceConnection
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7");

    @Container @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    @Autowired KafkaTemplate<String, String> template;
    @Autowired ObjectMapper json;
    @Autowired AuditRepository audit;
    @Autowired MockMvc mvc;
    @MockitoSpyBean EligibilityService eligibility;

    private Events.Submitted claim() {
        return new Events.Submitted(UUID.randomUUID(), UUID.randomUUID(), "SYN-000001",
                "00000000001", 30, 30, Instant.now());
    }

    private void send(String payload) throws Exception {
        template.send(Events.SUBMITTED, "k", payload).get();
    }

    private long entries(Events.Submitted c) {
        return audit.findByPrescriptionIdOrderByRecordedAt(c.prescriptionId().toString()).size();
    }

    @Test
    void redeliveredEventLeavesOneRedactedAuditEntryBehindARoleCheck() throws Exception {
        var c = claim();
        send(json.writeValueAsString(c));
        send(json.writeValueAsString(c));
        verify(eligibility, org.mockito.Mockito.timeout(30000).times(2)).decide(c);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(entries(c)).isEqualTo(1));

        String url = "/api/v1/audit/" + c.prescriptionId();
        mvc.perform(get(url).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isForbidden());
        mvc.perform(get(url).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_AUDITOR"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].member").value("****0001"));
    }

    @Test
    void transientFailureIsRetriedUntilItSucceeds() throws Exception {
        var c = claim();
        doThrow(new IllegalStateException("eligibility unavailable"))
                .doThrow(new IllegalStateException("eligibility unavailable"))
                .doCallRealMethod().when(eligibility).decide(c);
        send(json.writeValueAsString(c));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(entries(c)).isEqualTo(1));
        verify(eligibility, times(3)).decide(c);
    }

    @Test
    void unreadableMessageLandsOnTheDeadLetterTopic() throws Exception {
        send("not json");
        try (var consumer = new KafkaConsumer<>(Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "dlt-check",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(KafkaConfig.DLT));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                for (var r : consumer.poll(Duration.ofMillis(500))) {
                    if (r.value().equals("not json")) return true;
                }
                return false;
            });
        }
    }
}
