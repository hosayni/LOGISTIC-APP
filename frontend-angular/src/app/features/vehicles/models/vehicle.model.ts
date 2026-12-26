export type VehicleType = 'TRUCK' | 'VAN' | 'MOTORCYCLE';
export type VehicleStatus = 'AVAILABLE' | 'IN_USE' | 'MAINTENANCE';
export type LicenseClass = 'B' | 'C' | 'CE';
export type VehicleDocumentType = 'INSURANCE' | 'REGISTRATION' | 'TECHNICAL_INSPECTION';
export type InspectionType = 'PRE_TRIP' | 'POST_TRIP';
export type SafetyStatus = 'SAFE' | 'UNSAFE';
export type DefectSeverity = 'MINOR' | 'CRITICAL';

export interface Vehicle {
  id: number;
  licensePlate: string;
  type: VehicleType;
  maxWeightKg: number;
  maxVolumeM3: number;
  status: VehicleStatus;
  createdAt?: string;
  vin?: string | null;
  currentOdometerKm?: number | null;
  maxPayloadKg?: number | null;
  cargoVolumeM3?: number | null;
  heightMeters?: number | null;
  requiredLicenseClass?: LicenseClass | null;
  capabilities?: string | null;
}

export interface VehicleRequest {
  licensePlate: string;
  type: VehicleType;
  maxWeightKg: number;
  maxVolumeM3: number;
  status?: VehicleStatus;
  vin?: string | null;
  currentOdometerKm?: number | null;
  maxPayloadKg?: number | null;
  cargoVolumeM3?: number | null;
  heightMeters?: number | null;
  requiredLicenseClass?: LicenseClass | null;
  capabilities?: string | null;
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

export interface VehicleDocument {
  id: number;
  vehicleId: number;
  docType: VehicleDocumentType;
  referenceNumber: string;
  issueDate: string;
  expiryDate: string;
  storageKey: string;
  expired: boolean;
  createdAt?: string;
}

export interface ComplianceStatus {
  vehicleId: number;
  compliant: boolean;
  vehicleStatus: VehicleStatus;
  expiredDocuments: VehicleDocument[];
  expiringSoonDocuments: VehicleDocument[];
}

export interface InspectionDefect {
  id?: number;
  category: string;
  severity: DefectSeverity;
  description: string;
  photoKey?: string | null;
  resolved?: boolean;
}

export interface InspectionReport {
  id: number;
  vehicleId: number;
  driverId: number;
  inspectionType: InspectionType;
  safetyStatus: SafetyStatus;
  submittedAt: string;
  defects: InspectionDefect[];
}

export interface InspectionReportRequest {
  inspectionType: InspectionType;
  driverId: number;
  safetyStatus: SafetyStatus;
  defects: InspectionDefect[];
}

export interface FuelLog {
  id: number;
  vehicleId: number;
  odometerKm: number;
  liters: number;
  totalCost: number;
  fullTankFlag: boolean;
  filledAt: string;
}

export interface FuelLogRequest {
  odometerKm: number;
  liters: number;
  totalCost: number;
  fullTankFlag: boolean;
  filledAt: string;
}

export interface VehicleTco {
  vehicleId: number;
  fromDate: string;
  toDate: string;
  totalFuelCost: number;
  totalMaintenanceCost: number;
  totalCost: number;
  distanceKm: number;
  costPerKm: number | null;
  litersPer100Km: number | null;
}
