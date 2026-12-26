package com.smartlogistics.tracking.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class TrackingStreamService {
    private final Map<SseEmitter, Subscription> subscriptions = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Supplier<?> snapshot) {
        Object initial = snapshot.get();
        SseEmitter emitter = new SseEmitter(Duration.ofMinutes(30).toMillis());
        Subscription subscription = new Subscription(snapshot, initial);
        subscriptions.put(emitter, subscription);
        emitter.onCompletion(() -> subscriptions.remove(emitter));
        emitter.onError(error -> subscriptions.remove(emitter));
        emitter.onTimeout(() -> {
            subscriptions.remove(emitter);
            emitter.complete();
        });
        try {
            emitter.send(SseEmitter.event().name("tracking").data(initial).reconnectTime(3000));
        } catch (Exception ex) {
            subscriptions.remove(emitter);
            emitter.completeWithError(ex);
        }
        return emitter;
    }

    @Scheduled(fixedDelay = 1000)
    public void refresh() {
        Instant now = Instant.now();
        subscriptions.forEach((emitter, subscription) -> {
            try {
                Object snapshot = subscription.snapshot.get();
                if (!snapshot.equals(subscription.previous)) {
                    emitter.send(SseEmitter.event().name("tracking").data(snapshot));
                    subscription.previous = snapshot;
                }
                if (!now.isBefore(subscription.heartbeat.plusSeconds(25))) {
                    emitter.send(SseEmitter.event().comment("heartbeat"));
                    subscription.heartbeat = now;
                }
            } catch (Exception ex) {
                subscriptions.remove(emitter);
                emitter.complete();
            }
        });
    }

    private static class Subscription {
        private final Supplier<?> snapshot;
        private Object previous;
        private Instant heartbeat = Instant.now();

        private Subscription(Supplier<?> snapshot, Object previous) {
            this.snapshot = snapshot;
            this.previous = previous;
        }
    }
}
