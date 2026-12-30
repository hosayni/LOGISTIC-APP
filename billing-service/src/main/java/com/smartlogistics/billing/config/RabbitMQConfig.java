package com.smartlogistics.billing.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "billing.rabbitmq.enabled", havingValue = "true")
public class RabbitMQConfig {

    public static final String EXCHANGE_NOTIFICATIONS = "logistics.notifications.exchange";
    public static final String EXCHANGE_DLX = "logistics.notifications.dlx";
    public static final String ROUTING_KEY_DELIVERED = "notification.shipment.delivered";
    public static final String QUEUE_BILLING_DELIVERED = "billing.shipment.delivered.v1";
    public static final String ROUTING_KEY_CANCELLED = "notification.shipment.cancelled";
    public static final String QUEUE_BILLING_CANCELLED = "billing.shipment.cancelled.v1";
    public static final String ROUTING_KEY_LOST = "notification.shipment.lost";
    public static final String QUEUE_BILLING_LOST = "billing.shipment.lost.v1";

    @Bean
    public TopicExchange notificationsExchange() {
        return ExchangeBuilder.topicExchange(EXCHANGE_NOTIFICATIONS).durable(true).build();
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(EXCHANGE_DLX).durable(true).build();
    }

    @Bean
    public Queue billingDeliveredQueue() {
        return QueueBuilder.durable(QUEUE_BILLING_DELIVERED)
                .withArgument("x-dead-letter-exchange", EXCHANGE_DLX)
                .build();
    }

    @Bean
    public Binding billingDeliveredBinding(Queue billingDeliveredQueue, TopicExchange notificationsExchange) {
        return BindingBuilder.bind(billingDeliveredQueue)
                .to(notificationsExchange)
                .with(ROUTING_KEY_DELIVERED);
    }

    @Bean
    public Queue billingReviewQueue() {
        return QueueBuilder.durable("billing.shipment.review.v1").build();
    }

    @Bean
    public Binding billingReviewBinding(Queue billingReviewQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(billingReviewQueue).to(deadLetterExchange).with(ROUTING_KEY_DELIVERED);
    }

    @Bean
    public Queue billingCancelledQueue() {
        return QueueBuilder.durable(QUEUE_BILLING_CANCELLED)
                .withArgument("x-dead-letter-exchange", EXCHANGE_DLX)
                .build();
    }

    @Bean
    public Binding billingCancelledBinding(Queue billingCancelledQueue, TopicExchange notificationsExchange) {
        return BindingBuilder.bind(billingCancelledQueue)
                .to(notificationsExchange)
                .with(ROUTING_KEY_CANCELLED);
    }

    @Bean
    public Queue billingLostQueue() {
        return QueueBuilder.durable(QUEUE_BILLING_LOST)
                .withArgument("x-dead-letter-exchange", EXCHANGE_DLX)
                .build();
    }

    @Bean
    public Binding billingLostBinding(Queue billingLostQueue, TopicExchange notificationsExchange) {
        return BindingBuilder.bind(billingLostQueue)
                .to(notificationsExchange)
                .with(ROUTING_KEY_LOST);
    }

    @Bean
    public MessageConverter jacksonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
