package com.sefa.alarm.infrastructure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.sefa.alarm.application.AlarmEvaluationService;

@Component
public class MeasurementConsumer {

    private static final Logger log = LoggerFactory.getLogger(MeasurementConsumer.class);

    private final AlarmEvaluationService alarmEvaluationService;

    public MeasurementConsumer(AlarmEvaluationService alarmEvaluationService) {

        this.alarmEvaluationService = alarmEvaluationService;
    }

    @KafkaListener(topics = "sensor-measurements", groupId = "alarm-service")
    void onMeasurement(Measurement measurement) {

        log.debug("Received {}", measurement);

        alarmEvaluationService.handle(measurement.toReading());
    }
}
