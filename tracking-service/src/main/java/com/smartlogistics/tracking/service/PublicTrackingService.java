package com.smartlogistics.tracking.service;

import com.smartlogistics.tracking.entity.*;
import com.smartlogistics.tracking.repository.PublicTrackingTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PublicTrackingService {
    private final PublicTrackingTokenRepository tokens;
    private final TrackingService tracking;
    private final SecureRandom random = new SecureRandom();

    public String issue(Long shipmentId) {
        tracking.getSummary(shipmentId);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new PublicTrackingToken(hash(token), shipmentId));
        return token;
    }

    public PublicView view(String token) {
        if (!token.matches("[A-Za-z0-9_-]{43}")) {
            throw unavailable();
        }
        Long shipmentId = tokens.findById(hash(token))
                .orElseThrow(this::unavailable).getShipmentId();
        ShipmentTrackingSummary summary = tracking.getSummary(shipmentId);
        List<TrackingEvent> history = tracking.getHistory(shipmentId);
        Instant deliveredAt = history.stream()
                .filter(event -> event.getStatus() == TrackingStatus.DELIVERED)
                .map(TrackingEvent::getTimestamp).min(Instant::compareTo).orElse(null);
        if (deliveredAt != null && !Instant.now().isBefore(deliveredAt.plus(14, ChronoUnit.DAYS))) {
            throw unavailable();
        }
        boolean hidePosition = summary.getCurrentStatus() == TrackingStatus.RETURNED
                || summary.getCurrentStatus() == TrackingStatus.RETURN_IN_PROGRESS || deliveredAt != null || summary.getCurrentStatus() == TrackingStatus.CANCELLED
                || summary.getCurrentStatus() == TrackingStatus.DELIVERED;
        return new PublicView(summary.getCurrentStatus(), summary.getEstimatedDelivery(),
                summary.getLastUpdate(), summary.getEstimatedArrival(), summary.getEtaSource(), summary.isDelayed(), hidePosition ? null : summary.getLatitude(),
                hidePosition ? null : summary.getLongitude(),
                history.stream().map(event -> new PublicEvent(event.getStatus(), event.getTimestamp())).toList());
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Tracking link unavailable");
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public record PublicEvent(TrackingStatus status, Instant timestamp) {}
    public record PublicView(TrackingStatus status, Instant estimatedDelivery, Instant lastUpdate, Instant estimatedArrival, String etaSource, boolean delayed,
                             Double latitude, Double longitude, List<PublicEvent> events) {}
}
