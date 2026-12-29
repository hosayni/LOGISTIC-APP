import { Component, ElementRef, inject, OnDestroy, signal, ViewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../core/services/auth.service';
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
export class ScanComponent implements OnDestroy {
  @ViewChild('field') field!: ElementRef<HTMLInputElement>;
  @ViewChild('video') video!: ElementRef<HTMLVideoElement>;
  private http = inject(HttpClient);
  private url = environment.apiUrl + '/shipments/scans';
  readonly driver = inject(AuthService).userRole() === 'DRIVER';
  private params = inject(ActivatedRoute).snapshot.queryParamMap;
  operation = this.driver ? 'DELIVERY_SCAN' : this.params.get('operation') || 'RECEIVE';
  hub = this.params.get('hub') || '';
  route = Number(this.params.get('route')) || undefined;
  code = '';
  busy = false;
  camera?: MediaStream;
  message = signal('');
  error = signal(false);
  events = signal<ParcelEvent[]>([]);

  submit() {
    const needsRoute = this.operation !== 'RECEIVE' && this.operation !== 'HUB_RECEIVE';
    if (this.busy || !this.code.trim() || !this.hub.trim() || (needsRoute && !this.route)) {
      this.error.set(true);
      this.message.set('Completez les champs avant le scan.');
      return;
    }
    const eventId = typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID()
      : `${Date.now()}-${Math.random().toString(16).slice(2)}-${Math.random().toString(16).slice(2)}`;
    this.busy = true;
    this.http.post<ParcelEvent>(this.url, {eventId, parcelCode: this.code.trim(),
      operation: this.operation, hub: this.hub.trim(), routePlanId: needsRoute ? this.route : null})
      .subscribe({
        next: row => {
          this.error.set(false);
          this.message.set('PCL-' + row.parcelId + ' valide');
          this.events.update(rows => [row, ...rows].slice(0,20));
          this.reset();
        },
        error: e => {
          this.error.set(true);
          this.message.set(e.error?.message ?? 'Scan refuse ou serveur indisponible');
          this.reset();
        }
      });
  }

  reset() {
    this.busy = false;
    this.code = '';
    this.field.nativeElement.focus();
  }

  history() {
    const id = this.code.trim().replace(/^(SLP:1:)?PCL-/, '');
    if (!/^[0-9]+$/.test(id)) {
      this.error.set(true);
      this.message.set('Saisissez le code du colis.');
      return;
    }
    this.http.get<ParcelEvent[]>(this.url + '/' + id).subscribe({
      next: rows => {
        this.events.set(rows);
        this.error.set(false);
        this.message.set(rows.length + ' scan(s)');
      },
      error: () => { this.error.set(true); this.message.set('Historique indisponible'); }
    });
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
