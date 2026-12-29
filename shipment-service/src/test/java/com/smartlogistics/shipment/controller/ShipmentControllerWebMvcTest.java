package com.smartlogistics.shipment.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.shipment.dto.*;
import com.smartlogistics.shipment.entity.LabelFormat;
import com.smartlogistics.shipment.entity.PaymentMode;
import com.smartlogistics.shipment.entity.Priority;
import com.smartlogistics.shipment.entity.ShipmentStatus;
import com.smartlogistics.shipment.exception.BusinessRuleException;
import com.smartlogistics.shipment.exception.IdempotencyConflictException;
import com.smartlogistics.shipment.service.LabelGenerationService;
import com.smartlogistics.shipment.service.ShipmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ShipmentController.class)
class ShipmentControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ShipmentService shipmentService;

    @MockitoBean
    private LabelGenerationService labelGenerationService;

    @Test
    void usesLinkedClientInsteadOfAccountForDocuments() throws Exception {
        ShipmentResponse response = new ShipmentResponse(
                10L, "SL-MVC001", 7L, "Casablanca", "Rabat",
                Priority.EXPRESS, ShipmentStatus.CREATED, LocalDate.now(),
                2.5, 0.06, BigDecimal.TEN, PaymentMode.COD,
                BigDecimal.TEN, BigDecimal.TEN, LocalDateTime.now(), List.of());
        when(shipmentService.getShipmentById(10L)).thenReturn(response);
        mockMvc.perform(get("/api/shipments/10").header("X-User-Role", "CLIENT")
                        .header("X-User-Id", "15").header("X-Client-Id", "7"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/shipments/10/labels/download").header("X-User-Role", "CLIENT")
                        .header("X-User-Id", "7").header("X-Client-Id", "15"))
                .andExpect(status().isForbidden());
    }

    @Test
    void driverListShouldFilterByDriverUserIdAndInvalidFormatReturns400() throws Exception {
        when(shipmentService.getShipments(eq(null), eq(null), eq(3L), eq(null), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());

        mockMvc.perform(get("/api/shipments")
                        .header("X-User-Role", "DRIVER")
                        .header("X-User-Id", "3"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/shipments")
                        .header("X-User-Role", "DRIVER"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/shipments/10/labels")
                        .param("format", "PDF")
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createShipment_shouldReturn201WithWeightFields() throws Exception {
        ShipmentRequest req = new ShipmentRequest(
                1L, "Casablanca", "Rabat", Priority.EXPRESS, LocalDate.now().plusDays(2),
                List.of(new ParcelRequest(2.5, 0.06, false)), PaymentMode.COD, new BigDecimal("250.00")
        );
        ShipmentResponse resp = new ShipmentResponse(
                10L, "SL-MVC001", 1L, "Casablanca", "Rabat",
                Priority.EXPRESS, ShipmentStatus.CREATED, LocalDate.now().plusDays(2),
                2.5, 0.06, new BigDecimal("12.00"), PaymentMode.COD,
                new BigDecimal("250.00"), new BigDecimal("10.00"), LocalDateTime.now(), List.of()
        );

        when(shipmentService.createShipment(any(ShipmentRequest.class), eq("idem-mvc-1"))).thenReturn(resp);

        mockMvc.perform(post("/api/shipments")
                        .header("Idempotency-Key", "idem-mvc-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trackingCode").value("SL-MVC001"))
                .andExpect(jsonPath("$.totalWeightKg").value(2.5))
                .andExpect(jsonPath("$.totalVolumeM3").value(0.06))
                .andExpect(jsonPath("$.paymentMode").value("COD"));
    }

    @Test
    void createShipment_shouldReturn409OnIdempotencyConflict() throws Exception {
        ShipmentRequest req = new ShipmentRequest(
                1L, "Casablanca", "Rabat", Priority.STANDARD, null,
                List.of(new ParcelRequest(1.0, 0.01, false))
        );
        when(shipmentService.createShipment(any(ShipmentRequest.class), eq("idem-conflict")))
                .thenThrow(new IdempotencyConflictException("Conflit d'idempotence"));

        mockMvc.perform(post("/api/shipments")
                        .header("Idempotency-Key", "idem-conflict")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void createShipment_shouldReturn400WhenValidationFails() throws Exception {
        String invalidJson = "{\"clientId\":1,\"originAddress\":\"\",\"destinationAddress\":\"\",\"priority\":\"STANDARD\",\"parcels\":[]}";

        mockMvc.perform(post("/api/shipments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.originAddress").exists());
    }

    @Test
    void updateCod_shouldReturn400WhenPickedUpRuleViolated() throws Exception {
        when(shipmentService.updateCodAmount(eq(5L), any(BigDecimal.class)))
                .thenThrow(new BusinessRuleException("Modification COD interdite dès PICKED_UP"));

        mockMvc.perform(patch("/api/shipments/5/cod")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codAmount\": 300.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void downloadLabel_shouldReturnPdfAttachment() throws Exception {
        byte[] pdf = "%PDF-1.4 label".getBytes(StandardCharsets.US_ASCII);
        when(labelGenerationService.downloadLabel(1L, LabelFormat.PDF_4X6))
                .thenReturn(new LabelGenerationService.DownloadedLabel(
                        "label-SL-1.pdf", "application/pdf", "PDF-SL-1-1", pdf));

        mockMvc.perform(get("/api/shipments/1/labels/download").param("format", "PDF_4X6"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"label-SL-1.pdf\""))
                .andExpect(header().string("X-Document-Reference", "PDF-SL-1-1"))
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(pdf));
    }

    @Test
    void bulkImport_shouldReturnImportReport() throws Exception {
        MockMultipartFile csv = new MockMultipartFile(
                "file", "shipments.csv", "text/csv", "clientId,origin,dest,priority,weightKg,volumeM3\n".getBytes(StandardCharsets.UTF_8));
        when(shipmentService.bulkImportCsv(any()))
                .thenReturn(new BulkImportReport(1, 1, List.of("SL-CSV1"), List.of()));

        mockMvc.perform(multipart("/api/shipments/bulk-import").file(csv))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(1))
                .andExpect(jsonPath("$.createdTrackingCodes[0]").value("SL-CSV1"));
    }
}
