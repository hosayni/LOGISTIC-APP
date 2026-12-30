package com.smartlogistics.shipment.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE_NOTIFICATIONS = "logistics.notifications.exchange";
    public static final String EXCHANGE_DLX = "logistics.notifications.dlx";
    public static final String QUEUE_DLQ = "notifications.dlq";
    public static final String ROUTING_KEY_DLQ = "notifications.dlq";

    public static final String QUEUE_SHIPMENT_CREATED = "notifications.shipment.created.queue";
    public static final String QUEUE_SHIPMENT_STATUS = "notifications.shipment.status.queue";
    public static final String QUEUE_SHIPMENT_DELIVERED = "notifications.shipment.delivered.queue";
    public static final String QUEUE_SHIPMENT_DELAYED = "notifications.shipment.delayed.queue";
    public static final String QUEUE_PAYMENT_CONFIRMED = "shipment.payment.confirmed.v1";

    public static final String ROUTING_KEY_CREATED = "notification.shipment.created";
    public static final String ROUTING_KEY_STATUS_CHANGED = "notification.shipment.status.changed";
    public static final String ROUTING_KEY_DELIVERED = "notification.shipment.delivered";
    public static final String ROUTING_KEY_DELAYED = "notification.shipment.delayed";
    public static final String ROUTING_KEY_CANCELLED = "notification.shipment.cancelled";
    public static final String ROUTING_KEY_LOST = "notification.shipment.lost";
    public static final String ROUTING_KEY_PAYMENT_CONFIRMED = "payment.confirmed";

    @Bean
    public TopicExchange notificationsExchange() {
        return ExchangeBuilder.topicExchange(EXCHANGE_NOTIFICATIONS)
                .durable(true)
                .build();
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(EXCHANGE_DLX)
                .durable(true)
                .build();
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(QUEUE_DLQ).build();
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueue())
                .to(deadLetterExchange())
                .with(ROUTING_KEY_DLQ);
    }

    @Bean
    public Queue shipmentCreatedQueue() {
        return durableQueueWithDlq(QUEUE_SHIPMENT_CREATED);
    }

    @Bean
    public Queue shipmentStatusQueue() {
        return durableQueueWithDlq(QUEUE_SHIPMENT_STATUS);
    }

    @Bean
    public Queue shipmentDeliveredQueue() {
        return durableQueueWithDlq(QUEUE_SHIPMENT_DELIVERED);
    }

    @Bean
    public Queue shipmentDelayedQueue() {
        return durableQueueWithDlq(QUEUE_SHIPMENT_DELAYED);
    }

    @Bean
    public Binding bindShipmentCreated() {
        return BindingBuilder.bind(shipmentCreatedQueue())
                .to(notificationsExchange())
                .with(ROUTING_KEY_CREATED);
    }

    @Bean
    public Binding bindShipmentStatusChanged() {
        return BindingBuilder.bind(shipmentStatusQueue())
                .to(notificationsExchange())
                .with(ROUTING_KEY_STATUS_CHANGED);
    }

    @Bean
    public Binding bindShipmentDelivered() {
        return BindingBuilder.bind(shipmentDeliveredQueue())
                .to(notificationsExchange())
                .with(ROUTING_KEY_DELIVERED);
    }

    @Bean
    public Binding bindShipmentDelayed() {
        return BindingBuilder.bind(shipmentDelayedQueue())
                .to(notificationsExchange())
                .with(ROUTING_KEY_DELAYED);
    }

    @Bean
    public Queue paymentConfirmedQueue() {
        return durableQueueWithDlq(QUEUE_PAYMENT_CONFIRMED);
    }

    @Bean
    public Binding bindPaymentConfirmed() {
        return BindingBuilder.bind(paymentConfirmedQueue())
                .to(notificationsExchange())
                .with(ROUTING_KEY_PAYMENT_CONFIRMED);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        return template;
    }

    private Queue durableQueueWithDlq(String queueName) {
        return QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", EXCHANGE_DLX)
                .withArgument("x-dead-letter-routing-key", ROUTING_KEY_DLQ)
                .build();
    }
}
