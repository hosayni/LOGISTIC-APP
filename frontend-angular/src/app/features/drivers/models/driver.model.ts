export type DriverStatus = 'AVAILABLE' | 'ON_DELIVERY' | 'OFF_DUTY';
export type AssignmentStatus = 'ACTIVE' | 'COMPLETED' | 'FAILED' | 'RETURN_TO_SENDER' | 'CANCELLED';
export type FailureReason =
  | 'CUSTOMER_ABSENT'
  | 'REFUSED'
  | 'INVALID_ADDRESS'
  | 'COD_UNAVAILABLE'
  | 'DAMAGED';
export type NextAction = 'ADDRESS_REVIEW' | 'DAMAGE_REVIEW' | 'REATTEMPT_NEXT_DAY' | 'RETURN_TO_SENDER';
export type ProofType = 'PHOTO' | 'SIGNATURE' | 'OTP_PIN' | 'BARCODE' | 'FAILURE_EVIDENCE';

export interface DeliveryProof {
  id: number;
  assignmentId: number;
  shipmentId: number;
  driverId: number;
  proofType: ProofType;
  recipientName?: string | null;
  originalFilename: string;
  contentType: string;
  fileSizeBytes: number;
  storageKey?: string | null;
  capturedLat?: number | null;
  capturedLng?: number | null;
  downloadUrl: string;
  capturedAt: string;
}

export interface OtpStatusResponse {
  assignmentId: number;
  sent: boolean;
  verified: boolean;
  attemptsUsed: number;
  maxAttempts: number;
  message: string;
}

export interface Driver {
  id: number;
  userId?: number | null;
  fullName: string;
  email: string;
  phone: string;
  licenseNumber: string;
  licenseCategory: string;
  licenseClasses?: string;
  licenseExpiryDate?: string | null;
  licenseExpired?: boolean;
  maxDailyDrivingMinutes?: number;
  usedDrivingMinutesToday?: number;
  remainingDrivingMinutes?: number;
  status: DriverStatus;
  createdAt?: string;
  updatedAt?: string;
}

export interface DriverRequest {
  userId?: number | null;
  fullName: string;
  email: string;
  phone: string;
  licenseNumber: string;
  licenseCategory: string;
  licenseClasses?: string;
  licenseExpiryDate?: string | null;
  maxDailyDrivingMinutes?: number;
  usedDrivingMinutesToday?: number;
  status?: DriverStatus;
}

export interface Assignment {
  stopNumber?: number;
  routePlanId?: number;
  originHub?: string;
  destinationHub?: string;
  id: number;
  driverId: number;
  vehicleId: number;
  shipmentId: number;
  idempotencyKey?: string | null;
  status: AssignmentStatus;
  notes?: string | null;
  attemptCount?: number;
  assignedAt: string;
  completedAt?: string | null;
}

export interface AssignmentRequest {
  driverId: number;
  vehicleId: number;
  shipmentId: number;
  notes?: string;
}

export interface FailDeliveryRequest {
  failureReason: FailureReason;
  failureNotes?: string;
  rescheduledDate?: string | null;
  evidencePhotoKey?: string | null;
}

export interface DeliveryAttempt {
  id: number;
  assignmentId: number;
  shipmentId: number;
  attemptNumber: number;
  maxAttempts: number;
  outcome: string;
  failureReason?: FailureReason;
  failureNotes?: string;
  evidencePhotoKey?: string | null;
  nextAction?: NextAction;
  rescheduledDate?: string | null;
  occurredAt: string;
}

export interface ReassignRequest {
  newDriverId: number;
  newVehicleId: number;
  reason?: string;
}

export interface AvailableVehicle {
  id: number;
  licensePlate?: string;
  plateNumber?: string;
  registrationNumber?: string;
  brand?: string;
  model?: string;
  type?: string;
  maxWeightKg?: number;
  maxVolumeM3?: number;
  status: string;
}

export interface RouteProposal {
  shipmentIds: number[];
  driverId: number;
  vehicleId: number;
  weightKg: number;
  volumeM3: number;
}

export interface DispatchPreview {
  routes: RouteProposal[];
  excluded: {shipmentId: number; reason: string}[];
  driverIds: number[];
  vehicleIds: number[];
}

export interface DispatchHub {
  code: string;
  label: string;
  lat: number | null;
  lng: number | null;
}

export interface ShipmentSummary {
  priority?: string;
  hub?: string;
  blocked?: string;
  reviewReason?: string;
  retryOn?: string;
  deliveryLat?: number | null;
  deliveryLng?: number | null;
  totalWeightKg?: number;
  totalVolumeM3?: number;
  destinationAddress?: string;
  id: number;
  trackingCode?: string;
  status?: string;
  originCity?: string;
  destinationCity?: string;
}

export type RoutePlanStatus = 'PENDING' | 'SOLVING' | 'OPTIMIZED' | 'DISPATCHED';

export interface RouteStopInput {
  shipmentId: number;
  lat: number;
  lng: number;
  weightKg?: number | null;
}

export interface RouteOptimizeRequest {
  planDate?: string | null;
  driverId?: number | null;
  vehicleId?: number | null;
  maxPayloadKg?: number | null;
  depotLat?: number | null;
  depotLng?: number | null;
  stops: RouteStopInput[];
}

export interface RouteStopResponse {
  id: number;
  routePlanId: number;
  driverId?: number | null;
  vehicleId?: number | null;
  shipmentId: number;
  sequenceOrder: number;
  lat: number;
  lng: number;
  weightKg?: number | null;
  plannedArrival?: string | null;
}

export interface RoutePlanResponse {
  planId: number;
  planDate?: string | null;
  status: RoutePlanStatus;
  totalDistanceKm: number;
  totalDurationMinutes: number;
  distanceSource: string;
  createdAt?: string | null;
  stops: RouteStopResponse[];
}
