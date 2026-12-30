import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  Assignment,
  AssignmentRequest,
  AvailableVehicle,
  DeliveryAttempt,
  DeliveryProof,
  Driver,
  DriverRequest,
  DispatchHub,
  DispatchPreview,
  DriverStatus,
  FailDeliveryRequest,
  OtpStatusResponse,
  ProofType,
  ReassignRequest,
  RouteOptimizeRequest,
  RoutePlanResponse,
  ShipmentSummary
} from '../models/driver.model';

export interface DriverShift {
  id: number;
  driverId: number;
  clockInAt: string;
  clockOutAt?: string | null;
  status: 'ACTIVE' | 'COMPLETED';
  logs: { id: number; dutyStatus: 'DRIVING' | 'BREAK' | 'ON_DUTY' | 'OFF_DUTY'; startedAt: string; endedAt?: string | null }[];
}

export interface DriverIncident {
  id: number;
  type: string;
  assignmentId: number;
  routePlanId?: number;
  shipmentId: number;
  vehicleId: number;
  driverId: number;
  reportedAt: string;
}

@Injectable({
  providedIn: 'root'
})
export class DriverService {
  private readonly http = inject(HttpClient);
  private readonly driversUrl = `${environment.apiUrl}/drivers`;
  private readonly assignmentsUrl = `${environment.apiUrl}/assignments`;
  private readonly routePlansUrl = `${environment.apiUrl}/route-plans`;
  private readonly vehiclesUrl = `${environment.apiUrl}/vehicles`;
  private readonly shipmentsUrl = `${environment.apiUrl}/shipments`;

  getAllDrivers(): Observable<Driver[]> {
    return this.http.get<Driver[]>(this.driversUrl);
  }

  getDriverUsers(): Observable<{ id: number; fullName: string; email: string; role: string; active: boolean }[]> {
    return this.http.get<{ id: number; fullName: string; email: string; role: string; active: boolean }[]>(
      `${environment.apiUrl}/users`,
      { params: { role: 'DRIVER', active: 'true' } }
    );
  }

  getAvailableDrivers(): Observable<Driver[]> {
    return this.http.get<Driver[]>(`${this.driversUrl}/available`);
  }

  getDriverByEmail(email: string): Observable<Driver> {
    return this.http.get<Driver>(`${this.driversUrl}/by-email`, { params: { email } });
  }

  createDriver(payload: DriverRequest): Observable<Driver> {
    return this.http.post<Driver>(this.driversUrl, payload);
  }

  updateDriver(id: number, payload: DriverRequest): Observable<Driver> {
    return this.http.put<Driver>(`${this.driversUrl}/${id}`, payload);
  }

  updateDriverStatus(id: number, status: DriverStatus): Observable<Driver> {
    return this.http.patch<Driver>(`${this.driversUrl}/${id}/status`, { status });
  }

  deleteDriver(id: number): Observable<void> {
    return this.http.delete<void>(`${this.driversUrl}/${id}`);
  }

  reportIncident(id: number, type: string) {
    return this.http.post<DriverIncident>(this.assignmentsUrl + '/' + id + '/incidents', { type });
  }

  recentIncidents() {
    return this.http.get<DriverIncident[]>(this.assignmentsUrl + '/incidents');
  }

  getAllAssignments(): Observable<Assignment[]> {
    return this.http.get<Assignment[]>(this.assignmentsUrl);
  }

  getAssignmentsByDriver(driverId: number): Observable<Assignment[]> {
    return this.http.get<Assignment[]>(`${this.assignmentsUrl}/driver/${driverId}`);
  }

  createAssignment(payload: AssignmentRequest, idempotencyKey?: string): Observable<Assignment> {
    const key = idempotencyKey ?? (typeof crypto !== 'undefined' && crypto.randomUUID ? crypto.randomUUID() : undefined);
    const headers = key ? new HttpHeaders({ 'Idempotency-Key': key }) : undefined;
    return this.http.post<Assignment>(this.assignmentsUrl, payload, { headers });
  }

  preview(payload: {originHub: string; destinationHub: string; shipmentIds: number[]; maxStops: number}) {
    return this.http.post<DispatchPreview>(this.routePlansUrl + '/preview', payload);
  }

  dispatch(payload: {driverId: number; vehicleId: number; shipmentIds: number[]; originHub: string; destinationHub: string; notes?: string}) {
    return this.http.post<{id: number; pending: boolean}>(this.routePlansUrl + '/dispatch', payload);
  }

  rescue(planId: number, driverId: number, vehicleId: number) {
    return this.http.post(this.routePlansUrl + '/' + planId + '/rescue', {driverId, vehicleId});
  }

  payment(id: number) {
    return this.http.get<{paymentMode: string; codAmount?: number; paymentStatus?: string; shippingFeeStatus?: string; codStatus?: string}>(this.shipmentsUrl + '/' + id);
  }

  completeAssignment(id: number, received?: number): Observable<Assignment> {
    return this.http.patch<Assignment>(this.assignmentsUrl + '/' + id + '/complete', {}, { params: received == null ? {} : { received } });
  }

  uploadDeliveryProof(
    assignmentId: number,
    file: File,
    recipientName?: string,
    proofType: ProofType = 'PHOTO'
  ): Observable<DeliveryProof> {
    const formData = new FormData();
    formData.append('file', file);
    formData.append('proofType', proofType);
    if (recipientName?.trim()) {
      formData.append('recipientName', recipientName.trim());
    }
    return this.http.post<DeliveryProof>(`${this.assignmentsUrl}/${assignmentId}/pod/upload`, formData);
  }

  sendDeliveryOtp(assignmentId: number): Observable<OtpStatusResponse> {
    return this.http.post<OtpStatusResponse>(
      `${this.assignmentsUrl}/${assignmentId}/pod/send-otp`,
      {}
    );
  }

  verifyDeliveryOtp(assignmentId: number, code: string, recipientName?: string): Observable<OtpStatusResponse> {
    return this.http.post<OtpStatusResponse>(
      `${this.assignmentsUrl}/${assignmentId}/pod/verify-otp`,
      { code, recipientName: recipientName?.trim() || undefined }
    );
  }

  getDeliveryProofs(assignmentId: number): Observable<DeliveryProof[]> {
    return this.http.get<DeliveryProof[]>(`${this.assignmentsUrl}/${assignmentId}/pod`);
  }

  getProofFileUrl(downloadUrl: string): string {
    return downloadUrl.startsWith('http')
      ? downloadUrl
      : `${environment.apiUrl.replace(/\/api$/, '')}${downloadUrl}`;
  }

  getProofFileBlob(downloadUrl: string): Observable<Blob> {
    return this.http.get(this.getProofFileUrl(downloadUrl), { responseType: 'blob' });
  }

  failAssignment(id: number, payload: FailDeliveryRequest): Observable<DeliveryAttempt> {
    return this.http.post<DeliveryAttempt>(`${this.assignmentsUrl}/${id}/fail`, payload);
  }

  getDeliveryAttempts(id: number): Observable<DeliveryAttempt[]> {
    return this.http.get<DeliveryAttempt[]>(`${this.assignmentsUrl}/${id}/attempts`);
  }

  reassignAssignment(id: number, payload: ReassignRequest): Observable<Assignment> {
    return this.http.post<Assignment>(`${this.assignmentsUrl}/${id}/reassign`, payload);
  }

  cancelAssignment(id: number, reason?: string): Observable<Assignment> {
    return this.http.patch<Assignment>(
      `${this.assignmentsUrl}/${id}/cancel`,
      {},
      { params: reason?.trim() ? { reason: reason.trim() } : {} }
    );
  }

  getAvailableVehicles(): Observable<AvailableVehicle[]> {
    return this.http.get<AvailableVehicle[]>(`${this.vehiclesUrl}/available`);
  }

  getShipments() {
    return this.http.get<ShipmentSummary[]>(`${this.shipmentsUrl}/planning`);
  }

  driverAccounts() {
    return this.http.get<import('../../users/models/user.model').UserAccount[]>(environment.apiUrl + '/users',
      {params: {role: 'DRIVER', active: true}});
  }

  getHubs() {
    return this.http.get<DispatchHub[]>(`${this.routePlansUrl}/hubs`);
  }

  saveHub(hub: DispatchHub) {
    return this.http.put<DispatchHub>(`${this.routePlansUrl}/hubs`, hub);
  }

  review(id: number, input: {address: string; retryOn: string | null; inspected: boolean; returnToSender: boolean}) {
    return this.http.post<void>(`${this.shipmentsUrl}/planning/${id}/review`, input);
  }

  savePosition(id: number, address: string, lat: number, lng: number) {
    return this.http.put<void>(`${this.shipmentsUrl}/planning/${id}/position`, {address, lat, lng});
  }

  optimizeRoutePlan(payload: RouteOptimizeRequest): Observable<RoutePlanResponse> {
    return this.http.post<RoutePlanResponse>(`${this.routePlansUrl}/optimize`, payload);
  }

  getRoutePlan(planId: number): Observable<RoutePlanResponse> {
    return this.http.get<RoutePlanResponse>(`${this.routePlansUrl}/${planId}`);
  }

  getShifts(driverId: number): Observable<DriverShift[]> {
    return this.http.get<DriverShift[]>(`${this.driversUrl}/${driverId}/shifts`);
  }

  clockIn(driverId: number): Observable<DriverShift> {
    return this.http.post<DriverShift>(`${this.driversUrl}/${driverId}/shifts/clock-in`, {});
  }

  updateDutyStatus(driverId: number, dutyStatus: 'DRIVING' | 'BREAK' | 'ON_DUTY' | 'OFF_DUTY'): Observable<DriverShift> {
    return this.http.patch<DriverShift>(`${this.driversUrl}/${driverId}/shifts/status`, { dutyStatus });
  }

  clockOut(driverId: number): Observable<DriverShift> {
    return this.http.post<DriverShift>(`${this.driversUrl}/${driverId}/shifts/clock-out`, {});
  }
}
