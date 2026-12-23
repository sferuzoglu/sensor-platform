package com.sefa.alarm.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxJpaRepository repository;
    private final KafkaTemplate<Object, Object> kafkaTemplate;

    public OutboxRelay(OutboxJpaRepository repository, ProducerFactory<Object, Object> producerFactory) {

        this.repository = repository;
        this.kafkaTemplate = new KafkaTemplate<>(producerFactory,
                Map.of(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class));
    }

    @Scheduled(fixedDelay = 500)
    public void relay() {

        List<OutboxEntity> entities = repository.findTop100ByPublishedAtIsNullOrderByIdAsc();

        for (OutboxEntity entity : entities) {

            try {
                kafkaTemplate.send(KafkaTopicConfig.SENSOR_ALARMS, entity.getMessageKey(), entity.getPayload()).get(5,
                        TimeUnit.SECONDS);

                entity.markPublished(Instant.now());

                repository.save(entity);

                log.debug("Relayed {} to {}", entity.getEventId(), KafkaTopicConfig.SENSOR_ALARMS);

            } catch (InterruptedException e) {

                Thread.currentThread().interrupt();

                log.warn("Outbox relay interrupted at {}", entity.getEventId());

                break;
            } catch (ExecutionException | TimeoutException e) {

                log.warn("Outbox relay stopped at {}, will retry on next run", entity.getEventId(), e);

                break;
            }
        }

    }

}
