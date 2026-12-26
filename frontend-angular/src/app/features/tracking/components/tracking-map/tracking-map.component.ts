import { AfterViewInit, Component, ElementRef, Input, OnChanges, OnDestroy, ViewChild } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import * as L from 'leaflet';
import { GpsPosition } from '../../models/tracking.model';
import { TrackingIconComponent } from '../tracking-icon/tracking-icon.component';

@Component({
  selector: 'app-tracking-map',
  standalone: true,
  imports: [DatePipe, DecimalPipe, TrackingIconComponent],
  template: `<section class="rounded-2xl border border-[#e1e8e1] bg-white p-4 shadow-sm space-y-3">
    <div class="flex flex-wrap justify-between items-start gap-3">
      <div><h2 class="flex items-center gap-2 text-base font-bold text-slate-900"><span class="rounded-lg bg-emsi-soft p-2 text-emsi"><app-tracking-icon name="pin" /></span> Position du véhicule</h2>
      @if (recordedAt) { <p class="text-sm text-slate-500">Dernier point GPS · {{ recordedAt | date:'dd/MM/yyyy HH:mm:ss' }}</p> }
      @else { <p class="text-sm text-slate-500">Position GPS indisponible.</p> }</div>
      @if (latitude != null && longitude != null) { <button type="button" (click)="center()" class="inline-flex items-center gap-2 rounded-lg border border-slate-200 px-3 py-2 text-sm"><app-tracking-icon name="target" /> Recentrer</button> }
    </div>
    @if (latitude != null && longitude != null) {
      <div class="flex flex-wrap gap-3 text-sm"><span class="rounded-lg bg-slate-50 px-3 py-2">{{ latitude | number:'1.4-4' }}, {{ longitude | number:'1.4-4' }}</span>@if (speed != null) { <span class="rounded-lg bg-emsi-soft px-3 py-2 font-semibold text-emsi">{{ speed | number:'1.0-0' }} km/h</span> }</div>
    }
    <div #map class="h-[clamp(20rem,50vh,35rem)] rounded-xl" style="z-index:0" aria-label="Carte de suivi du véhicule"></div>
  </section>`
})
export class TrackingMapComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() latitude: number | null | undefined;
  @Input() longitude: number | null | undefined;
  @Input() speed: number | null | undefined;
  @Input() recordedAt: string | null | undefined;
  @Input() history: GpsPosition[] = [];
  @ViewChild('map') element!: ElementRef<HTMLDivElement>;
  private map?: L.Map;
  private marker?: L.CircleMarker;
  private trail?: L.Polyline;
  private observer?: ResizeObserver;

  ngAfterViewInit(): void {
    this.map = L.map(this.element.nativeElement).setView([31.63, -7.99], 5);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors', maxZoom: 19
    }).addTo(this.map);
    this.trail = L.polyline([], { color: '#365a29', weight: 4 }).addTo(this.map);
    this.observer = new ResizeObserver(() => this.map?.invalidateSize());
    this.observer.observe(this.element.nativeElement);
    this.render();
  }
  ngOnChanges(): void { this.render(); }
  ngOnDestroy(): void { this.observer?.disconnect(); this.map?.remove(); }

  center(): void {
    if (this.latitude != null && this.longitude != null) this.map?.setView([this.latitude, this.longitude], 13);
  }

  private render(): void {
    if (!this.map) return;
    this.trail?.setLatLngs(this.history.map(point => [point.latitude, point.longitude]));
    if (this.latitude == null || this.longitude == null) {
      this.marker?.remove();
      this.marker = undefined;
      return;
    }
    const point: L.LatLngExpression = [this.latitude, this.longitude];
    if (this.marker) this.marker.setLatLng(point);
    else {
      this.marker = L.circleMarker(point, { radius: 10, color: 'white', fillColor: '#365a29', fillOpacity: 1, weight: 3 }).addTo(this.map);
      this.center();
    }
  }
}
