package com.smartlogistics.shipment.messaging;

import com.smartlogistics.shipment.config.RabbitMQConfig;
import com.smartlogistics.shipment.dto.ShipmentNotificationEvent;
import com.smartlogistics.shipment.entity.NotificationLog;
import com.smartlogistics.shipment.entity.Priority;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import com.smartlogistics.shipment.repository.NotificationLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ShipmentNotificationConsumerTest {

    @Mock
    private NotificationLogRepository notificationLogRepository;

    @InjectMocks
    private ShipmentNotificationConsumer consumer;

    @Test
    void handleShipmentNotification_shouldPersistNotificationLog() {
        ShipmentNotificationEvent event = new ShipmentNotificationEvent(
                1L,
                "SL-ABCDEF12",
                2L,
                ShipmentStatus.CREATED,
                ShipmentStatus.ASSIGNED,
                Priority.EXPRESS,
                RabbitMQConfig.ROUTING_KEY_STATUS_CHANGED,
                "Expédition SL-ABCDEF12 assignée",
                LocalDateTime.now()
        );

        consumer.handleShipmentNotification(event);

        ArgumentCaptor<NotificationLog> captor = ArgumentCaptor.forClass(NotificationLog.class);
        verify(notificationLogRepository).save(captor.capture());
        assertThat(captor.getValue().getTrackingCode()).isEqualTo("SL-ABCDEF12");
        assertThat(captor.getValue().getRoutingKey()).isEqualTo(RabbitMQConfig.ROUTING_KEY_STATUS_CHANGED);
    }

    @Test
    void handleShipmentNotification_shouldThrowOnInvalidEventForDlq() {
        assertThatThrownBy(() -> consumer.handleShipmentNotification(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
