import { environment } from '../../../../environments/environment';
import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

import {
  TrackingEvent,
  TrackingEventRequest,
  ShipmentTrackingSummary,
  DelayAlert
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

  getDelays(): Observable<DelayAlert[]> {
    return this.http.get<DelayAlert[]>(
      `${this.apiUrl}/delays`
    );
  }
}
