package com.smartlogistics.shipment.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.ShipmentNotificationEvent;
import com.smartlogistics.shipment.entity.OutboxEvent;
import com.smartlogistics.shipment.entity.OutboxStatus;
import com.smartlogistics.shipment.entity.Priority;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import com.smartlogistics.shipment.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxRelaySchedulerTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @InjectMocks
    private OutboxRelayScheduler scheduler;

    @Test
    void relayPendingEvents_shouldMarkPublishedOnAck() throws Exception {
        ShipmentNotificationEvent payload = new ShipmentNotificationEvent(
                1L, "SL-OUTBOX01", 2L, null, ShipmentStatus.CREATED,
                Priority.EXPRESS, RabbitMQConfig.ROUTING_KEY_CREATED, "Created", LocalDateTime.now()
        );
        OutboxEvent event = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateId(1L)
                .routingKey(RabbitMQConfig.ROUTING_KEY_CREATED)
                .payloadJson(objectMapper.writeValueAsString(payload))
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .createdAt(LocalDateTime.now())
                .build();

        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING))
                .thenReturn(List.of(event));
        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.EXCHANGE_NOTIFICATIONS),
                eq(RabbitMQConfig.ROUTING_KEY_CREATED),
                any(ShipmentNotificationEvent.class),
                any(CorrelationData.class)
        );

        scheduler.relayPendingEvents();

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(event.getPublishedAt()).isNotNull();
        verify(outboxEventRepository).save(event);
    }

    @Test
    void relayPendingEvents_shouldMarkFailedAfterMaxRetries() throws Exception {
        ShipmentNotificationEvent payload = new ShipmentNotificationEvent(
                2L, "SL-OUTBOX02", 2L, null, ShipmentStatus.CREATED,
                Priority.STANDARD, RabbitMQConfig.ROUTING_KEY_CREATED, "Created", LocalDateTime.now()
        );
        OutboxEvent event = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateId(2L)
                .routingKey(RabbitMQConfig.ROUTING_KEY_CREATED)
                .payloadJson(objectMapper.writeValueAsString(payload))
                .status(OutboxStatus.PENDING)
                .retryCount(4)
                .createdAt(LocalDateTime.now())
                .build();

        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING))
                .thenReturn(List.of(event));
        doThrow(new RuntimeException("RabbitMQ down"))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class), any(CorrelationData.class));

        scheduler.relayPendingEvents();

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(event.getRetryCount()).isEqualTo(5);
        verify(outboxEventRepository).save(event);
    }
}
