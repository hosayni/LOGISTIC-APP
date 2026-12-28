import { describe, expect, it } from 'vitest';
import { distanceKm, MOROCCO_DEMO_ROUTE, routePosition } from './simulation-route';

describe('Morocco GPS demonstration', () => {
  const route = MOROCCO_DEMO_ROUTE;
  const total = route.slice(1).reduce((sum, point, i) => sum + distanceKm(route[i], point), 0);

  it('starts and finishes at the configured cities', () => {
    expect(routePosition(route, 0).point).toEqual(route[0]);
    expect(routePosition(route, total + 1).point).toEqual(route[route.length - 1]);
    expect(total).toBeGreaterThan(80);
    expect(total).toBeLessThan(120);
  });

  it('splits the route continuously at the current GPS position', () => {
    const position = routePosition(route, total / 2);
    expect(position.travelled.at(-1)).toEqual(position.point);
    expect(position.remaining[0]).toEqual(position.point);
    expect(position.travelled[0]).toEqual(route[0]);
    expect(position.remaining.at(-1)).toEqual(route.at(-1));
  });
});
