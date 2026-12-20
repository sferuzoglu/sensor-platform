package com.sefa.alarm.application;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sefa.alarm.domain.AlarmEvent;
import com.sefa.alarm.domain.Reading;
import com.sefa.alarm.domain.SensorAlarmState;
import com.sefa.alarm.domain.SensorAlarmStateRepository;
import com.sefa.alarm.domain.Threshold;

@Service
public class AlarmEvaluationService {

    private final SensorAlarmStateRepository repository;
    private final AlarmEventPublisher publisher;
    private final Threshold threshold;

    public AlarmEvaluationService(SensorAlarmStateRepository repository, AlarmEventPublisher publisher,
            Threshold threshold) {

        this.repository = repository;
        this.publisher = publisher;
        this.threshold = threshold;

    }

    @Transactional
    public void handle(Reading reading) {

        SensorAlarmState state = repository.findOrCreate(reading.sensorId());

        List<AlarmEvent> events = state.evaluate(reading, threshold);

        repository.save(state);

        if (!events.isEmpty()) {

            publisher.publish(events);
        }
    }

}
