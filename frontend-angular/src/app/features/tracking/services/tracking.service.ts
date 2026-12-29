import { environment } from '../../../../environments/environment';
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AuthService } from '../../../core/services/auth.service';

import {
  TrackingEvent,
  TrackingEventRequest,
  ShipmentTrackingSummary,
  DelayAlert,
  GeofenceZone,
  DemoShipment, DemoOverview, GpsPosition, GpsSnapshot, TelemetryRequest
} from '../models/tracking.model';

@Injectable({
  providedIn: 'root'
})
export class TrackingService {

  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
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
  createDemo(late: boolean, vehicleId: number): Observable<DemoShipment> {
    return this.http.post<DemoShipment>(`${this.apiUrl}/demo?late=${late}&vehicleId=${vehicleId}`, {});
  }

  listDemos(): Observable<DemoOverview[]> {
    return this.http.get<DemoOverview[]>(`${this.apiUrl}/demo`);
  }

  getDemo(shipmentId: number): Observable<DemoShipment> {
    return this.http.get<DemoShipment>(`${this.apiUrl}/demo/${shipmentId}`);
  }

  getGpsHistory(shipmentId: number): Observable<GpsPosition[]> {
    return this.http.get<GpsPosition[]>(`${this.apiUrl}/shipment/${shipmentId}/gps`);
  }

  // Native EventSource cannot send the existing Bearer header.
  async streamGps(shipmentId: number, signal: AbortSignal, onSnapshot: (snapshot: GpsSnapshot) => void): Promise<void> {
    const token = this.auth.getToken();
    if (!token) throw new Error('Session expirée');
    const response = await fetch(`${this.apiUrl}/shipment/${shipmentId}/gps/stream`, {
      headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' }, signal
    });
    if (!response.ok || !response.body) throw new Error(`Flux GPS HTTP ${response.status}`);
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    try {
      while (!signal.aborted) {
        const result = await reader.read();
        if (result.done) break;
        buffer = (buffer + decoder.decode(result.value, { stream: true })).replace(/\r\n/g, '\n');
        let end: number;
        while ((end = buffer.indexOf('\n\n')) >= 0) {
          const frame = buffer.slice(0, end);
          buffer = buffer.slice(end + 2);
          const payload = frame.split('\n').filter(line => line.startsWith('data:')).map(line => line.slice(5).trimStart()).join('\n');
          if (payload) onSnapshot(JSON.parse(payload) as GpsSnapshot);
        }
      }
    } finally {
      await reader.cancel().catch(() => undefined);
      reader.releaseLock();
    }
  }}
