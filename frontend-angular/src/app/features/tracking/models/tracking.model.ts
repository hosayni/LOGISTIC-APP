export type TrackingStatus =
  | 'CREATED'
  | 'ASSIGNED'
  | 'PICKED_UP'
  | 'IN_TRANSIT'
  | 'AT_HUB'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'DELAYED'
  | 'CANCELLED';

export interface TrackingEvent {
  id: number;
  shipmentId: number;
  trackingCode: string;
  status: TrackingStatus;
  location: string;
  comment: string | null;
  timestamp: string;
  estimatedDelivery: string | null;
}

export interface ShipmentTrackingSummary {
  shipmentId: number;
  trackingCode: string;
  currentStatus: TrackingStatus;
  lastLocation: string;
  lastUpdate: string;
  estimatedDelivery: string | null;
  estimatedArrival?: string | null;
  etaSource?: string | null;
  lastGeofence?: string | null;
  geofenceInside?: boolean | null;
  latitude?: number | null;
  longitude?: number | null;
  positionRecordedAt?: string | null;
  delayed: boolean;
}

export interface DelayAlert {
  id: number;
  shipmentId: number;
  status: TrackingStatus;
  reason: string;
  detectedAt: string;
  resolved: boolean;
}

export interface TrackingEventRequest {
  shipmentId: number;
  trackingCode: string;
  status: TrackingStatus;
  location: string;
  comment?: string;
  timestamp?: string;
  estimatedDelivery?: string;
}

export const TRACKING_STATUS_LABELS: Record<TrackingStatus, string> = {
  CREATED: 'Cree',
  ASSIGNED: 'Assigne',
  PICKED_UP: 'Recupere',
  IN_TRANSIT: 'En transit',
  AT_HUB: 'Au centre logistique',
  OUT_FOR_DELIVERY: 'En cours de livraison',
  DELIVERED: 'Livre',
  DELAYED: 'En retard',
  CANCELLED: 'Annule'
};

export interface TelemetryRequest {
  vehicleId: number;
  shipmentId: number;
  lat: number;
  lng: number;
  speedKmh: number;
  recordedAt: string;
}
export interface GeofenceZone {
  id: number;
  name: string;
  kind: 'WAREHOUSE' | 'DESTINATION';
  shipmentId: number | null;
  latitude: number;
  longitude: number;
  radiusMeters: number;
}