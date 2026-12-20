package com.sefa.alarm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.testcontainers.kafka.KafkaContainer;

import com.sefa.alarm.domain.AlarmCondition;
import com.sefa.alarm.domain.SensorAlarmState;
import com.sefa.alarm.infrastructure.AlarmStateEntity;
import com.sefa.alarm.infrastructure.AlarmStateJpaRepository;
import com.sefa.alarm.infrastructure.KafkaTopicConfig;
import com.sefa.alarm.infrastructure.Measurement;

@IntegrationTest
public class AlarmPipelineIntegrationTest {

    private static final Instant TS = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private KafkaContainer kafka;

    @Autowired
    private AlarmStateJpaRepository repository;

    @Test
    void high_measurement_produces_alarm_raised_event() throws Exception {

        kafkaTemplate.send("sensor-measurements", "101", new Measurement(101, 1, 1, TS, 60.0))
                .get(5, TimeUnit.SECONDS);

        ConsumerRecord<String, String> record = firstRecordWithKey("sensor-alarms", "101");

        assertEquals("101", record.key());
        assertTrue(record.value().contains("\"eventId\":\"101-1-1-ALARM_RAISED\""), record.value());
        assertTrue(record.value().contains("\"type\":\"ALARM_RAISED\""), record.value());
        assertTrue(record.value().contains("\"occurredAt\":\"2026-01-01T00:00:00Z\""), record.value());
    }

    @Test
    void invalid_measurement_produces_alarm_with_null_value() throws Exception {

        long sensorId = 102;
        String key = String.valueOf(sensorId);

        kafkaTemplate.send("sensor-measurements", key, new Measurement(sensorId, 1, 1, TS, Double.NaN))
                .get(5, TimeUnit.SECONDS);

        ConsumerRecord<String, String> record = firstRecordWithKey("sensor-alarms", key);

        assertEquals(key, record.key());
        assertTrue(record.value().contains("\"type\":\"ALARM_RAISED\""), record.value());
        assertTrue(record.value().contains("\"condition\":\"INVALID\""), record.value());
        assertTrue(record.value().contains("\"value\":null"), record.value());
    }

    @Test
    void malformed_measurement_goes_to_dead_letter_topic() throws Exception {

        long sensorId = 103;
        String key = String.valueOf(sensorId);

        kafkaTemplate.send("sensor-measurements", key, "not a measurement")
                .get(5, TimeUnit.SECONDS);

        ConsumerRecord<String, String> record = firstRecordWithKey(KafkaTopicConfig.MEASUREMENTS_DLT, key);

        assertEquals(key, record.key());
        assertTrue(record.value().contains("not a measurement"), record.value());
    }

    @Test
    void measurement_state_is_persisted() throws Exception {

        long sensorId = 104;
        String key = String.valueOf(sensorId);

        kafkaTemplate.send("sensor-measurements", key, new Measurement(sensorId, 6, 7, TS, 60)).get(5,
                TimeUnit.SECONDS);

        firstRecordWithKey("sensor-alarms", key);

        Instant deadline = Instant.now().plusSeconds(5);
        Optional<AlarmStateEntity> entityOpt = repository.findById(sensorId);

        while (entityOpt.isEmpty() && Instant.now().isBefore(deadline)) {
            Thread.sleep(100);
            entityOpt = repository.findById(sensorId);
        }

        AlarmStateEntity entity = entityOpt.orElseThrow();

        SensorAlarmState domain = entity.toDomain();

        assertEquals(sensorId, domain.getSensorId());
        assertEquals(AlarmCondition.HIGH, domain.getCondition());
        assertEquals(6, domain.getLastBootCounter());
        assertEquals(7, domain.getLastSequence());
        assertEquals(TS, domain.getLastTimestamp());
    }

    private ConsumerRecord<String, String> firstRecordWithKey(String topic, String key) {

        Map<String, Object> props = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {

            consumer.subscribe(List.of(topic));
            Instant deadline = Instant.now().plusSeconds(10);

            while (Instant.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(record.key())) {
                        return record;
                    }
                }
            }
        }
        throw new AssertionError("No record with key " + key + " on " + topic + " within 10 s");
    }

}
