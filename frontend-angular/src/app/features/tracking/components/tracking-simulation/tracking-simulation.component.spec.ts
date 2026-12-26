import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { of } from 'rxjs';
import { TrackingSimulationComponent } from './tracking-simulation.component';
import { TrackingService } from '../../services/tracking.service';
import { MOROCCO_DEMO_ROUTE, progressAlong, routeDistance, routePosition } from './simulation-route';

describe('Tracking simulation controls', () => {
  afterEach(() => { TestBed.resetTestingModule(); vi.useRealTimers(); });

  it('projects confirmed GPS samples onto the route', () => {
    const total = routeDistance(MOROCCO_DEMO_ROUTE);
    const point = routePosition(MOROCCO_DEMO_ROUTE, total / 2).point;
    expect(progressAlong(MOROCCO_DEMO_ROUTE, point)).toBeCloseTo(total / 2, 4);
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
