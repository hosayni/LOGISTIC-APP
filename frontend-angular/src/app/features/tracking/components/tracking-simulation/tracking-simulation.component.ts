import { AfterViewInit, Component, ElementRef, OnDestroy, ViewChild, computed, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import * as L from 'leaflet';
import { distanceKm, MOROCCO_DEMO_ROUTE, routePosition } from './simulation-route';

@Component({
  selector: 'app-tracking-simulation',
  standalone: true,
  imports: [DecimalPipe],
  templateUrl: './tracking-simulation.component.html'
})
export class TrackingSimulationComponent implements AfterViewInit, OnDestroy {
  @ViewChild('map') element!: ElementRef<HTMLDivElement>;
  readonly route = MOROCCO_DEMO_ROUTE;
  readonly total = this.route.slice(1).reduce((sum, point, i) => sum + distanceKm(this.route[i], point), 0);
  readonly distance = signal(0);
  readonly remaining = computed(() => Math.max(0, this.total - this.distance()));
  readonly running = signal(false);
  readonly speed = computed(() => this.running() ? 75 : 0);
  readonly minutes = computed(() => this.remaining() / 75 * 60);
  private map?: L.Map;
  private vehicle?: L.Marker;
  private completed?: L.Polyline;
  private upcoming?: L.Polyline;
  private timer?: ReturnType<typeof setInterval>;

  ngAfterViewInit(): void {
    this.map = L.map(this.element.nativeElement);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; OpenStreetMap contributors', maxZoom: 19
    }).addTo(this.map);
    this.map.fitBounds(L.latLngBounds(this.route), { padding: [24, 24] });
    this.upcoming = L.polyline(this.route, { color: '#64748b', dashArray: '7 8', weight: 4 }).addTo(this.map);
    this.completed = L.polyline([], { color: '#365a29', weight: 5 }).addTo(this.map);
    this.vehicle = L.marker(this.route[0], {
      icon: L.divIcon({ className: '', html: '<span style="display:grid;place-items:center;width:34px;height:34px;border-radius:50%;background:#365a29;border:2px solid white;font-size:20px">🚚</span>', iconSize: [34, 34], iconAnchor: [17, 17] })
    }).bindTooltip('Véhicule de démonstration').addTo(this.map);
    L.circle(this.route[0], { radius: 1000, color: '#365a29', fillOpacity: 0.12 }).bindTooltip('Zone de départ fictive').addTo(this.map);
    L.circle(this.route[this.route.length - 1], { radius: 1000, color: '#2563eb', fillOpacity: 0.12 }).bindTooltip('Zone de destination fictive').addTo(this.map);
  }

  play(): void {
    if (this.running() || this.remaining() <= 0) return;
    this.running.set(true);
    let previous = performance.now();
    this.timer = setInterval(() => {
      const now = performance.now();
      const elapsedHours = (now - previous) * 120 / 3600000;
      previous = now;
      this.distance.update(value => Math.min(this.total, value + 75 * elapsedHours));
      this.render();
      if (this.remaining() <= 0) this.pause();
    }, 100);
  }

  pause(): void {
    if (this.timer !== undefined) clearInterval(this.timer);
    this.timer = undefined;
    this.running.set(false);
  }

  reset(): void {
    this.pause();
    this.distance.set(0);
    this.render();
  }

  ngOnDestroy(): void {
    this.pause();
    this.map?.remove();
  }

  private render(): void {
    const position = routePosition(this.route, this.distance());
    this.vehicle?.setLatLng(position.point);
    this.completed?.setLatLngs(position.travelled);
    this.upcoming?.setLatLngs(position.remaining);
  }
}
