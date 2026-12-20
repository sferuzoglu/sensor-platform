package com.sefa.alarm.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

public class SensorAlarmStateTest {

    private static final Threshold HYSTERESIS_THRESHOLD = new Threshold(0, 50, 2);
    private static final long SENSOR_ID = 1;
    private static final Instant TS = Instant.parse("2026-01-01T00:00:00Z");
    private static final Threshold THRESHOLD = new Threshold(0, 50);

    @Test
    void normal_reading_produces_no_event() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, 25), THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void high_reading_raises_alarm() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, 60), THRESHOLD);

        assertEquals(List.of(raised(1, AlarmCondition.HIGH, 60)), events);
    }

    @Test
    void repeated_high_reading_does_not_raise_again() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        state.evaluate(reading(1, 60), THRESHOLD);

        List<AlarmEvent> events = state.evaluate(reading(2, 70), THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void return_to_normal_clears_alarm() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        state.evaluate(reading(1, 60), THRESHOLD);

        List<AlarmEvent> events = state.evaluate(reading(2, 25), THRESHOLD);

        assertEquals(List.of(cleared(2, AlarmCondition.HIGH)), events);
    }

    @Test
    void nan_reading_raises_invalid() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, Double.NaN), THRESHOLD);

        assertEquals(List.of(raised(1, AlarmCondition.INVALID, Double.NaN)), events);
    }

    @Test
    void stale_reading_is_ignored() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        state.evaluate(reading(8, 25), THRESHOLD);

        List<AlarmEvent> events = state.evaluate(reading(5, 60), THRESHOLD);

        assertEquals(List.of(), events);

        assertEquals(List.of(raised(9, AlarmCondition.HIGH, 60)),
                state.evaluate(reading(9, 60), THRESHOLD));
    }

    @Test
    void high_to_low_produces_clear_and_raise() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        state.evaluate(reading(1, 60), THRESHOLD);

        List<AlarmEvent> events = state.evaluate(reading(2, -10), THRESHOLD);

        assertEquals(List.of(cleared(2, AlarmCondition.HIGH),
                raised(2, AlarmCondition.LOW, -10)), events);
    }

    @Test
    void restart_after_silence_is_accepted() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(100, 25, TS), THRESHOLD);

        assertEquals(List.of(), events);

        events = state.evaluate(reading(1, 60, TS.plusSeconds(11)), THRESHOLD);

        assertEquals(List.of(raised(1, 1, AlarmCondition.HIGH, 60, TS.plusSeconds(11))), events);
    }

    @Test
    void smaller_sequence_within_silence_is_ignored() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(100, 25, TS), THRESHOLD);

        events = state.evaluate(reading(1, 60, TS.plusSeconds(5)), THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void restart_exactly_at_silence_limit_is_accepted() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(100, 25, TS), THRESHOLD);

        events = state.evaluate(reading(1, 60, TS.plusSeconds(10)), THRESHOLD);

        assertEquals(List.of(raised(1, 1, AlarmCondition.HIGH, 60, TS.plusSeconds(10))), events);
    }

    @Test
    void high_alarm_stays_raised_inside_hysteresis_band() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, 60), HYSTERESIS_THRESHOLD);

        events = state.evaluate(reading(2, 49), HYSTERESIS_THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void high_alarm_stays_raised_at_clear_limit() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, 60), HYSTERESIS_THRESHOLD);

        events = state.evaluate(reading(2, 48), HYSTERESIS_THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void high_alarm_clears_below_hysteresis_band() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, 60), HYSTERESIS_THRESHOLD);

        events = state.evaluate(reading(2, 47.9), HYSTERESIS_THRESHOLD);

        assertEquals(List.of(cleared(2, AlarmCondition.HIGH)), events);
    }

    @Test
    void low_alarm_stays_raised_inside_hysteresis_band() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, -10), HYSTERESIS_THRESHOLD);

        events = state.evaluate(reading(2, 1), HYSTERESIS_THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void low_alarm_stays_raised_at_clear_limit() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, -10), HYSTERESIS_THRESHOLD);

        events = state.evaluate(reading(2, 2), HYSTERESIS_THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void low_alarm_clears_above_hysteresis_band() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, -10), HYSTERESIS_THRESHOLD);

        events = state.evaluate(reading(2, 2.1), HYSTERESIS_THRESHOLD);

        assertEquals(List.of(cleared(2, AlarmCondition.LOW)), events);
    }

    @Test
    void high_alarm_clears_when_value_falls_into_low_edge() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, 60), HYSTERESIS_THRESHOLD);

        events = state.evaluate(reading(2, 1), HYSTERESIS_THRESHOLD);

        assertEquals(List.of(cleared(2, AlarmCondition.HIGH)), events);
    }

    @Test
    void invalid_clears_when_value_is_inside_hysteresis_edge() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(reading(1, Double.NaN), HYSTERESIS_THRESHOLD);

        events = state.evaluate(reading(2, 49), HYSTERESIS_THRESHOLD);

        assertEquals(List.of(cleared(2, AlarmCondition.INVALID)), events);
    }

    @Test
    void higher_boot_counter_is_accepted_with_lower_sequence() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(readingFromBoot(1, 500, 25), THRESHOLD);

        events = state.evaluate(readingFromBoot(2, 1, 60), THRESHOLD);

        assertEquals(List.of(raised(2, 1, AlarmCondition.HIGH, 60, TS)), events);
    }

    @Test
    void lower_boot_counter_is_rejected() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(readingFromBoot(2, 1, 25), THRESHOLD);

        events = state.evaluate(readingFromBoot(1, 500, 60), THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void lower_boot_counter_is_accepted_after_silence() {

        SensorAlarmState state = new SensorAlarmState(SENSOR_ID);

        List<AlarmEvent> events = state.evaluate(readingFromBoot(5, 100, 25, TS), THRESHOLD);

        events = state.evaluate(readingFromBoot(1, 1, 60, TS.plusSeconds(11)), THRESHOLD);

        assertEquals(List.of(raised(1, 1, AlarmCondition.HIGH, 60, TS.plusSeconds(11))), events);
    }

    @Test
    void restored_state_rejects_stale_reading() {

        SensorAlarmState state = SensorAlarmState.restore(SENSOR_ID, AlarmCondition.NORMAL, 1, 100, TS);

        List<AlarmEvent> events = state.evaluate(reading(50, 60), THRESHOLD);

        assertEquals(List.of(), events);
    }

    @Test
    void restored_alarm_clears_on_normal_reading() {

        SensorAlarmState state = SensorAlarmState.restore(SENSOR_ID, AlarmCondition.HIGH, 1, 100, TS);

        List<AlarmEvent> events = state.evaluate(reading(101, 25), THRESHOLD);

        assertEquals(List.of(cleared(101, AlarmCondition.HIGH)), events);
    }

    @Test
    void restored_state_exposes_its_fields() {

        long bootCounter = 7;
        long sequence = 8;

        SensorAlarmState state = SensorAlarmState.restore(SENSOR_ID, AlarmCondition.HIGH, bootCounter, sequence, TS);

        assertEquals(SENSOR_ID, state.getSensorId());
        assertEquals(AlarmCondition.HIGH, state.getCondition());
        assertEquals(bootCounter, state.getLastBootCounter());
        assertEquals(sequence, state.getLastSequence());
        assertEquals(TS, state.getLastTimestamp());
    }

    private Reading reading(long sequence, double value) {

        return reading(sequence, value, TS);
    }

    private Reading reading(long sequence, double value, Instant timestamp) {

        return new Reading(SENSOR_ID, 1, sequence, timestamp, value);
    }

    private Reading readingFromBoot(long bootCounter, long sequence, double value) {

        return new Reading(SENSOR_ID, bootCounter, sequence, TS, value);
    }

    private Reading readingFromBoot(long bootCounter, long sequence, double value, Instant timestamp) {

        return new Reading(SENSOR_ID, bootCounter, sequence, timestamp, value);
    }

    private AlarmRaised raised(long sequence, AlarmCondition condition, double value) {

        return raised(1, sequence, condition, value, TS);
    }

    private AlarmCleared cleared(long sequence, AlarmCondition previousCondition) {

        return cleared(1, sequence, previousCondition, TS);
    }

    private AlarmRaised raised(long bootCounter, long sequence, AlarmCondition condition, double value,
            Instant timestamp) {

        return new AlarmRaised(SENSOR_ID, bootCounter, sequence, condition, value, timestamp);
    }

    private AlarmCleared cleared(long bootCounter, long sequence, AlarmCondition previousCondition,
            Instant timestamp) {

        return new AlarmCleared(SENSOR_ID, bootCounter, sequence, previousCondition, timestamp);
    }
}
