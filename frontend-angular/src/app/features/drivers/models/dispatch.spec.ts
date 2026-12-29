import { describe, expect, it } from 'vitest';
import { compatible, suggest } from './dispatch';
import { Driver, AvailableVehicle } from './driver.model';

describe('Dispatch assistance', () => {
  const alice = {id: 9, userId: 3, licenseCategory: 'B', status: 'AVAILABLE', remainingDrivingMinutes: 50} as Driver;
  const van: AvailableVehicle = {id: 1, type: 'VAN', status: 'AVAILABLE', maxWeightKg: 25, maxVolumeM3: 1};
  const truck = {...van, type: 'TRUCK', id: 2};

  it('checks combined load, volume, mode and availability', () => {
    const item = {id: 5, totalWeightKg: 10, totalVolumeM3: 0.5};
    expect(compatible([truck, van], false, [item,item])).toEqual([van]);
    expect(compatible([truck, van], true, [item])).toEqual([truck]);
    expect(compatible([van], false, [item, {...item, totalVolumeM3: 0.51}])).toEqual([]);
    expect(compatible([van], false, [item, {...item, totalWeightKg: 16}])).toEqual([]);
    expect(compatible([{...van, status: 'MAINTENANCE'}], false, [item])).toEqual([]);
  });

  it('suggests only licensed, linked drivers with driving time left', () => {
    expect(suggest([alice], [truck])).toBeNull();
    expect(suggest([{...alice, userId: null}, {...alice, remainingDrivingMinutes: 0},
      {...alice, licenseExpired: true}], [van])).toBeNull();
    expect(suggest([alice, {...alice, id: 8, remainingDrivingMinutes: 100}], [van]))
      .toEqual({driverId: '8', vehicleId: '1'});
  });
});
