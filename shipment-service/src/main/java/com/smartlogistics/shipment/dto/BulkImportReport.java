package com.smartlogistics.shipment.dto;

import java.util.List;

public record BulkImportReport(
        int totalRows,
        int createdCount,
        List<String> createdTrackingCodes,
        List<BulkImportError> errors
) {
    public record BulkImportError(
            int lineNumber,
            String rawLine,
            String message
    ) {
    }
}
