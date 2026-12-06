package com.sefa.alarm.application;

import java.util.List;

import com.sefa.alarm.domain.AlarmEvent;

public interface AlarmEventPublisher {

    void publish(List<AlarmEvent> events);

}
