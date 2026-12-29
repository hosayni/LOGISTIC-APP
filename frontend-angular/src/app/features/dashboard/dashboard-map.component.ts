import { AfterViewInit, Component, ElementRef, Input, OnChanges, OnDestroy, ViewChild } from '@angular/core';
import * as L from 'leaflet';
import { ShipmentTrackingSummary } from '../tracking/models/tracking.model';

@Component({
  selector: 'app-dashboard-map',
  standalone: true,
  template: '<div #map class="dashboard-operation-map" aria-label="Carte des positions GPS confirmées"></div>',
  styles: ['.dashboard-operation-map { height: 215px; width: 100%; border-radius: 8px; z-index: 0; }']
})
export class DashboardMapComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() positions: ShipmentTrackingSummary[] = [];
  @ViewChild('map') element!: ElementRef<HTMLDivElement>;
  private map?: L.Map;
  private markers?: L.LayerGroup;
  private resize?: ResizeObserver;

  ngAfterViewInit(): void {
    this.map = L.map(this.element.nativeElement, { scrollWheelZoom: false }).setView([31.63, -7.99], 5);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { attribution: '&copy; OpenStreetMap contributors', maxZoom: 19 }).addTo(this.map);
    this.markers = L.layerGroup().addTo(this.map);
    this.resize = new ResizeObserver(() => this.map?.invalidateSize());
    this.resize.observe(this.element.nativeElement);
    this.render();
  }

  ngOnChanges(): void { this.render(); }
  ngOnDestroy(): void { this.resize?.disconnect(); this.map?.remove(); }

  private render(): void {
    if (!this.map || !this.markers) return;
    this.markers.clearLayers();
    const points: L.LatLngTuple[] = [];
    for (const item of this.positions) {
      if (item.latitude == null || item.longitude == null) continue;
      const point: L.LatLngTuple = [item.latitude, item.longitude];
      points.push(point);
      const label = document.createElement('span');
      label.textContent = item.trackingCode + (item.vehicleId ? ` | Véhicule ${item.vehicleId}` : '');
      L.circleMarker(point, { radius: 7, color: '#fff', weight: 2, fillColor: item.delayed ? '#c97722' : '#3268df', fillOpacity: 1 }).bindTooltip(label).addTo(this.markers);
    }
    if (points.length) this.map.fitBounds(L.latLngBounds(points), { maxZoom: 12, padding: [20, 20] });
  }
}
