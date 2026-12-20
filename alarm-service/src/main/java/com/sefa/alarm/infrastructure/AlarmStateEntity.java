package com.sefa.alarm.infrastructure;

import java.time.Instant;

import com.sefa.alarm.domain.AlarmCondition;
import com.sefa.alarm.domain.SensorAlarmState;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "alarm_state")
public class AlarmStateEntity {

    @Id
    private Long sensorId;

    @Enumerated(EnumType.STRING)
    private AlarmCondition condition;

    private long lastBootCounter;

    private long lastSequence;

    private Instant lastTimestamp;

    protected AlarmStateEntity() {
    }

    public AlarmStateEntity(Long sensorId, AlarmCondition condition, long lastBootCounter, long lastSequence,
            Instant lastTimestamp) {

        this.sensorId = sensorId;
        this.condition = condition;
        this.lastBootCounter = lastBootCounter;
        this.lastSequence = lastSequence;
        this.lastTimestamp = lastTimestamp;
    }

    public static AlarmStateEntity from(SensorAlarmState state) {

        return new AlarmStateEntity(state.getSensorId(), state.getCondition(), state.getLastBootCounter(),
                state.getLastSequence(), state.getLastTimestamp());
    }

    public SensorAlarmState toDomain() {

        return SensorAlarmState.restore(sensorId, condition, lastBootCounter, lastSequence, lastTimestamp);
    }
}
