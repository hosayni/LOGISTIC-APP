import { CommonModule } from '@angular/common';
import { Component, DestroyRef, EventEmitter, Input, OnChanges, Output, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, switchMap } from 'rxjs';
import { AuthService } from '../../../../core/services/auth.service';
import { DriverService } from '../../../drivers/services/driver.service';
import { GeofenceZone, ShipmentTrackingSummary, TelemetryRequest } from '../../models/tracking.model';
import { TrackingService } from '../../services/tracking.service';

@Component({
  selector: 'app-tracking-operations',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './tracking-operations.component.html'
})
export class TrackingOperationsComponent implements OnChanges {
  @Input({ required: true }) shipment!: ShipmentTrackingSummary;
  @Output() updated = new EventEmitter<void>();
  readonly auth = inject(AuthService);
  private readonly tracking = inject(TrackingService);
  private readonly drivers = inject(DriverService);
  private readonly destroyRef = inject(DestroyRef);
  readonly message = signal('');
  readonly error = signal('');
  readonly sharing = signal(false);
  readonly simulating = signal(false);
  readonly sending = signal(false);
  readonly zones = signal<GeofenceZone[]>([]);
  readonly assignedVehicle = signal<number | null>(null);
  readonly secureGps = window.isSecureContext && !!navigator.geolocation;
  vehicleId = 1;
  demoConfirmed = false;
  zoneName = '';
  kind: 'WAREHOUSE' | 'DESTINATION' = 'WAREHOUSE';
  latitude = 33.5731;
  longitude = -7.5898;
  radiusMeters = 100;
  private watchId?: number;
  private simulation?: ReturnType<typeof setInterval>;
  private previousShipment?: number;
  private lastSent = 0;

  constructor() {
    this.destroyRef.onDestroy(() => this.stop());
  }

  ngOnChanges(): void {
    if (this.previousShipment !== this.shipment.shipmentId) {
      this.stop();
      this.previousShipment = this.shipment.shipmentId;
      this.demoConfirmed = false;
      this.assignedVehicle.set(null);
      this.message.set('');
      this.error.set('');
      this.zones.set([]);
      this.zoneName = '';
      this.latitude = this.shipment.latitude ?? 33.5731;
      this.longitude = this.shipment.longitude ?? -7.5898;
      this.loadAccess();
    }
    if (this.terminal) this.stop();
  }

  get terminal(): boolean {
    return ['DELIVERED', 'CANCELLED'].includes(this.shipment.currentStatus);
  }

  private loadAccess(): void {
    const id = this.shipment.shipmentId;
    if (this.auth.hasRole(['ADMIN'])) {
      this.tracking.getGeofences().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: zones => {
          if (this.shipment.shipmentId === id) this.zones.set(zones.filter(z => !z.shipmentId || z.shipmentId === id));
        },
        error: () => this.error.set('Impossible de charger les géofences.')
      });
      return;
    }
    const email = this.auth.currentUser()?.email;
    if (!email || !this.auth.hasRole(['DRIVER'])) return;
    this.drivers.getDriverByEmail(email).pipe(
      switchMap(driver => this.drivers.getAssignmentsByDriver(driver.id)),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: assignments => {
        if (this.shipment.shipmentId !== id) return;
        const assignment = assignments.find(a => a.shipmentId === id && a.status === 'ACTIVE');
        this.assignedVehicle.set(assignment?.vehicleId ?? null);
        if (!assignment) this.error.set('Aucune affectation active pour cette expédition.');
      },
      error: () => this.error.set('Impossible de vérifier votre affectation chauffeur.')
    });
  }

  startGps(): void {
    const vehicleId = this.assignedVehicle();
    if (!vehicleId || !this.secureGps || this.terminal || this.sharing()) return;
    this.error.set('');
    this.sharing.set(true);
    this.lastSent = 0;
    this.watchId = navigator.geolocation.watchPosition(position => {
      if (!this.sharing() || Date.now() - this.lastSent < 5000) return;
      this.lastSent = Date.now();
      this.send(vehicleId, position.coords.latitude, position.coords.longitude,
        Math.max(0, (position.coords.speed ?? 0) * 3.6), new Date(position.timestamp).toISOString());
    }, error => {
      this.stop();
      this.error.set(error.code === 1 ? 'Autorisation GPS refusée.' : 'Position GPS indisponible.');
    }, { enableHighAccuracy: true, maximumAge: 0, timeout: 15000 });
  }

  startSimulation(): void {
    if (!this.auth.hasRole(['ADMIN']) || !this.demoConfirmed || this.terminal || this.simulating()
        || !Number.isInteger(this.vehicleId) || this.vehicleId < 1) return;
    this.error.set('');
    this.simulating.set(true);
    const zone = this.zones().find(z => z.kind === 'WAREHOUSE') ?? this.zones()[0];
    const lat = zone?.latitude ?? this.latitude;
    const lng = zone?.longitude ?? this.longitude;
    const outside = Math.min(0.5, ((zone?.radiusMeters ?? this.radiusMeters) * 2 + 20) / 111000);
    const points = [outside, outside * 1.1, 0, 0.00001, outside, outside * 1.1];
    let index = 0;
    const tick = () => {
      if (this.sending()) return;
      if (index === points.length) { this.stop(); this.message.set('Simulation terminée.'); return; }
      this.send(this.vehicleId, lat + points[index++], lng, 35, new Date(Date.now() - 1000).toISOString());
    };
    tick();
    this.simulation = setInterval(tick, 4000);
  }

  stop(): void {
    if (this.watchId !== undefined) navigator.geolocation?.clearWatch(this.watchId);
    this.watchId = undefined;
    if (this.simulation !== undefined) clearInterval(this.simulation);
    this.simulation = undefined;
    this.sharing.set(false);
    this.simulating.set(false);
  }

  private send(vehicleId: number, lat: number, lng: number, speedKmh: number, recordedAt: string): void {
    if (this.sending() || this.terminal) return;
    const payload: TelemetryRequest = { vehicleId, shipmentId: this.shipment.shipmentId,
      lat, lng, speedKmh: Math.min(250, speedKmh), recordedAt };
    this.sending.set(true);
    this.tracking.sendTelemetry(payload).pipe(takeUntilDestroyed(this.destroyRef),
      finalize(() => this.sending.set(false))).subscribe({
      next: () => { this.message.set('Position GPS acceptée.'); this.updated.emit(); },
      error: error => {
        this.stop();
        this.error.set(error.status === 403 ? 'Affectation ou autorisation refusée.' : 'Transmission GPS impossible.');
      }
    });
  }

  createZone(): void {
    const id = this.shipment.shipmentId;
    if (!this.zoneName.trim() || !Number.isFinite(this.latitude) || !Number.isFinite(this.longitude)
        || Math.abs(this.latitude) > 90 || Math.abs(this.longitude) > 180
        || this.radiusMeters < 10 || this.radiusMeters > 100000) {
      this.error.set('Vérifiez le nom, les coordonnées et le rayon (10 à 100 000 m).');
      return;
    }
    this.error.set('');
    this.tracking.createGeofence({name: this.zoneName.trim(), kind: this.kind, shipmentId: id,
      latitude: this.latitude, longitude: this.longitude, radiusMeters: this.radiusMeters})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: zone => {
          if (this.shipment.shipmentId !== id) return;
          this.zones.update(zones => [...zones, zone]);
          this.zoneName = '';
          this.message.set('Géofence créée.');
        },
        error: () => this.error.set('Impossible de créer la géofence.')
      });
  }
}
