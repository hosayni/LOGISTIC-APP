package com.smartlogistics.billing.config;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioConfiguration {
    @Bean
    MinioClient minioClient(@Value("${billing.minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${billing.minio.access-key:minioadmin}") String accessKey,
            @Value("${billing.minio.secret-key:minioadmin}") String secretKey) {
        return MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build();
    }
}
