export type DriverStatus = 'AVAILABLE' | 'ON_DELIVERY' | 'OFF_DUTY';
export type AssignmentStatus = 'ACTIVE' | 'COMPLETED' | 'CANCELLED';

export interface Driver {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  licenseNumber: string;
  licenseCategory: string;
  status: DriverStatus;
  createdAt?: string;
  updatedAt?: string;
}

export interface DriverRequest {
  fullName: string;
  email: string;
  phone: string;
  licenseNumber: string;
  licenseCategory: string;
  status?: DriverStatus;
}

export interface Assignment {
  id: number;
  driverId: number;
  vehicleId: number;
  shipmentId: number;
  status: AssignmentStatus;
  notes?: string | null;
  assignedAt: string;
  completedAt?: string | null;
}

export interface AssignmentRequest {
  driverId: number;
  vehicleId: number;
  shipmentId: number;
  notes?: string;
}

export interface AvailableVehicle {
  id: number;
  plateNumber?: string;
  registrationNumber?: string;
  brand?: string;
  model?: string;
  type?: string;
  maxWeightKg?: number;
  maxVolumeM3?: number;
  status: string;
}

export interface ShipmentSummary {
  id: number;
  trackingCode?: string;
  status?: string;
  originCity?: string;
  destinationCity?: string;
}
