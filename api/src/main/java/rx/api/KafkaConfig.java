package rx.api;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;
import rx.common.Events;
import tools.jackson.core.JacksonException;

@Configuration
class KafkaConfig {
    static final String DLT = Events.DECIDED + "-dlt";

    @Bean NewTopic submitted() { return TopicBuilder.name(Events.SUBMITTED).partitions(3).build(); }
    @Bean NewTopic decided() { return TopicBuilder.name(Events.DECIDED).partitions(3).build(); }
    @Bean NewTopic deadLetters() { return TopicBuilder.name(DLT).partitions(3).build(); }

    /** A decision must never vanish: retry (covers optimistic-lock clashes), then dead-letter. */
    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<String, String> kafka) {
        var backOff = new ExponentialBackOff(500, 2.0);
        backOff.setMaxElapsedTime(15_000);
        var handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafka), backOff);
        handler.addNotRetryableExceptions(JacksonException.class);
        return handler;
    }
}
