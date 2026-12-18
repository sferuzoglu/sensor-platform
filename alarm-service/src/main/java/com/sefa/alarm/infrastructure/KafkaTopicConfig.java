package com.sefa.alarm.infrastructure;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    public static final String SENSOR_ALARMS = "sensor-alarms";

    @Bean
    NewTopic sensorAlarmsTopic() {
        return TopicBuilder.name(SENSOR_ALARMS).partitions(3).replicas(1).build();
    }
}
