package com.sefa.alarm.infrastructure;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.sefa.alarm.application.AlarmEventPublisher;
import com.sefa.alarm.domain.AlarmCleared;
import com.sefa.alarm.domain.AlarmEvent;
import com.sefa.alarm.domain.AlarmRaised;

import tools.jackson.databind.json.JsonMapper;

@Component
public class OutboxAlarmEventPublisher implements AlarmEventPublisher {

    private final OutboxJpaRepository outboxJpaRepository;
    private final JsonMapper jsonMapper;

    public OutboxAlarmEventPublisher(OutboxJpaRepository outboxJpaRepository, JsonMapper jsonMapper) {
        this.outboxJpaRepository = outboxJpaRepository;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    @Override
    public void publish(List<AlarmEvent> events) {

        List<OutboxEntity> entities = new ArrayList<>();

        for (AlarmEvent event : events) {

            OutboxEntity row = switch (event) {

                case AlarmRaised raised -> {

                    AlarmRaisedMessage message = AlarmRaisedMessage.from(raised);

                    yield new OutboxEntity(message.eventId(), String.valueOf(raised.sensorId()),
                            jsonMapper.writeValueAsString(message));
                }
                case AlarmCleared cleared -> {

                    AlarmClearedMessage message = AlarmClearedMessage.from(cleared);

                    yield new OutboxEntity(message.eventId(), String.valueOf(cleared.sensorId()),
                            jsonMapper.writeValueAsString(message));
                }
            };

            entities.add(row);
        }

        outboxJpaRepository.saveAll(entities);
    }

}
