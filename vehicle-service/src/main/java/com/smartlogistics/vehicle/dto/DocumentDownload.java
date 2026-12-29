package com.smartlogistics.vehicle.dto;

public record DocumentDownload(
        byte[] content,
        String contentType,
        String fileName
) {
}
