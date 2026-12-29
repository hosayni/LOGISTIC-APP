package com.smartlogistics.driver.repository;

import com.smartlogistics.driver.entity.RouteStop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RouteStopRepository extends JpaRepository<RouteStop, Long> {

    List<RouteStop> findByRoutePlanIdOrderBySequenceOrderAsc(Long routePlanId);
}
