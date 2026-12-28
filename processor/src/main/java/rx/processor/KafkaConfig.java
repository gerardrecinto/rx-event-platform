package rx.processor;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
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
    static final String DLT = Events.SUBMITTED + "-dlt";

    @Bean NewTopic submitted() { return TopicBuilder.name(Events.SUBMITTED).partitions(3).build(); }
    @Bean NewTopic decided() { return TopicBuilder.name(Events.DECIDED).partitions(3).build(); }
    @Bean NewTopic deadLetters() { return TopicBuilder.name(DLT).partitions(3).build(); }

    /** Transient errors back off and retry; unreadable messages go straight to the dead-letter topic. */
    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<String, String> kafka,
                                     @Value("${rx.retry.initial-ms:500}") long initial,
                                     @Value("${rx.retry.max-elapsed-ms:15000}") long maxElapsed) {
        var backOff = new ExponentialBackOff(initial, 2.0);
        backOff.setMaxElapsedTime(maxElapsed);
        var handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(kafka), backOff);
        handler.addNotRetryableExceptions(JacksonException.class);
        return handler;
    }
}
