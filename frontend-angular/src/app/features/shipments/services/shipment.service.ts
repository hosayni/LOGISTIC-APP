import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  BulkImportReport,
  ExtendedShipmentStatus,
  NotificationLogResponse,
  PageResponse,
  ReturnRequestResponse,
  ShipmentQuoteResponse,
  ShipmentRequest,
  ShipmentResponse,
  StatusHistoryResponse
} from '../models/shipment.model';

@Injectable({
  providedIn: 'root'
})
export class ShipmentService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiUrl}/shipments`;

  getShipments(filters: {
    status?: ExtendedShipmentStatus | '';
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

  getStatusHistory(id: number): Observable<StatusHistoryResponse[]> {
    return this.http.get<StatusHistoryResponse[]>(`${this.apiUrl}/${id}/history`);
  }

  createShipment(payload: ShipmentRequest, idempotencyKey?: string): Observable<ShipmentResponse> {
    const headers = idempotencyKey
      ? new HttpHeaders({ 'Idempotency-Key': idempotencyKey })
      : undefined;
    return this.http.post<ShipmentResponse>(this.apiUrl, payload, { headers });
  }

  calculateQuote(priority: string, parcels: ShipmentRequest['parcels']): Observable<ShipmentQuoteResponse> {
    return this.http.post<ShipmentQuoteResponse>(`${this.apiUrl}/quote`, { priority, parcels });
  }

  updateCodAmount(id: number, codAmount: number): Observable<ShipmentResponse> {
    return this.http.patch<ShipmentResponse>(`${this.apiUrl}/${id}/cod`, { codAmount });
  }

  repriceShipment(id: number): Observable<ShipmentResponse> {
    return this.http.post<ShipmentResponse>(`${this.apiUrl}/${id}/reprice`, {});
  }

  updateStatus(id: number, status: ExtendedShipmentStatus): Observable<ShipmentResponse> {
    return this.http.patch<ShipmentResponse>(`${this.apiUrl}/${id}/status`, { status });
  }

  cancelShipment(id: number): Observable<ShipmentResponse> {
    return this.http.put<ShipmentResponse>(`${this.apiUrl}/${id}/cancel`, {});
  }

  downloadLabelPdf(id: number): Observable<Blob> {
    return this.http.get(`${this.apiUrl}/${id}/labels/download?format=PDF_4X6`, {
      responseType: 'blob'
    });
  }

  downloadLabelZpl(id: number): Observable<Blob> {
    return this.http.get(`${this.apiUrl}/${id}/labels/download?format=ZPL_203DPI`, {
      responseType: 'blob'
    });
  }

  createReturnRequest(id: number, reason: string, parcelIds: number[]): Observable<ReturnRequestResponse> {
    return this.http.post<ReturnRequestResponse>(`${this.apiUrl}/${id}/return`, { reason, parcelIds });
  }

  getReturnRequests(id: number): Observable<ReturnRequestResponse[]> {
    return this.http.get<ReturnRequestResponse[]>(`${this.apiUrl}/${id}/returns`);
  }

  approveReturnRequest(returnId: number): Observable<ReturnRequestResponse> {
    return this.http.patch<ReturnRequestResponse>(`${this.apiUrl}/returns/${returnId}/approve`, {});
  }

  completeReturnRequest(returnId: number): Observable<ReturnRequestResponse> {
    return this.http.patch<ReturnRequestResponse>(`${this.apiUrl}/returns/${returnId}/complete`, {});
  }

  bulkImportCsv(file: File): Observable<BulkImportReport> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<BulkImportReport>(`${this.apiUrl}/bulk-import`, formData);
  }

  getNotifications(clientId?: number | null): Observable<NotificationLogResponse[]> {
    let params = new HttpParams();
    if (clientId !== null && clientId !== undefined) {
      params = params.set('clientId', String(clientId));
    }
    return this.http.get<NotificationLogResponse[]>(`${this.apiUrl}/notifications`, { params });
  }
}
