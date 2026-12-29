package com.smartlogistics.billing.repository;

import com.smartlogistics.billing.entity.MerchantRemittanceItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantRemittanceItemRepository extends JpaRepository<MerchantRemittanceItem, Long> {
    boolean existsByTrackingNumber(String trackingNumber);
}
