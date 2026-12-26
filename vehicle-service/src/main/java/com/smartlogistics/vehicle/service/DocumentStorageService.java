package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.entity.VehicleDocumentType;
import org.springframework.web.multipart.MultipartFile;

public interface DocumentStorageService {

    String upload(Long vehicleId, VehicleDocumentType docType, MultipartFile file);
}
