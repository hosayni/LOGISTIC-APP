import { environment } from '../../../../environments/environment';
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

import {
  TrackingEvent,
  TrackingEventRequest,
  ShipmentTrackingSummary,
  DelayAlert,
  GeofenceZone,
  TelemetryRequest
} from '../models/tracking.model';

@Injectable({
  providedIn: 'root'
})
export class TrackingService {

  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiUrl}/tracking`;

  createEvent(request: TrackingEventRequest): Observable<TrackingEvent> {
    return this.http.post<TrackingEvent>(
      `${this.apiUrl}/events`, request
    );
  }

  getHistory(shipmentId: number): Observable<TrackingEvent[]> {
    return this.http.get<TrackingEvent[]>(
      `${this.apiUrl}/shipment/${shipmentId}`
    );
  }

  getHistoryByCode(code: string): Observable<TrackingEvent[]> {
    return this.http.get<TrackingEvent[]>(
      `${this.apiUrl}/code/${encodeURIComponent(code)}`
    );
  }

  getSummary(shipmentId: number): Observable<ShipmentTrackingSummary> {
    return this.http.get<ShipmentTrackingSummary>(
      `${this.apiUrl}/shipment/${shipmentId}/summary`
    );
  }

  getSummaryByCode(code: string): Observable<ShipmentTrackingSummary> {
    return this.http.get<ShipmentTrackingSummary>(
      `${this.apiUrl}/code/${encodeURIComponent(code)}/summary`
    );
  }

  issuePublicToken(shipmentId: number): Observable<{ token: string }> {
    return this.http.post<{ token: string }>(this.apiUrl + "/shipment/" + shipmentId + "/public-token", {});
  }

  sendTelemetry(payload: TelemetryRequest): Observable<void> {
    return this.http.post<void>(this.apiUrl + '/telemetry', payload);
  }
  getGeofences(): Observable<GeofenceZone[]> {
    return this.http.get<GeofenceZone[]>(this.apiUrl + '/geofences');
  }
  createGeofence(zone: Omit<GeofenceZone, 'id'>): Observable<GeofenceZone> {
    return this.http.post<GeofenceZone>(this.apiUrl + '/geofences', zone);
  }
  getDelays(): Observable<DelayAlert[]> {
    return this.http.get<DelayAlert[]>(
      `${this.apiUrl}/delays`
    );
  }
}
