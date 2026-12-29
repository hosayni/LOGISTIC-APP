package com.smartlogistics.vehicle.service;

import com.smartlogistics.vehicle.dto.DocumentDownload;
import com.smartlogistics.vehicle.entity.VehicleDocumentType;
import com.smartlogistics.vehicle.exception.BusinessRuleException;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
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

    @Override
    public DocumentDownload download(String storageKey) {
        try {
            StatObjectResponse stat = minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(bucketName)
                            .object(storageKey)
                            .build()
            );
            String contentType = stat.contentType() != null
                    ? stat.contentType()
                    : "application/octet-stream";

            try (InputStream stream = minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(bucketName)
                            .object(storageKey)
                            .build()
            )) {
                byte[] bytes = stream.readAllBytes();
                String fileName = extractFileName(storageKey);
                return new DocumentDownload(bytes, contentType, fileName);
            }
        } catch (Exception ex) {
            log.error("Erreur téléchargement MinIO depuis bucket '{}' pour clé '{}'", bucketName, storageKey, ex);
            throw new BusinessRuleException("Impossible de récupérer le fichier du document : " + ex.getMessage());
        }
    }

    private String extractFileName(String storageKey) {
        int lastSlash = storageKey.lastIndexOf('/');
        String raw = lastSlash >= 0 ? storageKey.substring(lastSlash + 1) : storageKey;
        // Retire le préfixe UUID (36 caractères + '-') si présent
        if (raw.length() > 37 && raw.charAt(36) == '-') {
            return raw.substring(37);
        }
        return raw;
    }
}
