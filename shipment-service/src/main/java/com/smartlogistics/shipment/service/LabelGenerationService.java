package com.smartlogistics.shipment.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.smartlogistics.shipment.dto.ShippingLabelResponse;
import com.smartlogistics.shipment.entity.*;
import com.smartlogistics.shipment.exception.ResourceNotFoundException;
import com.smartlogistics.shipment.repository.ShipmentRepository;
import com.smartlogistics.shipment.repository.ShippingLabelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class LabelGenerationService {

    private static final Rectangle LABEL_4X6 = new Rectangle(288f, 432f);
    private static final DateTimeFormatter FOOTER_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ShipmentRepository shipmentRepository;
    private final ShippingLabelRepository shippingLabelRepository;
    private final LabelStorageService labelStorageService;

    @Transactional
    public ShippingLabelResponse generateLabel(Long shipmentId, LabelFormat format) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        LabelFormat targetFormat = format != null ? format : LabelFormat.PDF_4X6;

        Optional<ShippingLabel> existingOpt =
                shippingLabelRepository.findTopByShipmentIdAndFormatOrderByGeneratedAtDesc(shipmentId, targetFormat);

        int nextReprintCount = existingOpt.map(existing -> existing.getReprintCount() + 1).orElse(0);
        String pdfReference = buildDocumentReference(shipment.getTrackingCode(), targetFormat, nextReprintCount + 1);

        byte[] content = targetFormat == LabelFormat.ZPL_203DPI
                ? buildZplBytes(shipment, pdfReference)
                : buildPdfBytes(shipment, pdfReference);
        String contentType = targetFormat == LabelFormat.ZPL_203DPI ? "text/plain" : "application/pdf";
        String extension = targetFormat == LabelFormat.ZPL_203DPI ? "zpl" : "pdf";
        int version = nextReprintCount + 1;
        String storageKey = String.format("labels/parcels-v1/%s/%s-v%d.%s",
                shipment.getTrackingCode(), targetFormat.name().toLowerCase(), version, extension);

        labelStorageService.store(storageKey, content, contentType);

        ShippingLabel label;
        if (existingOpt.isPresent()) {
            label = existingOpt.get();
            label.setReprintCount(nextReprintCount);
            label.setStorageKey(storageKey);
            label.setPdfReference(pdfReference);
            label.setGeneratedAt(LocalDateTime.now());
        } else {
            label = ShippingLabel.builder()
                    .shipmentId(shipmentId)
                    .trackingCode(shipment.getTrackingCode())
                    .format(targetFormat)
                    .storageKey(storageKey)
                    .pdfReference(pdfReference)
                    .reprintCount(0)
                    .generatedAt(LocalDateTime.now())
                    .build();
        }

        ShippingLabel saved = shippingLabelRepository.save(label);
        return toResponse(saved);
    }

    @Transactional
    public DownloadedLabel downloadLabel(Long shipmentId, LabelFormat format) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        LabelFormat targetFormat = format != null ? format : LabelFormat.PDF_4X6;

        ShippingLabel label = shippingLabelRepository
                .findTopByShipmentIdAndFormatOrderByGeneratedAtDesc(shipmentId, targetFormat)
                .orElseGet(() -> {
                    generateLabel(shipmentId, targetFormat);
                    return shippingLabelRepository
                            .findTopByShipmentIdAndFormatOrderByGeneratedAtDesc(shipmentId, targetFormat)
                            .orElseThrow();
                });

        boolean missingReference = label.getPdfReference() == null || label.getPdfReference().isBlank();
        String pdfReference = missingReference
                ? buildDocumentReference(shipment.getTrackingCode(), targetFormat, label.getReprintCount() + 1)
                : label.getPdfReference();

        String extension = targetFormat == LabelFormat.ZPL_203DPI ? "zpl" : "pdf";
        String contentType = targetFormat == LabelFormat.ZPL_203DPI ? "text/plain" : "application/pdf";

        boolean legacy = !label.getStorageKey().startsWith("labels/parcels-v1/");
        if (legacy) label.setStorageKey(String.format("labels/parcels-v1/%s/%s.%s",
                shipment.getTrackingCode(), targetFormat.name().toLowerCase(), extension));
        byte[] bytes = missingReference || legacy ? null : labelStorageService.load(label.getStorageKey());
        if (bytes == null || bytes.length == 0) {
            bytes = targetFormat == LabelFormat.ZPL_203DPI
                    ? buildZplBytes(shipment, pdfReference)
                    : buildPdfBytes(shipment, pdfReference);
            labelStorageService.store(label.getStorageKey(), bytes, contentType);
            if (missingReference || legacy) {
                label.setPdfReference(pdfReference);
                shippingLabelRepository.save(label);
            }
        }

        String filename = "label-" + shipment.getTrackingCode() + "." + extension;
        return new DownloadedLabel(filename, contentType, pdfReference, bytes);
    }

    public byte[] buildPdfBytes(Shipment shipment) {
        return buildPdfBytes(shipment, buildDocumentReference(shipment.getTrackingCode(), LabelFormat.PDF_4X6, 1));
    }

    public byte[] buildPdfBytes(Shipment shipment, String pdfReference) {
        String effectiveReference = (pdfReference == null || pdfReference.isBlank())
                ? buildDocumentReference(shipment.getTrackingCode(), LabelFormat.PDF_4X6, 1)
                : pdfReference;
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(LABEL_4X6, 12f, 12f, 12f, 12f);
            PdfWriter.getInstance(document, baos);
            document.open();

            List<Parcel> parcels = shipment.getParcels();
            int totalParcels = Math.max(1, parcels.size());

            Font brandFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, new Color(56, 86, 35));
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
            Font regularFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);
            Font codeFont = FontFactory.getFont(FontFactory.COURIER_BOLD, 11, Color.BLACK);
            Font codFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(180, 30, 30));
            Font refFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, new Color(56, 86, 35));
            Font footerDateFont = FontFactory.getFont(FontFactory.HELVETICA, 7f, Color.DARK_GRAY);

            String generatedTimestamp = LocalDateTime.now().format(FOOTER_DATE_FORMAT);

            for (int i = 0; i < totalParcels; i++) {
                String code = parcelCode(shipment, i);
                byte[] code128Png = generateBarcodePng(code, BarcodeFormat.CODE_128, 240, 50);
                byte[] qrPng = generateBarcodePng("SLP:1:" + code, BarcodeFormat.QR_CODE, 74, 74);
                if (i > 0) {
                    document.newPage();
                }

                PdfPTable headerTable = new PdfPTable(2);
                headerTable.setWidthPercentage(100);
                PdfPCell brandCell = new PdfPCell(new Phrase("SMARTLOGISTICS", brandFont));
                brandCell.setBorder(Rectangle.BOTTOM);
                brandCell.setPaddingBottom(5f);
                headerTable.addCell(brandCell);

                PdfPCell priorityCell = new PdfPCell(new Phrase(
                        shipment.getPriority().name() + "  " + (i + 1) + "/" + totalParcels, boldFont));
                priorityCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                priorityCell.setBorder(Rectangle.BOTTOM);
                priorityCell.setPaddingBottom(5f);
                headerTable.addCell(priorityCell);
                document.add(headerTable);

                Paragraph route = new Paragraph();
                route.setSpacingBefore(6f);
                route.add(new Chunk("EXPÉDITEUR: ", boldFont));
                route.add(new Chunk(shipment.getOriginAddress() + "\n", regularFont));
                route.add(new Chunk("DESTINATAIRE: ", boldFont));
                route.add(new Chunk(shipment.getDestinationAddress() + "\n", regularFont));
                route.add(new Chunk("LIVRAISON EST.: ", boldFont));
                route.add(new Chunk(String.valueOf(shipment.getEstimatedDelivery()), regularFont));
                document.add(route);

                BigDecimal parcelBillable = !parcels.isEmpty() && parcels.get(i).getBillableWeightKg() != null
                        ? parcels.get(i).getBillableWeightKg()
                        : (shipment.getTotalBillableWeightKg() != null ? shipment.getTotalBillableWeightKg() : BigDecimal.ZERO);

                Paragraph weights = new Paragraph();
                weights.setSpacingBefore(5f);
                weights.add(new Chunk("POIDS FACTURABLE: " + parcelBillable + " kg", boldFont));
                if (shipment.getTotalBillableWeightKg() != null) {
                    weights.add(new Chunk(" (Total: " + shipment.getTotalBillableWeightKg() + " kg)", regularFont));
                }
                document.add(weights);

                if (shipment.getPaymentMode() == PaymentMode.COD && shipment.getCodAmount() != null) {
                    PdfPTable codBox = new PdfPTable(1);
                    codBox.setWidthPercentage(100);
                    codBox.setSpacingBefore(6f);
                    PdfPCell codCell = new PdfPCell(new Phrase(
                            "PAIEMENT À LA LIVRAISON (COD) : " + shipment.getCodAmount() + " MAD", codFont));
                    codCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                    codCell.setBackgroundColor(new Color(254, 242, 242));
                    codCell.setPadding(5f);
                    codBox.addCell(codCell);
                    document.add(codBox);
                }

                Image barcodeImg = Image.getInstance(code128Png);
                barcodeImg.setAlignment(Element.ALIGN_CENTER);
                barcodeImg.setSpacingBefore(8f);
                document.add(barcodeImg);

                Paragraph codeText = new Paragraph(code, codeFont);
                codeText.setAlignment(Element.ALIGN_CENTER);
                codeText.setSpacingAfter(6f);
                document.add(codeText);

                Image qrImg = Image.getInstance(qrPng);
                qrImg.setAlignment(Element.ALIGN_CENTER);
                document.add(qrImg);

                PdfPTable footerTable = new PdfPTable(2);
                footerTable.setWidthPercentage(100);
                footerTable.setWidths(new float[]{62f, 38f});
                footerTable.setSpacingBefore(6f);

                PdfPCell refCell = new PdfPCell(new Phrase("Réf. PDF : " + effectiveReference, refFont));
                refCell.setBorder(Rectangle.TOP);
                refCell.setPaddingTop(4f);
                footerTable.addCell(refCell);

                PdfPCell dateCell = new PdfPCell(new Phrase(generatedTimestamp, footerDateFont));
                dateCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                dateCell.setBorder(Rectangle.TOP);
                dateCell.setPaddingTop(4f);
                footerTable.addCell(dateCell);
                document.add(footerTable);
            }

            document.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Erreur lors de la génération de l'étiquette PDF 4x6", ex);
        }
    }

    public byte[] buildZplBytes(Shipment shipment) {
        return buildZplBytes(shipment, buildDocumentReference(shipment.getTrackingCode(), LabelFormat.ZPL_203DPI, 1));
    }

    public byte[] buildZplBytes(Shipment shipment, String docReference) {
        String effectiveReference = (docReference == null || docReference.isBlank())
                ? buildDocumentReference(shipment.getTrackingCode(), LabelFormat.ZPL_203DPI, 1)
                : docReference;
        List<Parcel> parcels = shipment.getParcels();
        int parcelCount = Math.max(1, parcels.size());
        BigDecimal totalWeight = shipment.getTotalBillableWeightKg() != null
                ? shipment.getTotalBillableWeightKg()
                : BigDecimal.ZERO;
        String codLine = (shipment.getPaymentMode() == PaymentMode.COD && shipment.getCodAmount() != null)
                ? "^FO30,210^A0N,26,26^FDCOD AMOUNT: " + shipment.getCodAmount() + " MAD^FS\n"
                : "";
        StringBuilder labels = new StringBuilder();
        for (int i = 0; i < parcelCount; i++) {
            String code = parcelCode(shipment, i);
            String qrPayload = "SLP:1:" + code;
            BigDecimal parcelBillable = !parcels.isEmpty() && parcels.get(i).getBillableWeightKg() != null
                    ? parcels.get(i).getBillableWeightKg()
                    : totalWeight;
            String weightLine = parcelCount > 1
                    ? parcelBillable + " KG (TOTAL: " + totalWeight + " KG)"
                    : parcelBillable + " KG";

            String zpl = "^XA\n"
                    + "^FO30,30^A0N,36,36^FDSMARTLOGISTICS^FS\n"
                    + "^FO520,35^A0N,28,28^FD" + shipment.getPriority().name() + " (" + (i + 1) + "/" + parcelCount + ")^FS\n"
                    + "^FO30,85^GB750,3,3^FS\n"
                    + "^FO30,105^A0N,24,24^FDORIG: " + sanitizeZpl(shipment.getOriginAddress()) + "^FS\n"
                    + "^FO30,140^A0N,24,24^FDDEST: " + sanitizeZpl(shipment.getDestinationAddress()) + "^FS\n"
                    + "^FO30,175^A0N,24,24^FDBILLABLE WT: " + weightLine + "^FS\n"
                    + codLine
                    + "^FO60,255^BY2,3,100^BCN,100,Y,N,N^FD" + code + "^FS\n"
                    + "^FO580,235^BQN,2,5^FDQA," + sanitizeZpl(qrPayload) + "^FS\n"
                    + "^FO30,405^A0N,20,20^FDREF: " + sanitizeZpl(effectiveReference) + "^FS\n"
                    + "^XZ\n";
            labels.append(zpl);
        }
        return labels.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String parcelCode(Shipment shipment, int index) {
        if (shipment.getParcels().isEmpty()) return shipment.getTrackingCode();
        Long id = shipment.getParcels().get(index).getId();
        return id == null ? shipment.getTrackingCode() + "-" + (index + 1) : "PCL-" + id;
    }

    public String buildDocumentReference(String trackingCode, LabelFormat format, int version) {
        String prefix = format == LabelFormat.ZPL_203DPI ? "ZPL" : "PDF";
        return prefix + "-" + trackingCode + "-" + Math.max(1, version);
    }


    private byte[] generateBarcodePng(String value, BarcodeFormat format, int width, int height) throws Exception {
        BitMatrix matrix = new MultiFormatWriter().encode(value, format, width, height);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        }
    }

    private String sanitizeZpl(String input) {
        return input == null ? "" : input.replace("^", " ").replace("~", " ");
    }

    private Shipment findShipmentOrThrow(Long id) {
        return shipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Expédition introuvable avec l'id : " + id));
    }

    private ShippingLabelResponse toResponse(ShippingLabel label) {
        return new ShippingLabelResponse(
                label.getId(),
                label.getShipmentId(),
                label.getTrackingCode(),
                label.getFormat(),
                label.getStorageKey(),
                label.getReprintCount(),
                label.getGeneratedAt(),
                label.getPdfReference()
        );
    }

    public record DownloadedLabel(String filename, String contentType, String pdfReference, byte[] content) {
    }
}
