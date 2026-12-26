package com.smartlogistics.tracking.repository;

import com.smartlogistics.tracking.entity.PublicTrackingToken;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublicTrackingTokenRepository extends JpaRepository<PublicTrackingToken, String> {}
