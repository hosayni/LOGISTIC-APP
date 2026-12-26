package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.GeofenceState;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GeofenceStateRepository extends JpaRepository<GeofenceState, String> {}
