package com.smartlogistics.shipment.repository;

import com.smartlogistics.shipment.entity.LabelFormat;
import com.smartlogistics.shipment.entity.ShippingLabel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ShippingLabelRepository extends JpaRepository<ShippingLabel, Long> {

    Optional<ShippingLabel> findTopByShipmentIdAndFormatOrderByGeneratedAtDesc(Long shipmentId, LabelFormat format);

    Optional<ShippingLabel> findTopByShipmentIdOrderByGeneratedAtDesc(Long shipmentId);
}
