package rx.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import rx.common.Events;
import tools.jackson.databind.ObjectMapper;

@Testcontainers
@SpringBootTest(properties = {"rx.jwt.secret=test-secret-test-secret-test-secret", "rx.outbox.delay=100ms"})
@AutoConfigureMockMvc
class PrescriptionFlowTest {
    @Container @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Container @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    @Autowired MockMvc mvc;
    @Autowired OutboxRepository outbox;
    @Autowired PrescriptionRepository prescriptions;
    @Autowired KafkaTemplate<String, String> template;
    @Autowired ObjectMapper json;

    static RequestPostProcessor role(String r) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + r));
    }

    static String body(String member, int quantity) {
        return """
                {"memberId":"%s","ndc":"00000000001","quantity":%d,"daysSupply":30}""".formatted(member, quantity);
    }

    private String submit(String key, String member) throws Exception {
        var res = mvc.perform(post("/api/v1/prescriptions").with(role("PHARMACIST"))
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                        .content(body(member, 30)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("X-Correlation-ID"))
                .andExpect(jsonPath("$.member").value("****" + member.substring(member.length() - 4)))
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asString();
    }

    @Test
    void sameKeyReplaysAndDifferentBodyConflicts() throws Exception {
        String id = submit("key-replay-1", "SYN-100001");
        mvc.perform(post("/api/v1/prescriptions").with(role("PHARMACIST")).header("Idempotency-Key", "key-replay-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body("SYN-100001", 30)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        mvc.perform(post("/api/v1/prescriptions").with(role("PHARMACIST")).header("Idempotency-Key", "key-replay-1")
                        .contentType(MediaType.APPLICATION_JSON).content(body("SYN-100001", 31)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void outboxPublishesAndADecisionAppliesExactlyOnce() throws Exception {
        String id = submit("key-decide-1", "SYN-200002");
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(outbox.findAll()).allMatch(m -> m.getPublishedAt() != null));

        var approved = new Events.Decided(UUID.randomUUID(), UUID.fromString(id), true, "ELIGIBLE", java.time.Instant.now());
        var late = new Events.Decided(UUID.randomUUID(), UUID.fromString(id), false, "LATE", java.time.Instant.now());
        template.send(Events.DECIDED, id, json.writeValueAsString(approved)).get();
        template.send(Events.DECIDED, id, json.writeValueAsString(late)).get();

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(
                prescriptions.findById(UUID.fromString(id)).orElseThrow().getStatus())
                .isEqualTo(Prescription.Status.APPROVED));
        // The second decision shares the partition, so give it time to arrive and be ignored.
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(
                prescriptions.findById(UUID.fromString(id)).orElseThrow().getReason()).isEqualTo("ELIGIBLE"));
    }

    @Test
    void unreadableDecisionLandsOnTheDeadLetterTopic() throws Exception {
        template.send(Events.DECIDED, "bad", "not json").get();
        try (var consumer = new org.apache.kafka.clients.consumer.KafkaConsumer<>(java.util.Map.<String, Object>of(
                "bootstrap.servers", kafka.getBootstrapServers(), "group.id", "dlt-check",
                "auto.offset.reset", "earliest"),
                new org.apache.kafka.common.serialization.StringDeserializer(),
                new org.apache.kafka.common.serialization.StringDeserializer())) {
            consumer.subscribe(java.util.List.of(KafkaConfig.DLT));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                for (var r : consumer.poll(Duration.ofMillis(500))) {
                    if (r.value().equals("not json")) return true;
                }
                return false;
            });
        }
    }

    @Test
    void listFiltersSearchesAndPages() throws Exception {
        submit("key-list-0001", "SYN-300003");
        mvc.perform(get("/api/v1/prescriptions").param("q", "syn-3000").param("size", "1").with(role("VIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get("/api/v1/prescriptions").param("q", "%").param("status", "PENDING").with(role("VIEWER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/prescriptions").param("size", "500").with(role("VIEWER")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/prescriptions/stats").with(role("VIEWER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.PENDING").isNumber());
    }

    @Test
    void rejectsBadInputMissingTokensAndWrongRoles() throws Exception {
        mvc.perform(get("/api/v1/prescriptions")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/prescriptions").with(role("VIEWER")).header("Idempotency-Key", "key-role-0001")
                        .contentType(MediaType.APPLICATION_JSON).content(body("SYN-100001", 30)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/prescriptions").with(role("PHARMACIST")).header("Idempotency-Key", "key-bad-00001")
                        .contentType(MediaType.APPLICATION_JSON).content(body("123-45-6789", 30)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/prescriptions/" + UUID.randomUUID()).with(role("VIEWER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void publishesTheOpenApiContract() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/prescriptions'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/prescriptions'].post.responses['409']").exists())
                .andDo(r -> java.nio.file.Files.writeString(java.nio.file.Path.of("target/openapi.json"),
                        r.getResponse().getContentAsString()));
    }
}
