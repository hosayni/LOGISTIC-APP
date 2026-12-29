package com.smartlogistics.shipment.service;

import io.minio.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
public class LabelStorageService {

    private static final int MAX_CACHE_ENTRIES = 128;

    private final MinioClient minioClient;
    private final String bucket;
    private final boolean minioEnabled;
    private final Path fallbackRootDir;
    private final Map<String, byte[]> localFallbackStore = Collections.synchronizedMap(
            new LinkedHashMap<>(MAX_CACHE_ENTRIES, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
                    return size() > MAX_CACHE_ENTRIES;
                }
            }
    );

    public LabelStorageService(MinioClient minioClient, String bucket, boolean minioEnabled) {
        this(minioClient, bucket, minioEnabled, "./storage/labels");
    }

    @Autowired
    public LabelStorageService(
            MinioClient minioClient,
            @Value("${minio.bucket:labels}") String bucket,
            @Value("${minio.enabled:false}") boolean minioEnabled,
            @Value("${shipment.labels.storage-dir:./storage/labels}") String fallbackDir
    ) {
        this.minioClient = minioClient;
        this.bucket = bucket;
        this.minioEnabled = minioEnabled;
        this.fallbackRootDir = Paths.get(fallbackDir).toAbsolutePath().normalize();
    }

    public void store(String storageKey, byte[] content, String contentType) {
        localFallbackStore.put(storageKey, content);
        writeToDiskFallback(storageKey, content);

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
            log.warn("MinIO indisponible pour [{}], utilisation du stockage disque/mémoire de repli : {}",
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
                log.warn("Lecture MinIO échouée pour [{}], bascule sur le stockage de repli : {}",
                        storageKey, ex.getMessage());
            }
        }
        byte[] inMemory = localFallbackStore.get(storageKey);
        if (inMemory != null) {
            return inMemory;
        }
        byte[] onDisk = readFromDiskFallback(storageKey);
        if (onDisk != null) {
            localFallbackStore.put(storageKey, onDisk);
        }
        return onDisk;
    }

    private void writeToDiskFallback(String storageKey, byte[] content) {
        try {
            Path target = resolveSafePath(storageKey);
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException | IllegalArgumentException ex) {
            log.warn("Écriture disque de repli ignorée pour [{}] : {}", storageKey, ex.getMessage());
        }
    }

    private byte[] readFromDiskFallback(String storageKey) {
        try {
            Path target = resolveSafePath(storageKey);
            if (Files.isRegularFile(target)) {
                return Files.readAllBytes(target);
            }
        } catch (IOException | IllegalArgumentException ex) {
            log.warn("Lecture disque de repli échouée pour [{}] : {}", storageKey, ex.getMessage());
        }
        return null;
    }

    private Path resolveSafePath(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new IllegalArgumentException("Clé de stockage invalide");
        }
        Path resolved = fallbackRootDir.resolve(storageKey).normalize();
        if (!resolved.startsWith(fallbackRootDir)) {
            throw new IllegalArgumentException("Chemin de stockage hors du répertoire autorisé : " + storageKey);
        }
        return resolved;
    }
}
