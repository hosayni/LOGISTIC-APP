package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.entity.VehicleDocumentType;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MinioDocumentStorageService implements DocumentStorageService {

    private final MinioClient minioClient;

    @Value("${app.minio.bucket:vehicle-docs}")
    private String bucketName;

    @Override
    public String upload(Long vehicleId, VehicleDocumentType docType, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Le fichier du document est obligatoire.");
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document";
        String safeName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        String storageKey = String.format("vehicles/%d/%s/%s-%s",
                vehicleId, docType.name().toLowerCase(), UUID.randomUUID(), safeName);

        try {
            boolean bucketExists = minioClient.bucketExists(
                    BucketExistsArgs.builder().bucket(bucketName).build()
            );
            if (!bucketExists) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
            }

            String contentType = file.getContentType() != null
                    ? file.getContentType()
                    : "application/octet-stream";

            try (InputStream inputStream = file.getInputStream()) {
                minioClient.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucketName)
                                .object(storageKey)
                                .stream(inputStream, file.getSize(), -1)
                                .contentType(contentType)
                                .build()
                );
            }
            return storageKey;
        } catch (Exception ex) {
            log.error("Erreur upload MinIO vers bucket '{}' pour clé '{}'", bucketName, storageKey, ex);
            throw new BusinessRuleException("Impossible de stocker le document dans MinIO : " + ex.getMessage());
        }
    }
}
