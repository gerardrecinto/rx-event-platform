package rx.processor;

import java.util.Optional;
import rx.common.Events;

/** One rule, one reason to reject. New rules are new beans; the service does not change. */
interface EligibilityRule {
    Optional<String> reject(Events.Submitted claim);
}
