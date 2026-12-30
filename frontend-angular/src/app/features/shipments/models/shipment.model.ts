export type Priority = 'STANDARD' | 'EXPRESS';
export type PaymentMode = 'PREPAID' | 'COD';
export type PaymentStatus = 'UNPAID' | 'PAID' | 'REFUNDED' | 'NOT_APPLICABLE';

export type ShipmentStatus =
  | 'CREATED'
  | 'ASSIGNED'
  | 'PICKED_UP'
  | 'IN_TRANSIT'
  | 'AT_HUB'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'DELAYED'
  | 'CANCELLED'
  | 'LOST';

export type ExtendedShipmentStatus = ShipmentStatus | 'FAILED' | 'RETURN_IN_PROGRESS' | 'RETURNED';

export interface ParcelRequest {
  weightKg: number;
  volumeM3?: number | null;
  fragile: boolean;
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
  volumetricDivisor?: number | null;
}

export interface ParcelResponse {
  anomaly?: string;
  id: number;
  weightKg: number;
  volumeM3: number;
  fragile: boolean;
  lengthCm?: number | null;
  widthCm?: number | null;
  heightCm?: number | null;
  volumetricDivisor?: number | null;
  volumetricWeightKg?: number | null;
  billableWeightKg?: number | null;
}

export interface ShipmentRequest {
  clientId: number;
  originAddress: string;
  destinationAddress: string;
  recipientEmail?: string;
  priority: Priority;
  estimatedDelivery?: string | null;
  parcels: ParcelRequest[];
  paymentMode?: PaymentMode;
  codAmount?: number | null;
}

export interface ShipmentResponse {
  id: number;
  trackingCode: string;
  clientId: number;
  originAddress: string;
  destinationAddress: string;
  priority: Priority;
  status: ShipmentStatus;
  estimatedDelivery: string;
  totalWeightKg?: number | null;
  totalVolumeM3?: number | null;
  totalBillableWeightKg?: number | null;
  paymentMode?: PaymentMode;
  paymentStatus?: PaymentStatus;
  shippingFeeStatus?: PaymentStatus;
  codStatus?: PaymentStatus;
  feeExempt?: boolean;
  delayed?: boolean;
  shippingPrice?: number | null;
  codAmount?: number | null;
  codFeeAmount?: number | null;
  createdAt: string;
  parcels: ParcelResponse[];
}

export interface StatusHistoryResponse {
  id: number;
  shipmentId: number;
  previousStatus: ShipmentStatus | null;
  newStatus: ShipmentStatus;
  reasonCode: string | null;
  actorId: string | null;
  occurredAt: string;
  recordedAt: string;
}

export interface ReturnRequestResponse {
  id: number;
  originalShipmentId: number;
  returnShipmentId: number;
  returnTrackingCode: string;
  reason: string;
  status: string;
  createdAt: string;
}

export interface BulkImportError {
  lineNumber: number;
  rawLine: string;
  message: string;
}

export interface BulkImportReport {
  totalRows: number;
  createdCount: number;
  createdTrackingCodes: string[];
  errors: BulkImportError[];
}

export interface NotificationLogResponse {
  id: number;
  shipmentId: number;
  trackingCode: string;
  clientId: number;
  routingKey: string;
  status: ShipmentStatus;
  message: string;
  createdAt: string;
}

export interface ShipmentQuoteResponse {
  totalActualWeightKg: number;
  totalVolumetricWeightKg: number;
  totalBillableWeightKg: number;
  parcels: {
    actualWeightKg: number;
    volumetricWeightKg: number;
    billableWeightKg: number;
    volumeM3: number;
    volumetricDivisor: number;
  }[];
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}
