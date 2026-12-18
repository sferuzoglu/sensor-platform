package com.sefa.alarm.infrastructure;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import com.sefa.alarm.application.AlarmEventPublisher;
import com.sefa.alarm.domain.AlarmCleared;
import com.sefa.alarm.domain.AlarmEvent;
import com.sefa.alarm.domain.AlarmRaised;

@Component
public class KafkaAlarmEventPublisher implements AlarmEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaAlarmEventPublisher.class);
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public KafkaAlarmEventPublisher(KafkaTemplate<String, Object> kafkaTemplate) {

        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(List<AlarmEvent> events) {

        for (AlarmEvent event : events) {

            Object message = switch (event) {
                case AlarmRaised raised -> AlarmRaisedMessage.from(raised);
                case AlarmCleared cleared -> AlarmClearedMessage.from(cleared);
            };

            CompletableFuture<SendResult<String, Object>> future = kafkaTemplate.send(KafkaTopicConfig.SENSOR_ALARMS,
                    String.valueOf(event.sensorId()), message);

            try {

                future.get(5, TimeUnit.SECONDS);
                log.debug("Published: {}", message);

            } catch (InterruptedException e) {

                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while publishing " + message, e);

            } catch (ExecutionException | TimeoutException e) {

                throw new IllegalStateException("Failed to publish " + message, e);
            }
        }
    }
}
