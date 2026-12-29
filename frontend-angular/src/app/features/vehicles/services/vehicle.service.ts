import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  ComplianceStatus,
  FuelLog,
  FuelLogRequest,
  InspectionDefect,
  InspectionReport,
  InspectionReportRequest,
  MaintenanceLog,
  MaintenanceLogRequest,
  Vehicle,
  VehicleDocument,
  VehicleDocumentType,
  VehicleRequest,
  VehicleStatus,
  VehicleTco
} from '../models/vehicle.model';

@Injectable({
  providedIn: 'root'
})
export class VehicleService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiUrl}/vehicles`;

  getAll(): Observable<Vehicle[]> {
    return this.http.get<Vehicle[]>(this.apiUrl);
  }

  getById(id: number): Observable<Vehicle> {
    return this.http.get<Vehicle>(`${this.apiUrl}/${id}`);
  }

  getAvailable(minWeight?: number | null, minVolume?: number | null): Observable<Vehicle[]> {
    let params = new HttpParams();
    if (minWeight !== null && minWeight !== undefined) {
      params = params.set('minWeight', String(minWeight));
    }
    if (minVolume !== null && minVolume !== undefined) {
      params = params.set('minVolume', String(minVolume));
    }
    return this.http.get<Vehicle[]>(`${this.apiUrl}/available`, { params });
  }

  create(payload: VehicleRequest): Observable<Vehicle> {
    return this.http.post<Vehicle>(this.apiUrl, payload);
  }

  update(id: number, payload: VehicleRequest): Observable<Vehicle> {
    return this.http.put<Vehicle>(`${this.apiUrl}/${id}`, payload);
  }

  updateStatus(id: number, status: VehicleStatus): Observable<Vehicle> {
    return this.http.patch<Vehicle>(`${this.apiUrl}/${id}/status`, { status });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  getMaintenanceLogs(vehicleId: number): Observable<MaintenanceLog[]> {
    return this.http.get<MaintenanceLog[]>(`${this.apiUrl}/${vehicleId}/maintenance`);
  }

  addMaintenanceLog(vehicleId: number, payload: MaintenanceLogRequest): Observable<MaintenanceLog> {
    return this.http.post<MaintenanceLog>(`${this.apiUrl}/${vehicleId}/maintenance`, payload);
  }

  getDocuments(vehicleId: number): Observable<VehicleDocument[]> {
    return this.http.get<VehicleDocument[]>(`${this.apiUrl}/${vehicleId}/documents`);
  }

  getComplianceStatus(vehicleId: number): Observable<ComplianceStatus> {
    return this.http.get<ComplianceStatus>(`${this.apiUrl}/${vehicleId}/compliance-status`);
  }

  uploadDocument(
    vehicleId: number,
    docType: VehicleDocumentType,
    referenceNumber: string,
    issueDate: string,
    expiryDate: string,
    file: File
  ): Observable<VehicleDocument> {
    const formData = new FormData();
    formData.append('docType', docType);
    formData.append('referenceNumber', referenceNumber);
    formData.append('issueDate', issueDate);
    formData.append('expiryDate', expiryDate);
    formData.append('file', file);
    return this.http.post<VehicleDocument>(`${this.apiUrl}/${vehicleId}/documents`, formData);
  }

  downloadDocument(vehicleId: number, documentId: number): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.apiUrl}/${vehicleId}/documents/${documentId}/download`, {
      observe: 'response',
      responseType: 'blob'
    });
  }

  getInspections(vehicleId: number): Observable<InspectionReport[]> {
    return this.http.get<InspectionReport[]>(`${this.apiUrl}/${vehicleId}/inspections`);
  }

  submitInspection(vehicleId: number, payload: InspectionReportRequest): Observable<InspectionReport> {
    return this.http.post<InspectionReport>(`${this.apiUrl}/${vehicleId}/inspections`, payload);
  }

  resolveDefect(vehicleId: number, defectId: number): Observable<InspectionDefect> {
    return this.http.patch<InspectionDefect>(
      `${this.apiUrl}/${vehicleId}/defects/${defectId}/resolve`,
      {}
    );
  }

  getFuelLogs(vehicleId: number): Observable<FuelLog[]> {
    return this.http.get<FuelLog[]>(`${this.apiUrl}/${vehicleId}/fuel-logs`);
  }

  addFuelLog(vehicleId: number, payload: FuelLogRequest): Observable<FuelLog> {
    return this.http.post<FuelLog>(`${this.apiUrl}/${vehicleId}/fuel-logs`, payload);
  }

  getTco(vehicleId: number, from?: string, to?: string): Observable<VehicleTco> {
    let params = new HttpParams();
    if (from) {
      params = params.set('from', from);
    }
    if (to) {
      params = params.set('to', to);
    }
    return this.http.get<VehicleTco>(`${this.apiUrl}/${vehicleId}/tco`, { params });
  }
}
