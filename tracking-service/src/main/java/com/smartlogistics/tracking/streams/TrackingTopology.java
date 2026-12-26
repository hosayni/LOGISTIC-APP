package com.smartlogistics.tracking.streams;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.entity.TrackingEvent;
import com.smartlogistics.tracking.entity.ShipmentTrackingSummary;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.*;
import org.apache.kafka.streams.state.KeyValueStore;
import org.apache.kafka.common.utils.Bytes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TrackingTopology {

    @Bean
    public KStream<String, String> trackingStream(
            StreamsBuilder builder,
            ObjectMapper mapper) {

        builder.addStateStore(
            org.apache.kafka.streams.state.Stores.keyValueStoreBuilder(
                org.apache.kafka.streams.state.Stores.persistentKeyValueStore(
                    "delay-dedup-store"),
                Serdes.String(),
                Serdes.String()
            )
        );

        KStream<String, String> events = builder.stream(
                "tracking-events",
                Consumed.with(Serdes.String(), Serdes.String())
        );

        KTable<String, String> summaries = events.merge(builder.stream("tracking.eta.updated.v1", Consumed.with(Serdes.String(), Serdes.String())))
                .filter((key, value) -> key != null && value != null)
                .groupByKey(
                    Grouped.with(Serdes.String(), Serdes.String())
                )
                .aggregate(
                    () -> "{}",
                    (key, value, previous) -> {
                        try {
                            TrackingStreamState summary = mapper.readValue(previous, TrackingStreamState.class);
                            var node = mapper.readTree(value);
                            if (node.has("etaUpdatedAt")) {
                                EtaUpdate eta = mapper.readValue(value, EtaUpdate.class);
                                var updated = eta.etaUpdatedAt();
                                if (summary.getEtaUpdatedAt() == null || updated.isAfter(summary.getEtaUpdatedAt())) {
                                    summary.setEtaUpdatedAt(updated);
                                    summary.setEstimatedArrival(eta.estimatedArrival());
                                }
                                return mapper.writeValueAsString(summary);
                            }

                            TrackingEvent event = mapper.readValue(
                                    value, TrackingEvent.class);

                            if (summary.getLastUpdate() == null
                                || event.getTimestamp().isAfter(
                                    summary.getLastUpdate())) {

                                summary.setShipmentId(
                                    event.getShipmentId());
                                summary.setTrackingCode(
                                    event.getTrackingCode());
                                if (summary.getStageStartedAt() == null || summary.getCurrentStatus() != event.getStatus()) {
                                    summary.setStageStartedAt(event.getTimestamp());
                                }

                                summary.setCurrentStatus(
                                    event.getStatus());
                                summary.setLastLocation(
                                    event.getLocation());
                                summary.setLastUpdate(
                                    event.getTimestamp());

                                if (event.getEstimatedDelivery() != null) {
                                    summary.setEstimatedDelivery(
                                        event.getEstimatedDelivery());
                                }
                            }

                            return mapper.writeValueAsString(summary);

                        } catch (Exception e) {
                            throw new IllegalStateException(
                                "Tracking aggregation failed", e);
                        }
                    },
                    Materialized
                        .<String, String, KeyValueStore<Bytes, byte[]>>
                            as("tracking-summary-store")
                        .withKeySerde(Serdes.String())
                        .withValueSerde(Serdes.String())
                );

        summaries.toStream().to(
                "tracking-aggregated",
                Produced.with(Serdes.String(), Serdes.String())
        );

        summaries.toStream()
                .process(
                    () -> new DelayProcessor(mapper),
                    "tracking-summary-store",
                    "delay-dedup-store"
                )
                .to(
                    "tracking-delayed-summaries",
                    Produced.with(Serdes.String(), Serdes.String())
                );

        return events;
    }
    private record EtaUpdate(Long shipmentId, java.time.Instant estimatedArrival, java.time.Instant etaUpdatedAt) {}
}
