package com.sefa.alarm.domain;

import java.time.Instant;

public record AlarmCleared(long sensorId, long bootCounter, long sequence, AlarmCondition previousCondition,
                Instant timestamp)
                implements AlarmEvent {

}
