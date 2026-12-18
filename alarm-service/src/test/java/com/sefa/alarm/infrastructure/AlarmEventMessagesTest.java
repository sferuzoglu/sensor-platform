package com.sefa.alarm.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.sefa.alarm.domain.AlarmCleared;
import com.sefa.alarm.domain.AlarmCondition;
import com.sefa.alarm.domain.AlarmRaised;

public class AlarmEventMessagesTest {

    private static final Instant TS = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void raised_message_has_contract_fields() {

        AlarmRaised event = new AlarmRaised(27, 55, 10, AlarmCondition.HIGH, 50.7, TS);

        AlarmRaisedMessage message = AlarmRaisedMessage.from(event);

        assertEquals(1, message.schemaVersion());
        assertEquals("27-55-10-ALARM_RAISED", message.eventId());
        assertEquals("ALARM_RAISED", message.type());
        assertEquals(27, message.sensorId());
        assertEquals(55, message.bootCounter());
        assertEquals(10, message.sequence());
        assertEquals(TS, message.occurredAt());
        assertEquals("HIGH", message.condition());
        assertEquals(50.7, message.value());
    }

    @Test
    void cleared_message_has_contract_fields() {

        AlarmCleared event = new AlarmCleared(27, 55, 14, AlarmCondition.HIGH, TS);

        AlarmClearedMessage message = AlarmClearedMessage.from(event);

        assertEquals(1, message.schemaVersion());
        assertEquals("27-55-14-ALARM_CLEARED", message.eventId());
        assertEquals("ALARM_CLEARED", message.type());
        assertEquals(27, message.sensorId());
        assertEquals(55, message.bootCounter());
        assertEquals(14, message.sequence());
        assertEquals(TS, message.occurredAt());
        assertEquals("HIGH", message.previousCondition());
    }

    @Test
    void non_finite_value_is_written_as_null() {

        AlarmRaised event = new AlarmRaised(27, 55, 10, AlarmCondition.INVALID, Double.NaN, TS);

        AlarmRaisedMessage message = AlarmRaisedMessage.from(event);

        assertNull(message.value());
    }

    @Test
    void same_event_produces_same_id() {

        AlarmRaised event = new AlarmRaised(27, 55, 10, AlarmCondition.INVALID, 60, TS);

        AlarmRaisedMessage message = AlarmRaisedMessage.from(event);

        AlarmRaisedMessage message2 = AlarmRaisedMessage.from(event);

        assertEquals(message.eventId(), message2.eventId());
    }

}
