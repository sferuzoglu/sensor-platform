package com.sefa.alarm.infrastructure;

import org.springframework.stereotype.Repository;

import com.sefa.alarm.domain.SensorAlarmState;
import com.sefa.alarm.domain.SensorAlarmStateRepository;

@Repository
public class JpaSensorAlarmStateRepository implements SensorAlarmStateRepository {

    private final AlarmStateJpaRepository repository;

    public JpaSensorAlarmStateRepository(AlarmStateJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public SensorAlarmState findOrCreate(long sensorId) {

        return repository.findById(sensorId)
                .map(entity -> entity.toDomain())
                .orElseGet(() -> new SensorAlarmState(sensorId));
    }

    @Override
    public void save(SensorAlarmState state) {

        repository.save(AlarmStateEntity.from(state));
    }

}
