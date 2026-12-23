package com.sefa.alarm.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.sefa.alarm.domain.Threshold;

@EnableScheduling
@Configuration
public class AlarmConfig {

    @Bean
    Threshold threshold() {

        return new Threshold(0, 50, 1);
    }
}