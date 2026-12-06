package com.sefa.alarm.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.sefa.alarm.domain.Threshold;

@Configuration
public class AlarmConfig {

    @Bean
    Threshold threshold() {

        return new Threshold(0, 50, 1);
    }
}