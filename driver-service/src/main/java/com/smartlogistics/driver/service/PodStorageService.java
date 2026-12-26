package com.smartlogistics.driver.service;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

@Slf4j
@Service
public class PodStorageService {

    @Value("${minio.enabled:false}")
    private boolean minioEnabled;

    @Value("${minio.url:http://localhost:9000}")
    private String minioUrl;

    @Value("${minio.access-key:smartlogistics}")
    private String accessKey;

    @Value("${minio.secret-key:smartlogistics_pass}")
    private String secretKey;

    @Value("${minio.bucket:epod}")
    private String bucket;

    public boolean storeInMinio(String objectKey, byte[] bytes, String contentType) {
        if (!minioEnabled) {
            return false;
        }
        try {
            MinioClient client = buildClient();
            boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            client.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .stream(new ByteArrayInputStream(bytes), bytes.length, -1)
                            .contentType(contentType)
                            .build()
            );
            log.info("ePOD enregistré dans MinIO bucket={} key={}", bucket, objectKey);
            return true;
        } catch (Exception ex) {
            log.warn("MinIO indisponible ({}), fallback sur le disque local", ex.getMessage());
            return false;
        }
    }

    public byte[] loadFromMinio(String objectKey) {
        if (!minioEnabled || objectKey == null || objectKey.isBlank()) {
            return null;
        }
        try (InputStream is = buildClient().getObject(
                GetObjectArgs.builder().bucket(bucket).object(objectKey).build())) {
            return is.readAllBytes();
        } catch (Exception ex) {
            log.warn("Lecture MinIO échouée pour key={} : {}", objectKey, ex.getMessage());
            return null;
        }
    }

    private MinioClient buildClient() {
        return MinioClient.builder()
                .endpoint(minioUrl)
                .credentials(accessKey, secretKey)
                .build();
    }
}
