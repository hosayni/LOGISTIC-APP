package com.smartlogistics.tracking.streams;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.entity.TrackingStatus;
import org.apache.kafka.streams.processor.PunctuationType;
import org.apache.kafka.streams.processor.api.Processor;
import org.apache.kafka.streams.processor.api.ProcessorContext;
import org.apache.kafka.streams.processor.api.Record;
import org.apache.kafka.streams.state.TimestampedKeyValueStore;
import org.apache.kafka.streams.state.ValueAndTimestamp;
import org.apache.kafka.streams.state.KeyValueIterator;
import org.apache.kafka.streams.KeyValue;

import java.time.Duration;
import java.time.Instant;

public class DelayProcessor
        implements Processor<String, String, String, String> {

    private final ObjectMapper mapper;

    private org.apache.kafka.streams.state.KeyValueStore<String, String> dedupStore;
    private ProcessorContext<String, String> context;
    private TimestampedKeyValueStore<String, String> store;

    public DelayProcessor(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void init(ProcessorContext<String, String> context) {

        this.context = context;

        this.dedupStore = context.getStateStore("delay-dedup-store");

        this.store = context.getStateStore(
                "tracking-summary-store");

        context.schedule(
                Duration.ofSeconds(10),
                PunctuationType.WALL_CLOCK_TIME,
                this::checkDelays
        );
    }

    @Override
    public void process(Record<String, String> record) {
        checkDelays(context.currentSystemTimeMs());
    }

    private void checkDelays(long timestamp) {

        Instant now = Instant.ofEpochMilli(timestamp);

        try (KeyValueIterator<String, ValueAndTimestamp<String>> iterator =
                     store.all()) {

            while (iterator.hasNext()) {

                KeyValue<String, ValueAndTimestamp<String>> entry = iterator.next();

                try {
                    TrackingStreamState state = mapper.readValue(
                            entry.value.value(), TrackingStreamState.class);

                    TrackingStatus status = state.getCurrentStatus();

                    if (status == null
                            || status == TrackingStatus.DELIVERED
                            || status == TrackingStatus.CANCELLED) {
                        continue;
                    }

                    boolean etaExceeded =
                            state.getEstimatedDelivery() != null
                            && (now.isAfter(state.getEstimatedDelivery()) || (state.getEstimatedArrival() != null && state.getEstimatedArrival().isAfter(state.getEstimatedDelivery())));

                    Instant stageStart = state.getStageStartedAt();

                    if (stageStart == null) {
                        stageStart = state.getLastUpdate();
                    }

                    boolean stageExceeded =
                            stageStart != null
                            && now.isAfter(
                                stageStart.plus(Duration.ofHours(24)));

                    if (etaExceeded || stageExceeded) {

                        String alertKey = entry.key + ":" + status.name();

                        String last = dedupStore.get(alertKey);
                        if (last != null && !last.equals("SENT") && now.isBefore(Instant.ofEpochMilli(Long.parseLong(last)).plus(Duration.ofMinutes(30)))) {
                            continue;
                        }

                        state.setDelayed(true);
                        state.getAlertedStatuses().add(status.name());

                        context.forward(
                            new Record<>(
                                entry.key,
                                mapper.writeValueAsString(state),
                                timestamp
                            )
                        );

                        dedupStore.put(alertKey, Long.toString(timestamp));
                    }

                } catch (Exception e) {
                    throw new IllegalStateException(
                            "Delay detection failed", e);
                }
            }
        }
    }

    @Override
    public void close() {
    }
}
