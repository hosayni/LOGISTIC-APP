import { AfterViewInit, Component, ElementRef, Input, OnChanges, OnDestroy, ViewChild } from '@angular/core';
import * as L from 'leaflet';

@Component({
  selector: 'app-tracking-map',
  standalone: true,
  template: `<section class="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
    <h2 class="mb-3 text-lg font-bold text-slate-900">Position du véhicule</h2>
    @if (latitude == null || longitude == null) { <p class="mb-2 text-sm text-slate-500">Position GPS indisponible.</p> }
    <div #map class="h-80 rounded-xl" aria-label="Carte de suivi du véhicule"></div>
  </section>`
})
export class TrackingMapComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() latitude: number | null | undefined;
  @Input() longitude: number | null | undefined;
  @ViewChild('map') element!: ElementRef<HTMLDivElement>;
  private map?: L.Map;
  private marker?: L.CircleMarker;

  ngAfterViewInit(): void {
    this.map = L.map(this.element.nativeElement).setView([31.63, -7.99], 5);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors', maxZoom: 19
    }).addTo(this.map);
    this.render();
  }
  ngOnChanges(): void { this.render(); }
  ngOnDestroy(): void { this.map?.remove(); }

  private render(): void {
    if (!this.map) return;
    if (this.latitude == null || this.longitude == null) {
      this.marker?.remove();
      this.marker = undefined;
      return;
    }
    const point: L.LatLngExpression = [this.latitude, this.longitude];
    if (this.marker) this.marker.setLatLng(point);
    else this.marker = L.circleMarker(point, { radius: 10, color: 'white', fillColor: '#2563eb', fillOpacity: 1, weight: 3 }).addTo(this.map);
    this.map.setView(point, 13);
  }
}
