import { AfterViewInit, Component, DestroyRef, ElementRef, ViewChild, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { firstValueFrom, timeout } from 'rxjs';
import * as L from 'leaflet';
import { GpsPoint, MOROCCO_DEMO_ROUTE, progressAlong, routeDistance, routePosition } from './simulation-route';
import { DemoShipment, DemoOverview, GpsPosition, GpsSnapshot, TrackingEvent, TRACKING_STATUS_LABELS } from '../../models/tracking.model';
import { TrackingService } from '../../services/tracking.service';

@Component({
  selector: 'app-tracking-simulation',
  standalone: true,
  imports: [DecimalPipe, DatePipe, FormsModule],
  templateUrl: './tracking-simulation.component.html',
  styleUrl: './tracking-simulation.component.css'
})
export class TrackingSimulationComponent implements AfterViewInit {
  @ViewChild('map') element!: ElementRef<HTMLDivElement>;
  private readonly api = inject(TrackingService);
  private readonly destroyRef = inject(DestroyRef);
  readonly demo = signal<DemoShipment | null>(null);
  readonly fleet = signal<DemoOverview[]>([]);
  readonly fleetAvailable = signal(false);
  readonly route = signal<GpsPoint[]>(MOROCCO_DEMO_ROUTE);
  readonly total = computed(() => routeDistance(this.route()));
  readonly distance = signal(0);
  readonly remaining = computed(() => Math.max(0, this.total() - this.distance()));
  readonly progress = computed(() => 100 * this.distance() / Math.max(1, this.total()));
  readonly running = signal(false);
  readonly busy = signal(false);
  readonly connected = signal(false);
  readonly snapshot = signal<GpsSnapshot | null>(null);
  readonly speed = computed(() => this.snapshot()?.speedKmh ?? 0);
  readonly history = signal<GpsPosition[]>([]);
  readonly timeline = signal<TrackingEvent[]>([]);
  readonly labels = TRACKING_STATUS_LABELS;
  readonly replayIndex = signal<number | null>(null);
  readonly replaying = signal(false);
  readonly error = signal('');
  readonly notice = signal('');
  readonly arrived = computed(() => !!this.demo() && this.remaining() < 0.02 && this.snapshot()?.geofenceInside === true && this.snapshot()?.lastGeofence === 'Arrivée Rabat');
  vehicleId = 1;
  rate = 120;
  late = false;
  private map?: L.Map;
  private vehicle?: L.Marker;
  private completed?: L.Polyline;
  private upcoming?: L.Polyline;
  private zones?: L.LayerGroup;
  private fleetLayer?: L.LayerGroup;
  private replayTimer?: ReturnType<typeof setInterval>;
  private animationFrame?: number;
  private resizeObserver?: ResizeObserver;
  private timer?: ReturnType<typeof setTimeout>;
  private fleetTimer?: ReturnType<typeof setInterval>;
  private stream?: AbortController;
  private sentDistance = 0;
  private initialSamples = 0;
  private finishSamples = 0;
  private destroyed = false;

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.destroyed = true;
      this.pause();
      this.stopReplay();
      if (this.animationFrame !== undefined) cancelAnimationFrame(this.animationFrame);
      this.stream?.abort();
      if (this.fleetTimer !== undefined) clearInterval(this.fleetTimer);
      this.resizeObserver?.disconnect();
      this.map?.remove();
    });
  }

  ngAfterViewInit(): void {
    this.map = L.map(this.element.nativeElement).setView([33.8, -7.2], 9);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { attribution: '&copy; OpenStreetMap contributors', maxZoom: 19 }).addTo(this.map);
    this.upcoming = L.polyline([], { color: '#64748b', dashArray: '7 8', weight: 4 }).addTo(this.map);
    this.completed = L.polyline([], { color: '#365a29', weight: 5 }).addTo(this.map);
    this.zones = L.layerGroup().addTo(this.map);
    this.fleetLayer = L.layerGroup().addTo(this.map);
    this.resizeObserver = new ResizeObserver(() => {
      this.map?.invalidateSize();
      if (this.demo()) this.fitRoute();
    });
    this.resizeObserver.observe(this.element.nativeElement);
    void this.refreshFleet();
    this.fleetTimer = setInterval(() => void this.refreshFleet(), 5000);
  }

  async create(): Promise<void> {
    if (this.busy() || this.running() || !Number.isSafeInteger(this.vehicleId) || this.vehicleId < 1) return;
    this.busy.set(true);
    this.error.set('');
    this.notice.set('');
    try {
      const demo = await firstValueFrom(this.api.createDemo(this.late, this.vehicleId).pipe(timeout(20000)));
      if (this.destroyed) return;
      this.installDemo(demo);
      this.connect();
      void this.refreshFleet();
      this.notice.set('Expédition de démonstration créée.');
    } catch {
      this.error.set('Création indisponible. Vérifiez le backend local et le mode démonstration.');
    } finally { this.busy.set(false); }
  }

  async refreshFleet(): Promise<void> {
    if (this.destroyed) return;
    try {
      this.fleet.set(await firstValueFrom(this.api.listDemos().pipe(timeout(8000))));
      this.fleetAvailable.set(true);
      this.renderFleet();
    } catch { this.fleetAvailable.set(false); }
  }

  async selectDemo(id: number): Promise<void> {
    if (this.busy() || this.running() || this.demo()?.shipmentId === id) return;
    this.busy.set(true);
    this.error.set('');
    try {
      const demo = await firstValueFrom(this.api.getDemo(id).pipe(timeout(15000)));
      const history = await firstValueFrom(this.api.getGpsHistory(id).pipe(timeout(15000)));
      if (this.destroyed) return;
      this.installDemo(demo);
      this.history.set(history);
      const last = history.at(-1);
      if (last) {
        this.distance.set(progressAlong(this.route(), [last.latitude, last.longitude]));
        this.sentDistance = this.distance();
        this.initialSamples = Math.min(2, history.length);
        this.render([last.latitude, last.longitude]);
      }
      this.connect();
    } catch { this.error.set('Expédition de démonstration indisponible.'); }
    finally { this.busy.set(false); }
  }

  private installDemo(demo: DemoShipment): void {
    this.stream?.abort();
    this.stopReplay();
    if (this.animationFrame !== undefined) cancelAnimationFrame(this.animationFrame);
    this.demo.set(demo);
    this.route.set(demo.route.points);
    this.snapshot.set(null);
    this.history.set([]);
    this.timeline.set([]);
    this.replayIndex.set(null);
    this.distance.set(0);
    this.sentDistance = 0;
    this.initialSamples = 0;
    this.finishSamples = 0;
    this.zones?.clearLayers();
    for (const zone of demo.zones) {
      const tooltip = document.createElement('span');
      tooltip.textContent = zone.name;
      const circle = L.circle([zone.latitude, zone.longitude], { radius: zone.radiusMeters, color: zone.kind === 'WAREHOUSE' ? '#365a29' : '#2563eb', fillOpacity: 0.12 }).bindTooltip(tooltip);
      this.zones?.addLayer(circle);
    }
    this.fitRoute();
    this.vehicle?.remove();
    this.vehicle = undefined;
    this.render();
    this.renderFleet();
  }
  connect(): void {
    const demo = this.demo();
    if (!demo || this.destroyed) return;
    this.stream?.abort();
    const controller = new AbortController();
    this.stream = controller;
    this.connected.set(false);
    void this.api.streamGps(demo.shipmentId, controller.signal, snapshot => {
      if (controller.signal.aborted) return;
      this.connected.set(true);
      const statusChanged = this.snapshot()?.status !== snapshot.status;
      this.snapshot.set(snapshot);
      if (statusChanged) void this.loadTimeline(demo.shipmentId);
      if (snapshot.latitude != null && snapshot.longitude != null) {
        const point: GpsPoint = [snapshot.latitude, snapshot.longitude];
        this.distance.set(progressAlong(this.route(), point));
        if (this.replayIndex() === null) this.render(point);
      }
    }).catch(() => undefined).finally(() => {
      if (controller.signal.aborted) return;
      this.connected.set(false);
      this.pause();
      this.error.set('Flux GPS interrompu. Reconnectez le flux puis reprenez la simulation.');
    });
  }

  play(): void {
    if (!this.demo() || !this.connected() || this.running() || this.busy() || this.finishSamples >= 2 || this.snapshot()?.status === 'DELIVERED') return;
    this.live();
    this.error.set('');
    this.running.set(true);
    void this.tick();
  }

  private async tick(): Promise<void> {
    const demo = this.demo();
    if (!demo || !this.running() || this.destroyed) return;
    this.busy.set(true);
    const complete = this.sentDistance >= this.total();
    const speed = this.initialSamples < 2 || complete ? 0 : this.sentDistance < 5 || this.total() - this.sentDistance < 5 ? 40 : 85;
    const point = routePosition(this.route(), this.sentDistance).point;
    try {
      await firstValueFrom(this.api.sendTelemetry({ shipmentId: demo.shipmentId, vehicleId: demo.vehicleId,
        lat: point[0], lng: point[1], speedKmh: speed, recordedAt: new Date().toISOString() }).pipe(timeout(15000)));
      if (this.destroyed) return;
      if (this.initialSamples < 2) this.initialSamples++;
      else if (this.sentDistance >= this.total()) this.finishSamples++;
      else this.sentDistance = Math.min(this.total(), this.sentDistance + speed * this.rate * 2 / 3600);
      if (this.finishSamples >= 2) {
        this.pause();
        this.notice.set('Dernières positions envoyées. Attente de confirmation de la géofence d’arrivée.');
      }
    } catch {
      this.pause();
      this.error.set('Envoi GPS interrompu. La dernière position confirmée est conservée.');
    } finally {
      this.busy.set(false);
      if (this.running() && !this.destroyed) this.timer = setTimeout(() => void this.tick(), 2000);
    }
  }

  pause(): void {
    if (this.timer !== undefined) clearTimeout(this.timer);
    this.timer = undefined;
    this.running.set(false);
  }

  async deliver(): Promise<void> {
    const demo = this.demo();
    if (!demo || !this.arrived() || this.busy() || this.running()) return;
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.createEvent({ shipmentId: demo.shipmentId, trackingCode: demo.trackingCode,
        status: 'DELIVERED', location: 'Rabat', comment: 'Livraison de démonstration confirmée' }).pipe(timeout(15000)));
      this.notice.set('Livraison enregistrée.');
      void this.refreshFleet();
    } catch { this.error.set('La livraison n’a pas pu être enregistrée.'); }
    finally { this.busy.set(false); }
  }

  fitRoute(): void {
    if (this.demo()) this.map?.fitBounds(L.latLngBounds(this.route()), { padding: [24, 24] });
  }

  private async loadTimeline(shipmentId: number): Promise<void> {
    try {
      const events = await firstValueFrom(this.api.getHistory(shipmentId).pipe(timeout(10000)));
      if (this.demo()?.shipmentId === shipmentId) this.timeline.set(events);
    } catch { /* GPS and simulation remain available during a timeline refresh failure. */ }
  }
  async loadHistory(): Promise<void> {
    const demo = this.demo();
    if (!demo) return;
    try { this.history.set(await firstValueFrom(this.api.getGpsHistory(demo.shipmentId).pipe(timeout(15000)))); }
    catch { this.error.set('Historique GPS indisponible.'); }
  }

  replay(index: number): void {
    const point = this.history()[index];
    if (!point || this.running()) return;
    this.replayIndex.set(index);
    this.render([point.latitude, point.longitude]);
  }

  live(): void {
    this.stopReplay();
    this.replayIndex.set(null);
    const point = this.snapshot();
    if (point?.latitude != null && point.longitude != null) this.render([point.latitude, point.longitude]);
  }

  playReplay(): void {
    if (this.running() || this.replaying() || this.history().length < 2) return;
    this.replay(0);
    this.replaying.set(true);
    this.replayTimer = setInterval(() => {
      const next = (this.replayIndex() ?? 0) + 1;
      if (next >= this.history().length) { this.stopReplay(); return; }
      this.replay(next);
    }, 600);
  }

  stopReplay(): void {
    if (this.replayTimer !== undefined) clearInterval(this.replayTimer);
    this.replayTimer = undefined;
    this.replaying.set(false);
  }

  private renderFleet(): void {
    if (!this.fleetLayer) return;
    this.fleetLayer.clearLayers();
    for (const run of this.fleet()) {
      const summary = run.summary;
      if (summary.shipmentId === this.demo()?.shipmentId || summary.latitude == null || summary.longitude == null || summary.currentStatus === 'DELIVERED') continue;
      const label = document.createElement('span');
      label.textContent = `Véhicule ${run.vehicleId} · ${summary.trackingCode}`;
      const marker = L.circleMarker([summary.latitude, summary.longitude], { radius: 8, color: '#fff', fillColor: '#2563eb', fillOpacity: 1, weight: 3 }).bindTooltip(label);
      marker.on('click', () => void this.selectDemo(summary.shipmentId));
      this.fleetLayer.addLayer(marker);
    }
  }
  private render(point?: GpsPoint): void {
    const route = this.route();
    const position = routePosition(route, point ? progressAlong(route, point) : this.distance());
    if (!this.vehicle && this.map && point) {
      this.vehicle = L.marker(point, { icon: L.divIcon({ className: '', html: '<span style="display:grid;place-items:center;width:36px;height:36px;border-radius:50%;background:#365a29;border:2px solid white;font-size:20px">🚚</span>', iconSize: [36, 36], iconAnchor: [18, 18] }) }).addTo(this.map);
    }
    if (point && this.vehicle) {
      if (this.animationFrame !== undefined) cancelAnimationFrame(this.animationFrame);
      const previous = this.vehicle.getLatLng();
      const start = performance.now();
      const animate = (now: number) => {
        const fraction = Math.min(1, (now - start) / 500);
        this.vehicle?.setLatLng([previous.lat + (point[0] - previous.lat) * fraction, previous.lng + (point[1] - previous.lng) * fraction]);
        if (fraction < 1) this.animationFrame = requestAnimationFrame(animate);
      };
      this.animationFrame = requestAnimationFrame(animate);
    }
    this.completed?.setLatLngs(position.travelled);
    this.upcoming?.setLatLngs(position.remaining);
  }
}
