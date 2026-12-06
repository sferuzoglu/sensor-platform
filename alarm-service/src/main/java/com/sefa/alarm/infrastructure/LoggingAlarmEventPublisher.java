package com.sefa.alarm.infrastructure;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.sefa.alarm.application.AlarmEventPublisher;
import com.sefa.alarm.domain.AlarmEvent;

@Component
public class LoggingAlarmEventPublisher implements AlarmEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingAlarmEventPublisher.class);

    @Override
    public void publish(List<AlarmEvent> events) {

        events.forEach(event -> log.info("Alarm event: {}", event));
    }

}
