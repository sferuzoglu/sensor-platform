package com.sefa.alarm.domain;

public interface SensorAlarmStateRepository {

    SensorAlarmState findOrCreate(long sensorId);

    void save(SensorAlarmState state);
}
