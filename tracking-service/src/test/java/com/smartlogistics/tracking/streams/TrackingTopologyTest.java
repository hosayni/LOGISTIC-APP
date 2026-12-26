package com.smartlogistics.tracking.streams;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlogistics.tracking.entity.TrackingEvent;
import com.smartlogistics.tracking.entity.TrackingStatus;

import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.streams.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.Duration;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class TrackingTopologyTest {

    private TopologyTestDriver driver;
    private TestInputTopic<String, String> input;
    private TestOutputTopic<String, String> aggregated;
    private TestOutputTopic<String, String> delayed;
    private ObjectMapper mapper;
    private Instant now;

    @BeforeEach
    void setUp() {

        mapper = new ObjectMapper().findAndRegisterModules();
        now = Instant.now();

        StreamsBuilder builder = new StreamsBuilder();

        new TrackingTopology().trackingStream(builder, mapper);

        Properties properties = new Properties();

        properties.put(
                StreamsConfig.APPLICATION_ID_CONFIG,
                "tracking-test");

        properties.put(
                StreamsConfig.BOOTSTRAP_SERVERS_CONFIG,
                "localhost:9092");

        properties.put("statestore.cache.max.bytes", 0);

        driver = new TopologyTestDriver(
                builder.build(), properties, now);

        input = driver.createInputTopic(
                "tracking-events",
                new StringSerializer(),
                new StringSerializer());

        aggregated = driver.createOutputTopic(
                "tracking-aggregated",
                new StringDeserializer(),
                new StringDeserializer());

        delayed = driver.createOutputTopic(
                "tracking-delayed-summaries",
                new StringDeserializer(),
                new StringDeserializer());
    }

    @AfterEach
    void tearDown() {
        if (driver != null) {
            driver.close();
        }
    }

    private void sendEvent(
            TrackingStatus status,
            Instant timestamp,
            Instant eta) throws Exception {

        TrackingEvent event = TrackingEvent.builder()
                .shipmentId(1L)
                .trackingCode("SL-KAFKA-TEST")
                .status(status)
                .location("Tanger")
                .timestamp(timestamp)
                .estimatedDelivery(eta)
                .build();

        input.pipeInput(
                "1",
                mapper.writeValueAsString(event),
                timestamp);
    }

    @Test
    void shouldAggregateTrackingEvents() throws Exception {

        sendEvent(
                TrackingStatus.CREATED,
                now,
                now.plus(Duration.ofDays(2)));

        sendEvent(
                TrackingStatus.IN_TRANSIT,
                now.plusSeconds(1),
                null);

        var records = aggregated.readValuesToList();

        assertFalse(records.isEmpty());

        TrackingStreamState summary = mapper.readValue(
                records.get(records.size() - 1),
                TrackingStreamState.class);

        assertEquals(1L, summary.getShipmentId());
        assertEquals(TrackingStatus.IN_TRANSIT,
                summary.getCurrentStatus());

        assertEquals("Tanger", summary.getLastLocation());
        assertNotNull(summary.getEstimatedDelivery());
    }

    @Test
    void shouldDetectExceededEta() throws Exception {

        sendEvent(
                TrackingStatus.IN_TRANSIT,
                now.minusSeconds(60),
                now.minusSeconds(30));

        driver.advanceWallClockTime(Duration.ofSeconds(11));

        assertFalse(delayed.isEmpty());

        TrackingStreamState summary = mapper.readValue(
                delayed.readValue(),
                TrackingStreamState.class);

        assertTrue(summary.isDelayed());
    }

    @Test
    void shouldAvoidDuplicateDelayAlerts() throws Exception {

        sendEvent(
                TrackingStatus.IN_TRANSIT,
                now.minusSeconds(60),
                now.minusSeconds(30));

        driver.advanceWallClockTime(Duration.ofSeconds(11));

        assertEquals(1, delayed.readValuesToList().size());

        driver.advanceWallClockTime(Duration.ofSeconds(30));

        assertTrue(delayed.isEmpty());
    }

    @Test
    void shouldDetectProlongedStage() throws Exception {

        sendEvent(
                TrackingStatus.AT_HUB,
                now.minus(Duration.ofHours(25)),
                null);

        driver.advanceWallClockTime(Duration.ofSeconds(11));

        assertFalse(delayed.isEmpty());
    }

    @Test
    void shouldNotAlertDeliveredShipment() throws Exception {

        sendEvent(
                TrackingStatus.DELIVERED,
                now,
                now.minusSeconds(60));

        driver.advanceWallClockTime(Duration.ofSeconds(11));

        assertTrue(delayed.isEmpty());
    }

    @Test
    void shouldAllowDelayAlertAfterThirtyMinutes() throws Exception {
        sendEvent(TrackingStatus.IN_TRANSIT, now.minusSeconds(60), now.minusSeconds(30));
        driver.advanceWallClockTime(Duration.ofSeconds(11));
        assertEquals(1, delayed.readValuesToList().size());
        driver.advanceWallClockTime(Duration.ofMinutes(29));
        assertTrue(delayed.isEmpty());
        driver.advanceWallClockTime(Duration.ofMinutes(2));
        assertEquals(1, delayed.readValuesToList().size());
    }

    @Test
    void shouldIgnoreOlderStatusAndEtaUpdates() throws Exception {
        sendEvent(TrackingStatus.IN_TRANSIT, now, now.plusSeconds(1800));
        sendEvent(TrackingStatus.CREATED, now.minusSeconds(60), null);
        var etaInput = driver.createInputTopic("tracking.eta.updated.v1", new StringSerializer(), new StringSerializer());
        var current = java.util.Map.of("shipmentId", 1L, "estimatedArrival", now.plusSeconds(3000), "etaUpdatedAt", now);
        var old = java.util.Map.of("shipmentId", 1L, "estimatedArrival", now.plusSeconds(120), "etaUpdatedAt", now.minusSeconds(20));
        etaInput.pipeInput("1", mapper.writeValueAsString(current));
        etaInput.pipeInput("1", mapper.writeValueAsString(old));
        var records = aggregated.readValuesToList();
        var state = mapper.readValue(records.get(records.size() - 1), TrackingStreamState.class);
        assertEquals(TrackingStatus.IN_TRANSIT, state.getCurrentStatus());
        assertEquals(now.plusSeconds(3000), state.getEstimatedArrival());
    }

}
