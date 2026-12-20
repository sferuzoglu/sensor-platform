package com.sefa.alarm.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class SensorAlarmState {

    private static final Duration SILENCE = Duration.ofSeconds(10);

    private final long sensorId;
    private AlarmCondition condition;
    private long lastSequence;
    private long lastBootCounter;
    private Instant lastTimestamp;

    public SensorAlarmState(long sensorId) {

        this(sensorId, AlarmCondition.NORMAL, -1, -1, null);
    }

    private SensorAlarmState(long sensorId, AlarmCondition condition, long lastBootCounter,
            long lastSequence, Instant lastTimestamp) {

        this.sensorId = sensorId;
        this.condition = condition;
        this.lastSequence = lastSequence;
        this.lastBootCounter = lastBootCounter;
        this.lastTimestamp = lastTimestamp;
    }

    public List<AlarmEvent> evaluate(Reading reading, Threshold threshold) {

        List<AlarmEvent> eventList = new ArrayList<>();

        boolean silenceElapsed = lastTimestamp != null && !reading.timestamp().isBefore(lastTimestamp.plus(SILENCE));

        boolean isNewer = reading.bootCounter() > lastBootCounter
                || (reading.bootCounter() == lastBootCounter && reading.sequence() > lastSequence);

        if (!isNewer && !silenceElapsed) {

            return eventList;
        }

        AlarmCondition newCondition;

        lastSequence = reading.sequence();
        lastBootCounter = reading.bootCounter();
        lastTimestamp = reading.timestamp();

        double value = reading.value();

        if (Double.isNaN(value) || Double.isInfinite(value)) {

            newCondition = AlarmCondition.INVALID;
        } else if (value > threshold.high()) {

            newCondition = AlarmCondition.HIGH;
        } else if (value < threshold.low()) {

            newCondition = AlarmCondition.LOW;
        } else if (condition == AlarmCondition.LOW && (value <= threshold.low() + threshold.hysteresis())) {

            newCondition = AlarmCondition.LOW;
        } else if (condition == AlarmCondition.HIGH && (value >= threshold.high() - threshold.hysteresis())) {

            newCondition = AlarmCondition.HIGH;
        } else {

            newCondition = AlarmCondition.NORMAL;
        }

        if (!condition.equals(newCondition)) {

            if (condition != AlarmCondition.NORMAL) {

                eventList
                        .add(new AlarmCleared(sensorId, reading.bootCounter(), reading.sequence(), condition,
                                reading.timestamp()));
            }
            if (newCondition != AlarmCondition.NORMAL) {

                eventList.add(new AlarmRaised(sensorId, reading.bootCounter(), reading.sequence(), newCondition, value,
                        reading.timestamp()));
            }
            condition = newCondition;
        }

        return eventList;
    }

    public static SensorAlarmState restore(long sensorId, AlarmCondition condition, long lastBootCounter,
            long lastSequence, Instant lastTimestamp) {

        return new SensorAlarmState(sensorId, condition, lastBootCounter, lastSequence, lastTimestamp);
    }

    public long getSensorId() {
        return sensorId;
    }

    public AlarmCondition getCondition() {
        return condition;
    }

    public long getLastBootCounter() {
        return lastBootCounter;
    }

    public long getLastSequence() {
        return lastSequence;
    }

    public Instant getLastTimestamp() {
        return lastTimestamp;
    }
}
