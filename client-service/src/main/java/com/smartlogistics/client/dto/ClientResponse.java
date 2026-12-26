package com.smartlogistics.client.dto;

import com.smartlogistics.client.entity.NotificationPreference;

import java.time.LocalDateTime;
import java.util.List;

public record ClientResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        String phoneE164,
        String phoneCountryIso,
        boolean phoneVerified,
        Long companyId,
        NotificationPreference notificationPreference,
        boolean active,
        LocalDateTime createdAt,
        List<AddressResponse> addresses
) {
}
