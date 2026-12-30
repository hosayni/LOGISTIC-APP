import { ChangeDetectorRef, Component, ElementRef, inject, OnDestroy, OnInit, signal, ViewChild } from '@angular/core';
import { preferredDepot } from './drivers/models/depot-preference';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { AuthService } from '../core/services/auth.service';
import { DriverService } from './drivers/services/driver.service';
import { environment } from '../../environments/environment';

interface ParcelEvent {
  eventId: string;
  parcelId: number;
  operation: string;
  hub: string;
  scannedAt: string;
}

@Component({
  standalone: true,
  imports: [FormsModule],
  templateUrl: './scan.component.html'
})
export class ScanComponent implements OnInit, OnDestroy {
  @ViewChild('field') field!: ElementRef<HTMLInputElement>;
  @ViewChild('video') video!: ElementRef<HTMLVideoElement>;
  private http = inject(HttpClient);
  private auth = inject(AuthService);
  private driverService = inject(DriverService);
  private cdr = inject(ChangeDetectorRef);
  private url = environment.apiUrl + '/shipments/scans';
  readonly driver = this.auth.userRole() === 'DRIVER';
  readonly isSecureContext = typeof window !== 'undefined' ? window.isSecureContext : true;
  private params = inject(ActivatedRoute).snapshot.queryParamMap;
  operation = this.driver ? 'DELIVERY_SCAN' : this.params.get('operation') || 'RECEIVE';
  hub = this.params.get('hub') || '';
  route = Number(this.params.get('route')) || undefined;
  private shipmentParam = Number(this.params.get('shipment')) || undefined;

  ngOnInit(): void {
    if (this.shipmentParam && !this.code.trim()) {
      this.prefillParcelCode(this.shipmentParam);
    }
    if (this.driver && (!this.hub || !this.route || !this.code.trim())) {
      const email = this.auth.currentUser()?.email;
      if (!email) return;
      this.driverService.getDriverByEmail(email).pipe(catchError(() => of(null))).subscribe(profile => {
        if (!profile) return;
        this.driverService.getAssignmentsByDriver(profile.id).pipe(catchError(() => of([]))).subscribe(list => {
          const active = list.find(m => m.status === 'ACTIVE');
          if (!active) return;
          if (!this.hub && active.originHub) this.hub = active.originHub;
          if (!this.route && active.routePlanId) this.route = active.routePlanId;
          if (!this.code.trim() && active.shipmentId) this.prefillParcelCode(active.shipmentId);
          this.cdr.markForCheck();
        });
      });
    }
  }

  private prefillParcelCode(shipmentId: number): void {
    if (this.code.trim()) return;
    this.http.get<{ parcels?: { id: number }[] }>(environment.apiUrl + '/shipments/' + shipmentId)
      .pipe(catchError(() => of(null)))
      .subscribe(shipment => {
        if (!this.code.trim() && shipment?.parcels?.length) {
          this.code = 'PCL-' + shipment.parcels[0].id;
          this.cdr.markForCheck();
        }
      });
  }
  private pending?: {key: string; id: string};
  code = this.params.get('code') || '';
  busy = false;
  camera?: MediaStream;
  message = signal('');
  error = signal(false);
  events = signal<ParcelEvent[]>([]);

  readonly hubs = signal<{code: string; label: string}[]>([]);

  constructor() {
    if (!this.driver) {
      this.http.get<{code: string; label: string}[]>(environment.apiUrl + '/route-plans/hubs')
        .subscribe({
          next: hubs => {
            this.hubs.set(hubs);
            if (!this.hub && this.operation === 'RECEIVE') {
              this.hub = preferredDepot(this.auth.currentUser()?.userId, hubs);
            }
          },
          error: () => this.message.set('Liste des dépôts indisponible. Saisissez le code du dépôt.')
        });
    }
  }

  private currentCode(): string {
    const domValue = this.field?.nativeElement?.value ?? '';
    const raw = (this.code || domValue).trim();
    if (raw && this.code !== raw) {
      this.code = raw;
    }
    return raw;
  }

  submit() {
    const needsRoute = this.operation !== 'RECEIVE';
    const normalizedCode = this.currentCode().toUpperCase();
    if (this.busy || !normalizedCode || !this.hub.trim() || (needsRoute && !this.route)) {
      this.error.set(true);
      this.message.set('Completez les champs avant le scan.');
      return;
    }
    const key = JSON.stringify([normalizedCode, this.operation, this.hub.trim(), this.route]);
    if (this.pending?.key !== key) {
      const bytes = crypto.getRandomValues(new Uint8Array(16));
      bytes[6] = (bytes[6] & 15) | 64;
      bytes[8] = (bytes[8] & 63) | 128;
      const hex = Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
      this.pending = {key, id: [hex.slice(0,8), hex.slice(8,12), hex.slice(12,16), hex.slice(16,20), hex.slice(20)].join('-')};
    }
    const eventId = this.pending.id;
    this.busy = true;
    this.http.post<ParcelEvent>(this.url, {eventId, parcelCode: normalizedCode,
      operation: this.operation, hub: this.hub.trim(), routePlanId: needsRoute ? this.route : null})
      .subscribe({
        next: row => {
          this.pending = undefined;
          this.error.set(false);
          this.message.set('PCL-' + row.parcelId + ' valide');
          this.events.update(rows => [row, ...rows].slice(0,20));
          this.reset();
        },
        error: e => {
          this.error.set(true);
          this.message.set(e.error?.message ?? 'Scan refuse ou serveur indisponible');
          this.busy = false;
        }
      });
  }

  reset() {
    this.busy = false;
    this.code = '';
    this.field.nativeElement.focus();
  }

  history() {
    const raw = this.currentCode();
    if (!raw) {
      this.error.set(true);
      this.message.set('Saisissez le code du colis (ex. PCL-123 ou SL-XXXXXXXX).');
      return;
    }
    const parcelMatch = /^(?:SLP:1:)?(?:PCL-)?([1-9][0-9]*)$/i.exec(raw);
    if (parcelMatch) {
      const id = parcelMatch[1];
      this.http.get<ParcelEvent[]>(this.url + '/' + id).subscribe({
        next: rows => {
          this.events.set(rows);
          this.error.set(false);
          this.message.set(rows.length + ' scan(s)');
        },
        error: () => { this.error.set(true); this.message.set('Historique indisponible'); }
      });
      return;
    }
    const trackingMatch = /^SL-[A-Z0-9-]+$/i.exec(raw);
    if (trackingMatch) {
      const trackingCode = raw.toUpperCase();
      this.http.get<{ parcels?: { id: number }[] }>(
        environment.apiUrl + '/shipments/tracking/' + encodeURIComponent(trackingCode)
      ).subscribe({
        next: shipment => {
          const parcelIds = (shipment.parcels ?? []).map(p => p.id).filter(Boolean);
          if (parcelIds.length === 0) {
            this.events.set([]);
            this.error.set(false);
            this.message.set('0 scan(s) pour ' + trackingCode);
            return;
          }
          forkJoin(
            parcelIds.map(id =>
              this.http.get<ParcelEvent[]>(this.url + '/' + id).pipe(catchError(() => of([])))
            )
          ).subscribe(lists => {
            const merged = lists.flat().sort((a, b) => b.scannedAt.localeCompare(a.scannedAt));
            this.events.set(merged);
            this.error.set(false);
            this.message.set(merged.length + ' scan(s) pour ' + trackingCode);
          });
        },
        error: e => {
          this.error.set(true);
          this.message.set(e?.status === 404 ? 'Expédition introuvable : ' + trackingCode : 'Historique indisponible');
        }
      });
      return;
    }
    this.error.set(true);
    this.message.set('Format invalide : utilisez PCL-123, un ID numérique ou un code SL-...');
  }

  async toggleCamera() {
    if (this.camera) return this.stop();
    try {
      const Detector = (window as any).BarcodeDetector;
      const reader = new Detector({formats: ['qr_code','code_128']});
      this.camera = await navigator.mediaDevices.getUserMedia({video:{facingMode:'environment'}});
      const video = this.video.nativeElement;
      video.srcObject = this.camera;
      await video.play();
      while (this.camera) {
        const [hit] = await reader.detect(video);
        if (hit && this.camera) {
          this.code = hit.rawValue;
          this.stop();
          this.submit();
          return;
        }
        await new Promise(resolve => setTimeout(resolve,250));
      }
    } catch {
      this.stop();
      this.error.set(true);
      this.message.set('Camera indisponible. Utilisez une douchette ou saisissez le code.');
    }
  }

  stop() {
    this.camera?.getTracks().forEach(track => track.stop());
    this.camera = undefined;
  }
  ngOnDestroy() { this.stop(); }
}
