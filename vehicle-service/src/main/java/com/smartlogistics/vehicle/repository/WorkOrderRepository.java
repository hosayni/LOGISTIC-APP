package com.smartlogistics.vehicle.repository;

import com.smartlogistics.vehicle.entity.WorkOrder;
import com.smartlogistics.vehicle.entity.WorkOrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {

    List<WorkOrder> findAllByOrderByCreatedAtDesc();

    List<WorkOrder> findByVehicleIdOrderByCreatedAtDesc(Long vehicleId);

    boolean existsByScheduleIdAndStatusIn(Long scheduleId, Collection<WorkOrderStatus> statuses);
}
