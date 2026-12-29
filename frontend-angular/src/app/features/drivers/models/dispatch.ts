import { AvailableVehicle, Driver, ShipmentSummary } from './driver.model';

export function available(driver: Driver): boolean {
  return driver.status === 'AVAILABLE' && !!driver.userId && !driver.licenseExpired &&
    (driver.remainingDrivingMinutes ?? 1) > 0;
}

export function licensed(driver: Driver, vehicle: AvailableVehicle): boolean {
  const permits = (driver.licenseClasses?.trim() || driver.licenseCategory || '').toUpperCase().split(/[,;\s]+/);
  const accepted = vehicle.type === 'TRUCK' ? ['C', 'CE', 'EC']
    : vehicle.type === 'VAN' ? ['B', 'C', 'CE', 'EC', 'D']
    : vehicle.type === 'MOTORCYCLE' ? ['A', 'A1', 'A2'] : [];
  return permits.some(p => accepted.includes(p));
}

export function compatible(vehicles: AvailableVehicle[], transfer: boolean, shipments: ShipmentSummary[]) {
  const weight = shipments.reduce((n, s) => n + (s.totalWeightKg ?? 0), 0);
  const volume = shipments.reduce((n, s) => n + (s.totalVolumeM3 ?? 0), 0);
  return vehicles.filter(v => v.status === 'AVAILABLE' &&
    (transfer ? v.type === 'TRUCK' : v.type === 'VAN' || v.type === 'MOTORCYCLE') &&
    (v.maxWeightKg ?? 0) > 0 && (v.maxVolumeM3 ?? 0) > 0 &&
    weight <= v.maxWeightKg! + 1e-9 && volume <= v.maxVolumeM3! + 1e-9)
    .sort((a, b) => a.maxWeightKg! - b.maxWeightKg! || a.maxVolumeM3! - b.maxVolumeM3! || a.id - b.id);
}

export function suggest(drivers: Driver[], vehicles: AvailableVehicle[]) {
  const candidates = drivers.filter(available)
    .sort((a, b) => (b.remainingDrivingMinutes ?? 0) - (a.remainingDrivingMinutes ?? 0) || a.id - b.id);
  for (const vehicle of vehicles) {
    const driver = candidates.find(d => licensed(d, vehicle));
    if (driver) return {driverId: String(driver.id), vehicleId: String(vehicle.id)};
  }
  return null;
}
