package com.smartlogistics.shipment.service;

import com.smartlogistics.shipment.dto.ShippingLabelResponse;
import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.repository.ShipmentRepository;
import com.smartlogistics.shipment.repository.ShippingLabelRepository;
import io.minio.MinioClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LabelGenerationServiceTest {

    @Mock
    private ShipmentRepository shipmentRepository;

    @Mock
    private ShippingLabelRepository shippingLabelRepository;

    @Mock
    private MinioClient minioClient;

    @TempDir
    Path tempDir;

    private LabelStorageService labelStorageService;
    private LabelGenerationService labelGenerationService;
    private Shipment sampleShipment;

    @BeforeEach
    void setUp() {
        labelStorageService = new LabelStorageService(minioClient, "labels", false, tempDir.toString());
        labelGenerationService = new LabelGenerationService(
                shipmentRepository, shippingLabelRepository, labelStorageService);

        sampleShipment = Shipment.builder()
                .id(1L)
                .trackingCode("SL-LBL12345")
                .clientId(2L)
                .originAddress("Casablanca, Maarif")
                .destinationAddress("Rabat, Agdal")
                .priority(Priority.EXPRESS)
                .status(ShipmentStatus.CREATED)
                .estimatedDelivery(LocalDate.now().plusDays(2))
                .totalBillableWeightKg(new BigDecimal("12.50"))
                .createdAt(LocalDateTime.now())
                .parcels(List.of(Parcel.builder()
                        .id(1L)
                        .weightKg(5.0)
                        .volumeM3(0.06)
                        .billableWeightKg(new BigDecimal("12.50"))
                        .build()))
                .build();
    }

    @Test
    void generateLabel_shouldProduceValidNonEmptyPdfAndStoreIt() {
        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(sampleShipment));
        when(shippingLabelRepository.findTopByShipmentIdAndFormatOrderByGeneratedAtDesc(1L, LabelFormat.PDF_4X6))
                .thenReturn(Optional.empty());
        when(shippingLabelRepository.save(any(ShippingLabel.class))).thenAnswer(inv -> {
            ShippingLabel l = inv.getArgument(0);
            l.setId(99L);
            return l;
        });

        ShippingLabelResponse response = labelGenerationService.generateLabel(1L, LabelFormat.PDF_4X6);

        assertThat(response.id()).isEqualTo(99L);
        assertThat(response.format()).isEqualTo(LabelFormat.PDF_4X6);
        assertThat(response.storageKey()).contains("SL-LBL12345");

        byte[] stored = labelStorageService.load(response.storageKey());
        assertThat(stored).isNotEmpty();
        String header = new String(stored, 0, Math.min(5, stored.length), StandardCharsets.US_ASCII);
        assertThat(header).isEqualTo("%PDF-");
    }

    @Test
    void buildZplBytes_shouldProduceValidZplCommands() {
        byte[] zplBytes = labelGenerationService.buildZplBytes(sampleShipment);
        String zpl = new String(zplBytes, StandardCharsets.UTF_8);

        assertThat(zpl).startsWith("^XA");
        assertThat(zpl).contains("SL-LBL12345");
        assertThat(zpl).contains("SMARTLOGISTICS");
        assertThat(zpl.trim()).endsWith("^XZ");
    }
}
