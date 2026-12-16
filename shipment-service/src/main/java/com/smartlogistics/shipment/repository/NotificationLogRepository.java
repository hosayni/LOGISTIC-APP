package com.smartlogistics.shipment.repository;

import com.smartlogistics.shipment.entity.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {

    List<NotificationLog> findTop50ByOrderByCreatedAtDesc();

    List<NotificationLog> findTop50ByClientIdOrderByCreatedAtDesc(Long clientId);
}
