package com.smartlogistics.billing.repository;

import com.smartlogistics.billing.entity.PaymentOutboxEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentOutboxRepository extends JpaRepository<PaymentOutboxEvent, UUID> {

    @Query("select e from PaymentOutboxEvent e where e.status = :status "
            + "and (e.nextAttemptAt is null or e.nextAttemptAt <= :now) order by e.createdAt asc")
    List<PaymentOutboxEvent> findDueEvents(
            @Param("status") PaymentOutboxEvent.Status status,
            @Param("now") Instant now,
            Pageable pageable);
}
