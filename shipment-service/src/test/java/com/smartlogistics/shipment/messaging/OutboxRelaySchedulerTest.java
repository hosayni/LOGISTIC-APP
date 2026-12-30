package com.smartlogistics.shipment.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.shipment.entity.OutboxEvent;
import com.smartlogistics.shipment.entity.OutboxStatus;
import com.smartlogistics.shipment.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class OutboxRelaySchedulerTest {

    @Test
    void usesExponentialBackoffBefore24hAndMarksFailedAfter24h() {
        OutboxEventRepository repo = mock(OutboxEventRepository.class);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        ObjectMapper mapper = new ObjectMapper();
        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(repo, rabbit, mapper);

        OutboxEvent recent = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateId(1L)
                .routingKey("notification.shipment.created")
                .payloadJson("{invalid")
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .createdAt(LocalDateTime.now().minusMinutes(5))
                .build();
        scheduler.publishSingleEvent(recent);
        assertThat(recent.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(recent.getRetryCount()).isEqualTo(1);
        assertThat(recent.getNextAttemptAt()).isAfter(LocalDateTime.now());
        assertThat(recent.getLastError()).isNotBlank();

        OutboxEvent expired = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateId(2L)
                .routingKey("notification.shipment.created")
                .payloadJson("{invalid")
                .status(OutboxStatus.PENDING)
                .retryCount(10)
                .createdAt(LocalDateTime.now().minusHours(25))
                .build();
        scheduler.publishSingleEvent(expired);
        assertThat(expired.getStatus()).isEqualTo(OutboxStatus.FAILED);
    }

    @Test
    void replayFailedEventsResetsStatusAndRetryCount() {
        OutboxEventRepository repo = mock(OutboxEventRepository.class);
        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(repo, mock(RabbitTemplate.class), new ObjectMapper());
        OutboxEvent failed = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .status(OutboxStatus.FAILED)
                .retryCount(12)
                .lastError("Broker down")
                .createdAt(LocalDateTime.now().minusHours(30))
                .build();
        when(repo.findByStatusOrderByCreatedAtAsc(OutboxStatus.FAILED)).thenReturn(List.of(failed));

        int count = scheduler.replayFailedEvents();

        assertThat(count).isEqualTo(1);
        assertThat(failed.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(failed.getRetryCount()).isZero();
        assertThat(failed.getLastError()).isNull();
        assertThat(failed.getNextAttemptAt()).isNotNull();
    }
}
