package com.smartlogistics.shipment.service;

import io.minio.MinioClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class LabelStorageServiceTest {

    @Mock
    private MinioClient minioClient;

    @TempDir
    Path tempDir;

    @Test
    void storeAndLoad_shouldPersistToDiskAcrossServiceInstances() {
        byte[] pdfBytes = "%PDF-1.4 sample label".getBytes(StandardCharsets.UTF_8);
        String key = "labels/SL-DISK001/pdf_4x6.pdf";

        LabelStorageService writer = new LabelStorageService(minioClient, "labels", false, tempDir.toString());
        writer.store(key, pdfBytes, "application/pdf");

        LabelStorageService readerAfterRestart = new LabelStorageService(minioClient, "labels", false, tempDir.toString());
        byte[] loaded = readerAfterRestart.load(key);

        assertThat(loaded).isEqualTo(pdfBytes);
    }

    @Test
    void load_shouldRejectPathTraversalKeysSafely() {
        LabelStorageService service = new LabelStorageService(minioClient, "labels", false, tempDir.toString());

        byte[] result = service.load("../../etc/passwd");

        assertThat(result).isNull();
    }
}
