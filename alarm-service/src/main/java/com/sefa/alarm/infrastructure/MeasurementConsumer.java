package com.sefa.alarm.infrastructure;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.sefa.alarm.application.AlarmEvaluationService;

@Component
public class MeasurementConsumer {

    private final AlarmEvaluationService alarmEvaluationService;

    public MeasurementConsumer(AlarmEvaluationService alarmEvaluationService) {

        this.alarmEvaluationService = alarmEvaluationService;
    }

    @KafkaListener(topics = "sensor-measurements", groupId = "alarm-service")
    void onMeasurement(Measurement measurement) {

        alarmEvaluationService.handle(measurement.toReading());
    }
}
