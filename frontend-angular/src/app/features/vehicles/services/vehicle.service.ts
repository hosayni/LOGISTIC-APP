import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  MaintenanceLog,
  MaintenanceLogRequest,
  Vehicle,
  VehicleRequest,
  VehicleStatus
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

  getMaintenanceLogs(vehicleId: number): Observable<MaintenanceLog[]> {
    return this.http.get<MaintenanceLog[]>(`${this.apiUrl}/${vehicleId}/maintenance`);
  }

  addMaintenanceLog(vehicleId: number, payload: MaintenanceLogRequest): Observable<MaintenanceLog> {
    return this.http.post<MaintenanceLog>(`${this.apiUrl}/${vehicleId}/maintenance`, payload);
  }
}
