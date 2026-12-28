package rx.processor;

import java.util.Optional;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/** Synthetic rules. None of these reflect any real benefit plan. */
@Configuration
class Rules {
    static final Set<String> FORMULARY = Set.of("00000000001", "00000000002", "00000000003");

    @Bean @Order(1)
    EligibilityRule activeMember() {
        // Synthetic convention: member ids ending in 0 have lapsed coverage.
        return c -> c.memberId().endsWith("0") ? Optional.of("MEMBER_INACTIVE") : Optional.empty();
    }

    @Bean @Order(2)
    EligibilityRule onFormulary() {
        return c -> FORMULARY.contains(c.ndc()) ? Optional.empty() : Optional.of("NOT_ON_FORMULARY");
    }

    @Bean @Order(3)
    EligibilityRule dailyQuantity() {
        return c -> c.quantity() > c.daysSupply() * 4 ? Optional.of("QUANTITY_LIMIT") : Optional.empty();
    }
}
