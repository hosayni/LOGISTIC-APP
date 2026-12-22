export type VehicleType = 'TRUCK' | 'VAN' | 'MOTORCYCLE';
export type VehicleStatus = 'AVAILABLE' | 'IN_USE' | 'MAINTENANCE';

export interface Vehicle {
  id: number;
  licensePlate: string;
  type: VehicleType;
  maxWeightKg: number;
  maxVolumeM3: number;
  status: VehicleStatus;
  createdAt?: string;
}

export interface VehicleRequest {
  licensePlate: string;
  type: VehicleType;
  maxWeightKg: number;
  maxVolumeM3: number;
  status?: VehicleStatus;
}

export interface MaintenanceLog {
  id: number;
  vehicleId: number;
  date: string;
  description: string;
  cost: number;
}

export interface MaintenanceLogRequest {
  date: string;
  description: string;
  cost: number;
}
