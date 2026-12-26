import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { of } from 'rxjs';
import { TrackingSimulationComponent } from './tracking-simulation.component';
import { TrackingService } from '../../services/tracking.service';
import { DemoOverview, TrackingStatus } from '../../models/tracking.model';
import { MOROCCO_DEMO_ROUTE, progressAlong, routeDistance, routePosition } from './simulation-route';

describe('Tracking simulation controls', () => {
  afterEach(() => { TestBed.resetTestingModule(); vi.useRealTimers(); });

  it('projects confirmed GPS samples onto the route', () => {
    const total = routeDistance(MOROCCO_DEMO_ROUTE);
    const point = routePosition(MOROCCO_DEMO_ROUTE, total / 2).point;
    expect(progressAlong(MOROCCO_DEMO_ROUTE, point)).toBeCloseTo(total / 2, 4);
  });

  it('counts distinct vehicles separately from their shipments and filters live statuses', () => {
    TestBed.configureTestingModule({ providers: [{ provide: TrackingService, useValue: {} }] });
    const simulation = TestBed.runInInjectionContext(() => new TrackingSimulationComponent());
    const run = (shipmentId: number, vehicleId: number, currentStatus: TrackingStatus, delayed = false): DemoOverview => ({
      vehicleId, summary: { shipmentId, trackingCode: `DEMO-${shipmentId}`, currentStatus, lastLocation: 'Casablanca',
        lastUpdate: '2026-12-26T10:00:00Z', estimatedDelivery: null, delayed }
    });
    simulation.fleet.set([run(1, 7, 'IN_TRANSIT'), run(2, 7, 'DELIVERED'), run(3, 11, 'IN_TRANSIT', true)]);
    expect(simulation.uniqueVehicles()).toBe(2);
    expect(simulation.fleet().length).toBe(3);
    expect(simulation.inTransit()).toBe(2);
    expect(simulation.deliveredCount()).toBe(1);
    expect(simulation.delayedCount()).toBe(1);
    simulation.fleetFilter.set('delayed');
    expect(simulation.filteredFleet().map(item => item.summary.shipmentId)).toEqual([3]);
    expect(simulation.progressFor(simulation.fleet()[0])).toBeNull();
    expect(simulation.progressFor(simulation.fleet()[1])).toBe(100);
  });
  it('publishes telemetry only after creating a dedicated demo and connecting SSE', async () => {
    vi.useFakeTimers();
    const api = {
      createDemo: vi.fn(() => of({ shipmentId: 8000000000001, vehicleId: 1, trackingCode: 'DEMO-V3-TEST',
        route: { source: 'FALLBACK', points: MOROCCO_DEMO_ROUTE }, zones: [] })),
      streamGps: vi.fn((_id, signal, update) => {
        update({ status: 'IN_TRANSIT', latitude: null, longitude: null });
        return new Promise<void>(resolve => signal.addEventListener('abort', resolve));
      }),
      listDemos: vi.fn(() => of([])), getHistory: vi.fn(() => of([])), sendTelemetry: vi.fn((_payload: unknown) => of(undefined))
    };
    TestBed.configureTestingModule({ providers: [{ provide: TrackingService, useValue: api }] });
    const simulation = TestBed.runInInjectionContext(() => new TrackingSimulationComponent());
    simulation.play();
    expect(api.sendTelemetry).not.toHaveBeenCalled();
    await simulation.create();
    simulation.play();
    await vi.advanceTimersByTimeAsync(2200);
    expect(api.sendTelemetry).toHaveBeenCalledTimes(2);
    expect(api.sendTelemetry.mock.calls[0][0]).toMatchObject({ shipmentId: 8000000000001, vehicleId: 1 });
    simulation.pause();
    await vi.advanceTimersByTimeAsync(5000);
    expect(api.sendTelemetry).toHaveBeenCalledTimes(2);
    simulation.play();
    await vi.advanceTimersByTimeAsync(100);
    expect(api.sendTelemetry).toHaveBeenCalledTimes(3);
    simulation.pause();
  });
});
