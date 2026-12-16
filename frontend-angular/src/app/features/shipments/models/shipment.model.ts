export type Priority = 'STANDARD' | 'EXPRESS';

export type ShipmentStatus =
  | 'CREATED'
  | 'ASSIGNED'
  | 'PICKED_UP'
  | 'IN_TRANSIT'
  | 'AT_HUB'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'DELAYED'
  | 'CANCELLED';

export interface ParcelRequest {
  weightKg: number;
  volumeM3: number;
  fragile: boolean;
}

export interface ParcelResponse {
  id: number;
  weightKg: number;
  volumeM3: number;
  fragile: boolean;
}

export interface ShipmentRequest {
  clientId: number;
  originAddress: string;
  destinationAddress: string;
  priority: Priority;
  estimatedDelivery?: string | null;
  parcels: ParcelRequest[];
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
  createdAt: string;
  parcels: ParcelResponse[];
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

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}
