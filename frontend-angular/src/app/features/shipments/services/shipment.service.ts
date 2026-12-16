import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  NotificationLogResponse,
  PageResponse,
  ShipmentRequest,
  ShipmentResponse,
  ShipmentStatus
} from '../models/shipment.model';

@Injectable({
  providedIn: 'root'
})
export class ShipmentService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiUrl}/shipments`;

  getShipments(filters: {
    status?: ShipmentStatus | '';
    clientId?: number | null;
    trackingCode?: string;
    page?: number;
    size?: number;
  }): Observable<PageResponse<ShipmentResponse>> {
    let params = new HttpParams()
      .set('page', String(filters.page ?? 0))
      .set('size', String(filters.size ?? 10));

    if (filters.status) {
      params = params.set('status', filters.status);
    }
    if (filters.clientId !== null && filters.clientId !== undefined) {
      params = params.set('clientId', String(filters.clientId));
    }
    if (filters.trackingCode && filters.trackingCode.trim().length > 0) {
      params = params.set('trackingCode', filters.trackingCode.trim());
    }

    return this.http.get<PageResponse<ShipmentResponse>>(this.apiUrl, { params });
  }

  getShipmentById(id: number): Observable<ShipmentResponse> {
    return this.http.get<ShipmentResponse>(`${this.apiUrl}/${id}`);
  }

  getShipmentByTrackingCode(trackingCode: string): Observable<ShipmentResponse> {
    return this.http.get<ShipmentResponse>(`${this.apiUrl}/tracking/${encodeURIComponent(trackingCode)}`);
  }

  createShipment(payload: ShipmentRequest): Observable<ShipmentResponse> {
    return this.http.post<ShipmentResponse>(this.apiUrl, payload);
  }

  updateStatus(id: number, status: ShipmentStatus): Observable<ShipmentResponse> {
    return this.http.patch<ShipmentResponse>(`${this.apiUrl}/${id}/status`, { status });
  }

  cancelShipment(id: number): Observable<ShipmentResponse> {
    return this.http.put<ShipmentResponse>(`${this.apiUrl}/${id}/cancel`, {});
  }

  getNotifications(clientId?: number | null): Observable<NotificationLogResponse[]> {
    let params = new HttpParams();
    if (clientId !== null && clientId !== undefined) {
      params = params.set('clientId', String(clientId));
    }
    return this.http.get<NotificationLogResponse[]>(`${this.apiUrl}/notifications`, { params });
  }
}
