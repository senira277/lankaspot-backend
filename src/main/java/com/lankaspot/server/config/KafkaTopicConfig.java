package com.lankaspot.server.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic cacheInvalidationTopic(
            @Value("${lankaspot.kafka.topics.cache-invalidation}") String topicName
    ) {
        return TopicBuilder.name(topicName)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic analyticsEventsTopic(
            @Value("${lankaspot.kafka.topics.analytics-events:analytics-events}") String topicName
    ) {
        return TopicBuilder.name(topicName)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic analyticsAggregationTopic(
            @Value("${lankaspot.kafka.topics.analytics-aggregation:analytics-aggregation}") String topicName
    ) {
        return TopicBuilder.name(topicName)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic deleteRemovalRequiredAssetsTopic(
            @Value("${lankaspot.kafka.topics.delete-removal-required-assets:delete-removal-required-assets}") String topicName
    ) {
        return TopicBuilder.name(topicName)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic dueForRenewalTopic(
            @Value("${lankaspot.kafka.topics.due-for-renewal:due-for-renewal}") String topicName
    ) {
        return TopicBuilder.name(topicName)
                .partitions(1)
                .replicas(1)
                .build();
    }
}
