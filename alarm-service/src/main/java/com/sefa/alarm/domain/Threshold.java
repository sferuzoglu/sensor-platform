package com.sefa.alarm.domain;

public record Threshold(double low, double high, double hysteresis) {

    public Threshold(double low, double high) {

        this(low, high, 0);
    }

    public Threshold {

        if (!(low < high)) {

            throw new IllegalArgumentException("Low must be less than high. low: " + low + ", high: " + high);
        }

        if (!(hysteresis >= 0)) {

            throw new IllegalArgumentException("Hysteresis must be a non-negative number. hysteresis: " + hysteresis);
        }

        if (!((2 * hysteresis) < high - low)) {

            throw new IllegalArgumentException("Hysteresis must be less than half the band. hysteresis: " + hysteresis
                    + ", band: " + (high - low));
        }
    }

}
