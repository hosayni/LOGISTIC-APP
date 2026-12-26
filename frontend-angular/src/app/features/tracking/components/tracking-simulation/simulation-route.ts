export type GpsPoint = [number, number];

// Démonstration du corridor Casablanca–Rabat, avec points de passage approximatifs.
export const MOROCCO_DEMO_ROUTE: GpsPoint[] = [
  [33.5731, -7.5898], [33.590, -7.548], [33.650, -7.445],
  [33.702, -7.385], [33.759, -7.270], [33.838, -7.140],
  [33.910, -6.981], [33.961, -6.891], [34.0209, -6.8416]
];

export function distanceKm(a: GpsPoint, b: GpsPoint): number {
  const rad = Math.PI / 180;
  const h = Math.sin((b[0] - a[0]) * rad / 2) ** 2
    + Math.cos(a[0] * rad) * Math.cos(b[0] * rad) * Math.sin((b[1] - a[1]) * rad / 2) ** 2;
  return 6371 * 2 * Math.asin(Math.sqrt(Math.min(1, h)));
}

export function routePosition(route: GpsPoint[], distance: number) {
  const travelled = [route[0]];
  let remaining = Math.max(0, distance);
  for (let index = 1; index < route.length; index++) {
    const from = route[index - 1];
    const to = route[index];
    const length = distanceKm(from, to);
    if (remaining < length) {
      const fraction = remaining / length;
      const point: GpsPoint = [from[0] + (to[0] - from[0]) * fraction, from[1] + (to[1] - from[1]) * fraction];
      return { point, travelled: [...travelled, point], remaining: [point, ...route.slice(index)] };
    }
    remaining -= length;
    travelled.push(to);
  }
  return { point: route[route.length - 1], travelled, remaining: [route[route.length - 1]] };
}

export function routeDistance(route: GpsPoint[]): number {
  return route.slice(1).reduce((sum, point, i) => sum + distanceKm(route[i], point), 0);
}

// Project a confirmed position onto the closest route segment.
export function progressAlong(route: GpsPoint[], point: GpsPoint): number {
  let closest = Infinity;
  let progress = 0;
  let passed = 0;
  for (let i = 1; i < route.length; i++) {
    const a = route[i - 1], b = route[i];
    const scale = Math.cos(point[0] * Math.PI / 180);
    const x = (b[1] - a[1]) * scale, y = b[0] - a[0];
    const length = distanceKm(a, b);
    const fraction = Math.max(0, Math.min(1, (((point[1] - a[1]) * scale * x) + (point[0] - a[0]) * y) / (x * x + y * y || 1)));
    const projected: GpsPoint = [a[0] + fraction * (b[0] - a[0]), a[1] + fraction * (b[1] - a[1])];
    const error = distanceKm(point, projected);
    if (error < closest) { closest = error; progress = passed + fraction * length; }
    passed += length;
  }
  return progress;
}
