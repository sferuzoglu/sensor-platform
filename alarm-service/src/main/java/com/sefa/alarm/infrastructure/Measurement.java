package com.sefa.alarm.infrastructure;

import java.time.Instant;

import com.sefa.alarm.domain.Reading;

public record Measurement(long sensorId, long sequence, Instant timestamp, double value) {

    public Reading toReading() {

        return new Reading(sensorId, sequence, timestamp, value);
    }
}
