package com.smartlogistics.billing.repository;

import com.smartlogistics.billing.entity.ProcessedWebhookEvent;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ProcessedWebhookEventRepository extends JpaRepository<ProcessedWebhookEvent, String> {
    @Modifying
    @Query(value = "insert into processed_webhook_events (event_id, processed_at) values (:eventId, current_timestamp) on conflict (event_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("eventId") String eventId);
}
