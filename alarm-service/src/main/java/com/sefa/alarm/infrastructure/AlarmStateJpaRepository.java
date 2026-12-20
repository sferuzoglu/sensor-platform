package com.sefa.alarm.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AlarmStateJpaRepository extends JpaRepository<AlarmStateEntity, Long> {

}
