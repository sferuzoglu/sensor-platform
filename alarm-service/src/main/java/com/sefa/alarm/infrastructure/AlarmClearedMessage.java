package com.sefa.alarm.infrastructure;

import java.time.Instant;

import com.sefa.alarm.domain.AlarmCleared;

public record AlarmClearedMessage(int schemaVersion, String eventId, String type, long sensorId, long bootCounter,
        long sequence, Instant occurredAt, String previousCondition) {

    private static final int SCHEMA_VERSION = 1;

    private static final String TYPE = "ALARM_CLEARED";

    public static AlarmClearedMessage from(AlarmCleared event) {

        return new AlarmClearedMessage(SCHEMA_VERSION, eventIdOf(event), TYPE, event.sensorId(), event.bootCounter(),
                event.sequence(), event.timestamp(), event.previousCondition().name());
    }

    private static String eventIdOf(AlarmCleared event) {

        return event.sensorId() + "-" + event.bootCounter() + "-" + event.sequence() + "-" + TYPE;
    }
}
