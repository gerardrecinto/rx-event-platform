package rx.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import rx.common.Events;

class EligibilityServiceTest {
    private final Rules rules = new Rules();
    private final EligibilityService service = new EligibilityService(
            java.util.List.of(rules.activeMember(), rules.onFormulary(), rules.dailyQuantity()));

    private Events.Submitted claim(String member, String ndc, int quantity) {
        return new Events.Submitted(UUID.randomUUID(), UUID.randomUUID(), member, ndc, quantity, 30, Instant.now());
    }

    @ParameterizedTest
    @CsvSource({
        "SYN-000001, 00000000001, 30,  ELIGIBLE",
        "SYN-000010, 00000000001, 30,  MEMBER_INACTIVE",
        "SYN-000001, 99999999999, 30,  NOT_ON_FORMULARY",
        "SYN-000001, 00000000001, 120, ELIGIBLE",
        "SYN-000001, 00000000001, 121, QUANTITY_LIMIT",
    })
    void appliesRules(String member, String ndc, int quantity, String reason) {
        assertThat(service.decide(claim(member, ndc, quantity)).reason()).isEqualTo(reason);
    }

    @Test
    void redeliveryProducesTheSameDecision() {
        var c = claim("SYN-000001", "00000000001", 30);
        assertThat(service.decide(c)).isEqualTo(service.decide(c));
    }
}
