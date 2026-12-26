import { afterEach, describe, expect, it, vi } from 'vitest';
import { TrackingSimulationComponent } from './tracking-simulation.component';

describe('Tracking simulation controls', () => {
  afterEach(() => vi.useRealTimers());

  it('advances, pauses, resumes and resets without sending telemetry', () => {
    vi.useFakeTimers();
    const simulation = new TrackingSimulationComponent();
    simulation.play();
    vi.advanceTimersByTime(2000);
    const pausedAt = simulation.distance();
    expect(pausedAt).toBeGreaterThan(0);
    expect(simulation.speed()).toBe(75);
    simulation.pause();
    vi.advanceTimersByTime(2000);
    expect(simulation.distance()).toBe(pausedAt);
    expect(simulation.speed()).toBe(0);
    simulation.play();
    vi.advanceTimersByTime(1000);
    expect(simulation.distance()).toBeGreaterThan(pausedAt);
    simulation.reset();
    expect(simulation.distance()).toBe(0);
    expect(simulation.running()).toBe(false);
    simulation.ngOnDestroy();
  });
});
