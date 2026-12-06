package com.sefa.alarm.infrastructure;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import com.sefa.alarm.domain.SensorAlarmState;
import com.sefa.alarm.domain.SensorAlarmStateRepository;

@Repository
public class InMemorySensorAlarmStateRepository implements SensorAlarmStateRepository {

    private final Map<Long, SensorAlarmState> map = new ConcurrentHashMap<>();

    @Override
    public SensorAlarmState findOrCreate(long sensorId) {

        return map.computeIfAbsent(sensorId, key -> new SensorAlarmState(key));
    }

    @Override
    public void save(SensorAlarmState state) {

        map.put(state.getSensorId(), state);
    }

}
