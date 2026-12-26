package com.smartlogistics.tracking.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
public class TrackingTopicsConfig {
    @Bean
    public KafkaAdmin.NewTopics trackingTopics() {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name("tracking-events").build(),
                TopicBuilder.name("tracking-aggregated").build(),
                TopicBuilder.name("tracking-delayed-summaries").build(),
                TopicBuilder.name("tracking.vehicle.telemetry.v1").build(),
                TopicBuilder.name("tracking.geofence.entered.v1").build(),
                TopicBuilder.name("tracking.geofence.exited.v1").build(),
                TopicBuilder.name("tracking.eta.updated.v1").build());
    }
}