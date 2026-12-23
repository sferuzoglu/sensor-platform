package com.sefa.alarm.infrastructure;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxJpaRepository extends JpaRepository<OutboxEntity, Long> {

    List<OutboxEntity> findTop100ByPublishedAtIsNullOrderByIdAsc();

}
