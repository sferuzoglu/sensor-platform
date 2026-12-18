package com.sefa.alarm.infrastructure;

import java.time.Instant;

import com.sefa.alarm.domain.AlarmRaised;

public record AlarmRaisedMessage(int schemaVersion, String eventId, String type, long sensorId, long bootCounter,
        long sequence, Instant occurredAt, String condition, Double value) {

    private static final int SCHEMA_VERSION = 1;

    private static final String TYPE = "ALARM_RAISED";

    public static AlarmRaisedMessage from(AlarmRaised event) {

        Double value = Double.isFinite(event.value()) ? event.value() : null;

        return new AlarmRaisedMessage(SCHEMA_VERSION, eventIdOf(event), TYPE, event.sensorId(), event.bootCounter(),
                event.sequence(), event.timestamp(), event.condition().name(), value);
    }

    private static String eventIdOf(AlarmRaised event) {

        return event.sensorId() + "-" + event.bootCounter() + "-" + event.sequence() + "-" + TYPE;
    }
}
