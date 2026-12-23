import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, map, of } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  Assignment,
  AssignmentRequest,
  AvailableVehicle,
  Driver,
  DriverRequest,
  DriverStatus,
  ShipmentSummary
} from '../models/driver.model';

interface PageResponse<T> {
  content?: T[];
}

@Injectable({
  providedIn: 'root'
})
export class DriverService {
  private readonly http = inject(HttpClient);
  private readonly driversUrl = `${environment.apiUrl}/drivers`;
  private readonly assignmentsUrl = `${environment.apiUrl}/assignments`;
  private readonly vehiclesUrl = `${environment.apiUrl}/vehicles`;
  private readonly shipmentsUrl = `${environment.apiUrl}/shipments`;

  getAllDrivers(): Observable<Driver[]> {
    return this.http.get<Driver[]>(this.driversUrl);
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

  getAllAssignments(): Observable<Assignment[]> {
    return this.http.get<Assignment[]>(this.assignmentsUrl);
  }

  getAssignmentsByDriver(driverId: number): Observable<Assignment[]> {
    return this.http.get<Assignment[]>(`${this.assignmentsUrl}/driver/${driverId}`);
  }

  createAssignment(payload: AssignmentRequest): Observable<Assignment> {
    return this.http.post<Assignment>(this.assignmentsUrl, payload);
  }

  completeAssignment(id: number): Observable<Assignment> {
    return this.http.patch<Assignment>(`${this.assignmentsUrl}/${id}/complete`, {});
  }

  getAvailableVehicles(): Observable<AvailableVehicle[]> {
    return this.http.get<AvailableVehicle[]>(`${this.vehiclesUrl}/available`).pipe(
      catchError(() => of([]))
    );
  }

  getShipments(): Observable<ShipmentSummary[]> {
    return this.http.get<PageResponse<ShipmentSummary> | ShipmentSummary[]>(this.shipmentsUrl).pipe(
      map((res) => (Array.isArray(res) ? res : (res?.content ?? []))),
      catchError(() => of([]))
    );
  }
}
