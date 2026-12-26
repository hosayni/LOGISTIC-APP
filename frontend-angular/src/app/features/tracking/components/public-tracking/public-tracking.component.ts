import { CommonModule } from '@angular/common';
import { Component, DestroyRef, ElementRef, inject, OnInit, ViewChild, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import * as L from 'leaflet';
import { environment } from '../../../../../environments/environment';
import { TrackingIconComponent } from '../tracking-icon/tracking-icon.component';
import { TRACKING_STATUS_LABELS, TrackingStatus } from '../../models/tracking.model';

interface PublicView {
  status: TrackingStatus;
  estimatedDelivery: string | null;
  estimatedArrival: string | null;
  etaSource: string | null;
  delayed: boolean;
  lastUpdate: string;
  latitude: number | null;
  longitude: number | null;
  events: { status: TrackingStatus; timestamp: string }[];
}

@Component({
  selector: 'app-public-tracking',
  standalone: true,
  imports: [CommonModule, TrackingIconComponent],
  templateUrl: './public-tracking.component.html',
  styleUrls: ['./public-tracking.component.css', './public-tracking-responsive.css']
})
export class PublicTrackingComponent implements OnInit {
  @ViewChild('map', { static: true }) mapElement!: ElementRef<HTMLDivElement>;
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  readonly view = signal<PublicView | null>(null);
  readonly error = signal('');
  readonly connected = signal(false);
  private source?: EventSource;
  readonly labels = TRACKING_STATUS_LABELS;
  private map?: L.Map;
  private marker?: L.Marker;

  ngOnInit(): void {
    this.map = L.map(this.mapElement.nativeElement).setView([31.63, -7.99], 5);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors', maxZoom: 19
    }).addTo(this.map);
    this.destroyRef.onDestroy(() => { this.source?.close(); this.map?.remove(); });
    const token = this.route.snapshot.paramMap.get('token');
    this.http.get<PublicView>(environment.apiUrl + '/tracking/public/' + encodeURIComponent(token ?? ''))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: view => { this.render(view); this.connect(token ?? ''); },
        error: () => this.error.set('Ce lien de suivi est indisponible ou a expiré.')
      });
  }

  private connect(token: string): void {
    this.source = new EventSource(environment.apiUrl + '/tracking/public/' + encodeURIComponent(token) + '/stream');
    this.source.onopen = () => this.connected.set(true);
    this.source.onerror = () => { this.connected.set(false); this.marker?.remove(); this.marker = undefined; };
    this.source.addEventListener('tracking', event => {
      this.render(JSON.parse((event as MessageEvent).data) as PublicView);
    });
  }

  private render(view: PublicView): void {
    this.view.set(view);
    requestAnimationFrame(() => this.map?.invalidateSize());
    if (!this.map) return;
    if (view.latitude === null || view.longitude === null) {
      this.marker?.remove();
      this.marker = undefined;
      return;
    }
    const position: L.LatLngExpression = [view.latitude, view.longitude];
    if (this.marker) this.marker.setLatLng(position);
    else this.marker = L.marker(position, { icon: L.divIcon({ className: '', html: '<span style="display:grid;place-items:center;width:40px;height:40px;border:3px solid white;border-radius:12px;background:#385623;box-shadow:0 3px 10px #243d3066"><svg width="23" height="23" viewBox="0 0 24 24" fill="none" stroke="white" stroke-width="1.8" stroke-linejoin="round"><path d="M2 5h12v12H2zM14 9h4l4 4v4h-8M17 9v5h5"/><circle cx="6" cy="18" r="2" fill="white"/><circle cx="18" cy="18" r="2" fill="white"/></svg></span>', iconSize: [40, 40], iconAnchor: [20, 20] }) }).addTo(this.map);
    this.map.setView(position, 13);
  }
}
