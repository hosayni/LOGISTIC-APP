import { CommonModule } from '@angular/common';
import { Component, DestroyRef, ElementRef, inject, OnInit, ViewChild, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import * as L from 'leaflet';
import { environment } from '../../../../../environments/environment';
import { TRACKING_STATUS_LABELS, TrackingStatus } from '../../models/tracking.model';

interface PublicView {
  status: TrackingStatus;
  estimatedDelivery: string | null;
  lastUpdate: string;
  latitude: number | null;
  longitude: number | null;
  events: { status: TrackingStatus; timestamp: string }[];
}

@Component({
  selector: 'app-public-tracking',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './public-tracking.component.html',
  styleUrl: './public-tracking.component.css'
})
export class PublicTrackingComponent implements OnInit {
  @ViewChild('map', { static: true }) mapElement!: ElementRef<HTMLDivElement>;
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  readonly view = signal<PublicView | null>(null);
  readonly error = signal('');
  readonly labels = TRACKING_STATUS_LABELS;
  private map?: L.Map;
  private marker?: L.CircleMarker;

  ngOnInit(): void {
    this.map = L.map(this.mapElement.nativeElement).setView([31.63, -7.99], 5);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors', maxZoom: 19
    }).addTo(this.map);
    this.destroyRef.onDestroy(() => this.map?.remove());
    const token = this.route.snapshot.paramMap.get('token');
    this.http.get<PublicView>(environment.apiUrl + '/tracking/public/' + encodeURIComponent(token ?? ''))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: view => this.render(view),
        error: () => this.error.set('Ce lien de suivi est indisponible ou a expiré.')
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
    else this.marker = L.circleMarker(position, { radius: 10, color: '#fff', fillColor: '#2563eb', fillOpacity: 1, weight: 3 }).addTo(this.map);
    this.map.setView(position, 13);
  }
}
