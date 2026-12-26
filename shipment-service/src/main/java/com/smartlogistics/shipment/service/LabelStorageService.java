package com.smartlogistics.shipment.service;

import io.minio.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class LabelStorageService {

    private final MinioClient minioClient;
    private final String bucket;
    private final boolean minioEnabled;
    private final Map<String, byte[]> localFallbackStore = new ConcurrentHashMap<>();

    public LabelStorageService(
            MinioClient minioClient,
            @Value("${minio.bucket:labels}") String bucket,
            @Value("${minio.enabled:false}") boolean minioEnabled
    ) {
        this.minioClient = minioClient;
        this.bucket = bucket;
        this.minioEnabled = minioEnabled;
    }

    public void store(String storageKey, byte[] content, String contentType) {
        localFallbackStore.put(storageKey, content);
        if (!minioEnabled) {
            return;
        }
        try {
            boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(storageKey)
                    .stream(new ByteArrayInputStream(content), content.length, -1)
                    .contentType(contentType)
                    .build());
            log.info("Étiquette archivée dans MinIO [bucket={}, key={}]", bucket, storageKey);
        } catch (Exception ex) {
            log.warn("MinIO indisponible pour [{}], utilisation du stockage local de repli : {}",
                    storageKey, ex.getMessage());
        }
    }

    public byte[] load(String storageKey) {
        if (minioEnabled) {
            try (InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                    .bucket(bucket)
                    .object(storageKey)
                    .build())) {
                return stream.readAllBytes();
            } catch (Exception ex) {
                log.warn("Lecture MinIO échouée pour [{}], bascule sur le cache local : {}",
                        storageKey, ex.getMessage());
            }
        }
        return localFallbackStore.get(storageKey);
    }
}
