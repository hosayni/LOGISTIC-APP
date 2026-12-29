package com.smartlogistics.shipment.service;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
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
    void generateLabel_shouldProduceValidNonEmptyPdfWithReferenceFooterAndStoreIt() throws Exception {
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
        assertThat(response.pdfReference()).isEqualTo("PDF-SL-LBL12345-1");

        byte[] stored = labelStorageService.load(response.storageKey());
        assertThat(stored).isNotEmpty();
        String header = new String(stored, 0, Math.min(5, stored.length), StandardCharsets.US_ASCII);
        assertThat(header).isEqualTo("%PDF-");

        try (PdfReader reader = new PdfReader(stored)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            String pageText = extractor.getTextFromPage(1);
            assertThat(pageText).contains("Réf. PDF : PDF-SL-LBL12345-1");
            assertThat(pageText).contains("SL-LBL12345");
        }
    }

    @Test
    void downloadLabel_shouldBackfillMissingPdfReferenceOnLegacyLabel() throws Exception {
        ShippingLabel legacy = ShippingLabel.builder()
                .id(77L)
                .shipmentId(1L)
                .trackingCode("SL-LBL12345")
                .format(LabelFormat.PDF_4X6)
                .storageKey("labels/SL-LBL12345/pdf_4x6.pdf")
                .pdfReference(null)
                .reprintCount(0)
                .generatedAt(LocalDateTime.now().minusDays(1))
                .build();

        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(sampleShipment));
        when(shippingLabelRepository.findTopByShipmentIdAndFormatOrderByGeneratedAtDesc(1L, LabelFormat.PDF_4X6))
                .thenReturn(Optional.of(legacy));
        when(shippingLabelRepository.save(any(ShippingLabel.class))).thenAnswer(inv -> inv.getArgument(0));

        LabelGenerationService.DownloadedLabel downloaded =
                labelGenerationService.downloadLabel(1L, LabelFormat.PDF_4X6);

        assertThat(downloaded.pdfReference()).isEqualTo("PDF-SL-LBL12345-1");
        try (PdfReader reader = new PdfReader(downloaded.content())) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            String pageText = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(pageText).contains("Réf. PDF : PDF-SL-LBL12345-1");
        }
    }

    @Test
    void generateLabel_shouldIncrementPdfReferenceOnReprint() {
        ShippingLabel existing = ShippingLabel.builder()
                .id(50L)
                .shipmentId(1L)
                .trackingCode("SL-LBL12345")
                .format(LabelFormat.PDF_4X6)
                .storageKey("labels/SL-LBL12345/pdf_4x6.pdf")
                .pdfReference("PDF-SL-LBL12345-1")
                .reprintCount(0)
                .generatedAt(LocalDateTime.now().minusHours(1))
                .build();

        when(shipmentRepository.findById(1L)).thenReturn(Optional.of(sampleShipment));
        when(shippingLabelRepository.findTopByShipmentIdAndFormatOrderByGeneratedAtDesc(1L, LabelFormat.PDF_4X6))
                .thenReturn(Optional.of(existing));
        when(shippingLabelRepository.save(any(ShippingLabel.class))).thenAnswer(inv -> inv.getArgument(0));

        ShippingLabelResponse reprinted = labelGenerationService.generateLabel(1L, LabelFormat.PDF_4X6);

        assertThat(reprinted.reprintCount()).isEqualTo(1);
        assertThat(reprinted.pdfReference()).isEqualTo("PDF-SL-LBL12345-2");
        assertThat(reprinted.storageKey()).endsWith("pdf_4x6-v2.pdf");
    }

    @Test
    void labelsIdentifyEachParcelAcrossReprints() {
        sampleShipment.setParcels(List.of(
                Parcel.builder().id(1L).billableWeightKg(new BigDecimal("4.00")).build(),
                Parcel.builder().id(2L).billableWeightKg(new BigDecimal("8.50")).build()
        ));
        for (String ref : List.of("REF1","REF2")) {
            String zpl = new String(labelGenerationService.buildZplBytes(sampleShipment, ref), StandardCharsets.UTF_8);
            assertThat(zpl).containsOnlyOnce("SLP:1:PCL-1").containsOnlyOnce("SLP:1:PCL-2")
                    .contains("(1/2)", "(2/2)")
                    .contains("BILLABLE WT: 4.00 KG (TOTAL: 12.50 KG)")
                    .contains("BILLABLE WT: 8.50 KG (TOTAL: 12.50 KG)");
        }
    }

    @Test
    void buildZplBytes_shouldProduceValidZplCommandsWithReferenceAndQrPayload() {
        byte[] zplBytes = labelGenerationService.buildZplBytes(sampleShipment, "ZPL-SL-LBL12345-1");
        String zpl = new String(zplBytes, StandardCharsets.UTF_8);

        assertThat(zpl).startsWith("^XA");
        assertThat(zpl).contains("SL-LBL12345");
        assertThat(zpl).contains("SMARTLOGISTICS");
        assertThat(zpl).contains("REF: ZPL-SL-LBL12345-1");
        assertThat(zpl).contains("SLP:1:");
        assertThat(zpl.trim()).endsWith("^XZ");
    }
}
