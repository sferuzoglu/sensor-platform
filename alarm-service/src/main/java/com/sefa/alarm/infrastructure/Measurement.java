package com.sefa.alarm.infrastructure;

import java.time.Instant;

import com.sefa.alarm.domain.Reading;

public record Measurement(long sensorId, long bootCounter, long sequence, Instant timestamp, double value) {

    public Reading toReading() {

        return new Reading(sensorId, bootCounter, sequence, timestamp, value);
    }
}
