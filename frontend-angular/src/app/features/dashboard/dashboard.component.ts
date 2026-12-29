import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, map, of, timeout } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Role } from '../../core/models/auth.model';
import { AuthService } from '../../core/services/auth.service';
import { ToastService } from '../../core/services/toast.service';
import { Client } from '../clients/models/client.model';
import { driverSections } from '../drivers/driver-navigation';
import { Driver } from '../drivers/models/driver.model';
import { ExtendedShipmentStatus, PageResponse, ShipmentResponse, ShipmentStatus } from '../shipments/models/shipment.model';
import { DelayAlert, ShipmentTrackingSummary } from '../tracking/models/tracking.model';
import { DashboardMapComponent } from './dashboard-map.component';
import { Vehicle } from '../vehicles/models/vehicle.model';

interface InvoiceSummary {
  id: number;
  amount: number;
  status: string;
}

interface DailyReportSummary {
  id: number;
  reportDate: string;
  totalRevenue: number;
}

interface QuickAction {
  title: string;
  subtitle: string;
  route: string;
  cta: string;
  iconBg: string;
  iconPath: string;
  roles: Role[];
}

interface DonutSegment {
  label: string;
  count: number;
  percent: number;
  color: string;
  dashArray: string;
  dashOffset: number;
}

interface KpiCard {
  label: string;
  value: string;
  subtext: string;
  badgeClass: string;
  iconPath: string;
  route: string;
  unavailable?: boolean;
}

const DONUT_RADIUS = 54;
const DONUT_CIRCUMFERENCE = 2 * Math.PI * DONUT_RADIUS;

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink, DatePipe, DashboardMapComponent],
  templateUrl: './dashboard.component.html'
})
export class DashboardComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly apiUrl = environment.apiUrl;

  readonly currentUser = this.authService.currentUser;
  readonly role = computed(() => this.authService.userRole());
  readonly driverSections = driverSections;
  readonly isDriver = computed(() => this.role() === 'DRIVER');
  readonly isAdmin = computed(() => this.role() === 'ADMIN');
  readonly isClient = computed(() => this.role() === 'CLIENT');

  readonly loading = signal(false);
  readonly lastUpdated = signal<Date | null>(null);

  readonly clientsData = signal<Client[] | null>(null);
  readonly shipmentsPage = signal<PageResponse<ShipmentResponse> | null>(null);
  readonly vehiclesData = signal<Vehicle[] | null>(null);
  readonly driversData = signal<Driver[] | null>(null);
  readonly delaysData = signal<DelayAlert[] | null>(null);
  readonly invoicesData = signal<InvoiceSummary[] | null>(null);
  readonly reportsData = signal<DailyReportSummary[] | null>(null);
  readonly mapPositions = signal<ShipmentTrackingSummary[]>([]);
  readonly mapRequested = signal(0);
  readonly mapUnavailable = signal(0);
  readonly mapMissing = signal(0);
  readonly mapLoading = signal(false);
  private mapRequestId = 0;

  readonly evolution = computed(() => {
    const shipments = this.shipmentsPage()?.content ?? [];
    const days = Array.from({ length: 7 }, (_, index) => {
      const date = new Date();
      date.setDate(date.getDate() - 6 + index);
      const key = date.toLocaleDateString('en-CA');
      return { key, label: date.toLocaleDateString('fr-FR', { weekday: 'short', day: 'numeric' }),
        count: shipments.filter(item => item.createdAt?.slice(0, 10) === key).length };
    });
    const max = Math.max(1, ...days.map(day => day.count));
    return days.map(day => ({ ...day, height: day.count * 100 / max }));
  });
  readonly fleetBreakdown = computed(() => {
    const vehicles = this.vehiclesData() ?? [];
    return [
      { label: 'Disponibles', code: 'AVAILABLE', color: '#149d76' },
      { label: 'En service', code: 'IN_USE', color: '#3268df' },
      { label: 'Maintenance', code: 'MAINTENANCE', color: '#d59137' }
    ].map(item => ({ ...item, count: vehicles.filter(vehicle => vehicle.status === item.code).length }));
  });

  readonly donutCircumference = DONUT_CIRCUMFERENCE;
  readonly skeletonIndices = [1, 2, 3, 4, 5, 6];

  readonly roleLabel = computed(() => {
    switch (this.role()) {
      case 'ADMIN':
        return 'Cockpit Administrateur';
      case 'DRIVER':
        return 'Espace Chauffeur';
      case 'CLIENT':
        return 'Cockpit Client';
      default:
        return 'SmartLogistics';
    }
  });

  readonly subtitle = computed(() => {
    switch (this.role()) {
      case 'ADMIN':
        return 'Vue temps réel des clients, expéditions, flotte, chauffeurs, alertes et revenus.';
      case 'CLIENT':
        return 'Suivez vos colis en direct, vos adresses et vos factures en un coup d’œil.';
      default:
        return 'Bienvenue sur votre espace logistique.';
    }
  });

  readonly recentShipments = computed<ShipmentResponse[]>(() => {
    const content = this.shipmentsPage()?.content ?? [];
    return [...content]
      .sort((a, b) => (b.createdAt ?? '').localeCompare(a.createdAt ?? ''))
      .slice(0, 6);
  });

  readonly totalShipmentsCount = computed(() => {
    const page = this.shipmentsPage();
    if (!page) {
      return 0;
    }
    return page.totalElements || page.content.length;
  });

  readonly statusSegments = computed<DonutSegment[]>(() => {
    const shipments = this.shipmentsPage()?.content ?? [];
    const total = shipments.length;

    const groups: { label: string; statuses: ExtendedShipmentStatus[]; color: string }[] = [
      { label: 'En transit / Livraison', statuses: ['PICKED_UP', 'IN_TRANSIT', 'AT_HUB', 'OUT_FOR_DELIVERY'], color: 'var(--chart-transit)' },
      { label: 'Livrées', statuses: ['DELIVERED'], color: 'var(--chart-delivered)' },
      { label: 'Créées / Assignées', statuses: ['CREATED', 'ASSIGNED'], color: 'var(--chart-created)' },
      { label: 'En retard (statut)', statuses: ['DELAYED'], color: 'var(--chart-delay)' },
      { label: 'Annulées', statuses: ['CANCELLED'], color: 'var(--chart-cancelled)' },
      { label: 'Échecs / Retours', statuses: ['FAILED', 'RETURN_IN_PROGRESS', 'RETURNED'], color: 'var(--chart-return)' }
    ];
    const buckets = groups.map(group => ({ ...group,
      count: shipments.filter(shipment => group.statuses.includes(shipment.status)).length
    }));
    const other = total - buckets.reduce((sum, bucket) => sum + bucket.count, 0);
    if (other > 0) buckets.push({ label: 'Autres statuts', statuses: [], count: other, color: 'var(--muted)' });

    let accumulatedOffset = 0;
    return buckets.map((bucket) => {
      const ratio = total > 0 ? bucket.count / total : 0;
      const length = ratio * DONUT_CIRCUMFERENCE;
      const segment: DonutSegment = {
        label: bucket.label,
        count: bucket.count,
        percent: total > 0 ? Math.round(ratio * 100) : 0,
        color: bucket.color,
        dashArray: `${length.toFixed(2)} ${DONUT_CIRCUMFERENCE.toFixed(2)}`,
        dashOffset: -accumulatedOffset
      };
      accumulatedOffset += length;
      return segment;
    });
  });

  readonly kpiCards = computed<KpiCard[]>(() => {
    const clients = this.clientsData();
    const shipments = this.shipmentsPage();
    const vehicles = this.vehiclesData();
    const drivers = this.driversData();
    const delays = this.delaysData();
    const invoices = this.invoicesData();
    const reports = this.reportsData();

    const inProgressCount = shipments
      ? shipments.content.filter((s) =>
          ['CREATED', 'ASSIGNED', 'PICKED_UP', 'IN_TRANSIT', 'AT_HUB', 'OUT_FOR_DELIVERY'].includes(s.status)
        ).length
      : 0;

    const unresolvedDelays = delays ? delays.filter((d) => !d.resolved).length : 0;

    let revenueLabel = 'Indisponible';
    let revenueSubtext = 'Service facturation hors ligne';
    let revenueUnavailable = true;
    if (invoices !== null) {
      const total = invoices.reduce((sum, inv) => sum + (Number(inv.amount) || 0), 0);
      revenueLabel = `${total.toLocaleString('fr-MA', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} MAD`;
      const paidCount = invoices.filter((i) => i.status === 'PAID').length;
      revenueSubtext = `${paidCount}/${invoices.length} facture(s) payée(s)`;
      revenueUnavailable = false;
    } else if (reports !== null && reports.length > 0) {
      const total = reports.reduce((sum, r) => sum + (Number(r.totalRevenue) || 0), 0);
      revenueLabel = `${total.toLocaleString('fr-MA', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} MAD`;
      revenueSubtext = `${reports.length} rapport(s) journalier(s)`;
      revenueUnavailable = false;
    }

    const cards: KpiCard[] = [];
    if (this.authService.userRole() === 'ADMIN') {
      cards.push({
        label: 'Clients actifs',
        value: clients !== null ? String(clients.length) : '—',
        subtext: clients !== null ? 'Portefeuille synchronisé' : 'Service indisponible',
        badgeClass: 'bg-emsi-soft text-emsi',
        iconPath: 'M17 20h5v-2a3 3 0 00-5.356-1.857M17 20H7m10 0v-2c0-.656-.126-1.283-.356-1.857M7 20H2v-2a3 3 0 015.356-1.857M7 20v-2c0-.656.126-1.283.356-1.857m0 0a5.002 5.002 0 019.288 0M15 7a3 3 0 11-6 0 3 3 0 016 0z',
        route: '/clients',
        unavailable: clients === null
      });
    }
    cards.push({
      label: 'Expéditions en cours',
      value: shipments !== null ? String(inProgressCount) : '—',
      subtext: shipments !== null
        ? `${shipments.content.length} ${shipments.content.length > 1 ? 'dossiers chargés' : 'dossier chargé'} sur ${this.totalShipmentsCount()}`
        : 'Service indisponible',
      badgeClass: 'bg-emerald-50 text-emerald-700',
      iconPath: 'M20 7l-8-4-8 4m16 0l-8 4m8-4v10l-8 4m0-10L4 7m8 4v10M4 7v10l8 4',
      route: '/shipments',
      unavailable: shipments === null
    });

    if (this.isAdmin()) {
      const availableVehicles = vehicles ? vehicles.filter((v) => v.status === 'AVAILABLE').length : 0;
      const activeDrivers = drivers ? drivers.filter((d) => d.status !== 'OFF_DUTY').length : 0;

      cards.push(
        {
          label: 'Véhicules disponibles',
          value: vehicles !== null ? String(availableVehicles) : '—',
          subtext: vehicles !== null ? `Sur ${vehicles.length} ${vehicles.length > 1 ? 'véhicules' : 'véhicule'} en flotte` : 'Service indisponible',
          badgeClass: 'bg-amber-50 text-amber-800',
          iconPath: 'M8 17a2 2 0 100 4 2 2 0 000-4zm10 0a2 2 0 100 4 2 2 0 000-4zM3 6h11v9H3V6zm11 3h4l3 3v3h-7V9z',
          route: '/vehicles',
          unavailable: vehicles === null
        },
        {
          label: 'Chauffeurs actifs',
          value: drivers !== null ? String(activeDrivers) : '—',
          subtext: drivers !== null ? `Sur ${drivers.length} ${drivers.length > 1 ? 'chauffeurs' : 'chauffeur'}` : 'Service indisponible',
          badgeClass: 'bg-slate-100 text-slate-700',
          iconPath: 'M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197',
          route: '/drivers',
          unavailable: drivers === null
        }
      );
    }

    if (this.isAdmin()) {
      cards.push({
        label: 'Retards & Alertes',
        value: delays !== null ? String(unresolvedDelays) : '—',
        subtext: delays !== null ? `${delays.length} ${delays.length > 1 ? 'alertes enregistrées' : 'alerte enregistrée'}` : 'Service indisponible',
        badgeClass: unresolvedDelays > 0 ? 'bg-rose-50 text-rose-700' : 'bg-emsi-soft text-emsi',
        iconPath: 'M12 9v4m0 4h.01M10.29 3.86l-7.4 12.82A1 1 0 003.75 18h16.5a1 1 0 00.86-1.32l-7.4-12.82a1 1 0 00-1.72 0z',
        route: '/tracking',
        unavailable: delays === null
      });
    }
    cards.push({
        label: this.isClient() ? 'Mes dépenses' : "Chiffre d'affaires",
        value: revenueLabel,
        subtext: revenueSubtext,
        badgeClass: 'bg-emsi-soft text-emsi',
        iconPath: 'M9 14l6-6m-5.5.5h.01m4.99 5h.01M19 21V5a2 2 0 00-2-2H7a2 2 0 00-2 2v16l3.5-2 3.5 2 3.5-2 3.5 2z',
        route: '/billing',
        unavailable: revenueUnavailable
      }
    );

    return cards;
  });

  private readonly allActions: QuickAction[] = [
    {
      title: 'Gestion Utilisateurs',
      subtitle: 'Création, édition, rôles (ADMIN/CLIENT/DRIVER) et activation des comptes.',
      route: '/users',
      cta: 'Gérer les utilisateurs',
      iconBg: 'bg-emsi-soft text-emsi',
      iconPath: 'M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197',
      roles: ['ADMIN']
    },
    {
      title: 'Clients & B2B',
      subtitle: 'Comptes clients, entreprises B2B (ICE, plafond crédit), adresses et RGPD.',
      route: '/clients',
      cta: 'Gérer les clients',
      iconBg: 'bg-emsi-soft text-emsi',
      iconPath: 'M17 20h5v-2a3 3 0 00-5.356-1.857M17 20H7m10 0v-2c0-.656-.126-1.283-.356-1.857M7 20H2v-2a3 3 0 015.356-1.857M7 20v-2c0-.656.126-1.283.356-1.857m0 0a5.002 5.002 0 019.288 0M15 7a3 3 0 11-6 0 3 3 0 016 0z',
      roles: ['ADMIN']
    },
    {
      title: 'Expéditions',
      subtitle: 'Créer, rechercher et suivre l’état de chaque colis.',
      route: '/shipments',
      cta: 'Voir les expéditions',
      iconBg: 'bg-emerald-50 text-emerald-700',
      iconPath: 'M20 7l-8-4-8 4m16 0l-8 4m8-4v10l-8 4m0-10L4 7m8 4v10M4 7v10l8 4',
      roles: ['ADMIN', 'CLIENT']
    },
    {
      title: 'Flotte de Véhicules',
      subtitle: 'Disponibilité, capacité de charge et conformité documentaire.',
      route: '/vehicles',
      cta: 'Gérer la flotte',
      iconBg: 'bg-amber-50 text-amber-800',
      iconPath: 'M8 17a2 2 0 100 4 2 2 0 000-4zm10 0a2 2 0 100 4 2 2 0 000-4zM3 6h11v9H3V6zm11 3h4l3 3v3h-7V9z',
      roles: ['ADMIN']
    },
    {
      title: 'Chauffeurs & Missions',
      subtitle: 'Profils, permis, temps de conduite et affectation aux colis.',
      route: '/drivers',
      cta: 'Gérer les missions',
      iconBg: 'bg-slate-100 text-slate-700',
      iconPath: 'M9 12l2 2 4-4m5.618-4.016A11.955 11.955 0 0112 2.944a11.955 11.955 0 01-8.618 3.04A12.02 12.02 0 003 9c0 5.591 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.042-.133-2.052-.382-3.016z',
      roles: ['ADMIN']
    },
    {
      title: 'Suivi Temps Réel',
      subtitle: 'Carte live, timeline des étapes et alertes de retard.',
      route: '/tracking',
      cta: 'Suivre un colis',
      iconBg: 'bg-teal-50 text-teal-700',
      iconPath: 'M17.657 16.657L13.414 20.9a2 2 0 01-2.828 0l-4.243-4.243a8 8 0 1111.314 0z M15 11a3 3 0 11-6 0 3 3 0 016 0z',
      roles: ['ADMIN', 'CLIENT']
    },
    {
      title: 'Facturation',
      subtitle: 'Simulateur de frais, factures et rapports journaliers.',
      route: '/billing',
      cta: 'Voir les factures',
      iconBg: 'bg-rose-50 text-rose-700',
      iconPath: 'M9 14l6-6m-5.5.5h.01m4.99 5h.01M19 21V5a2 2 0 00-2-2H7a2 2 0 00-2 2v16l3.5-2 3.5 2 3.5-2 3.5 2z',
      roles: ['ADMIN', 'CLIENT']
    }
  ];

  readonly visibleActions = computed(() => {
    const role = this.role();
    if (!role) {
      return [];
    }
    return this.allActions
      .filter((action) => action.roles.includes(role))
      .map((action) => (action.route === '/billing' && role === 'CLIENT'
        ? { ...action, subtitle: 'Simulateur de frais et suivi de vos factures.' }
        : action));
  });

  ngOnInit(): void {
    if (!this.isDriver()) {
      this.loadCockpit();
    }
  }

  loadCockpit(showToast = false): void {
    this.loading.set(true);

    const admin = this.isAdmin();

    forkJoin({
      clients: admin
        ? this.http.get<Client[]>(`${this.apiUrl}/clients`).pipe(catchError(() => of(null)))
        : of(null),
      shipments: this.http
        .get<PageResponse<ShipmentResponse>>(`${this.apiUrl}/shipments?page=0&size=50`)
        .pipe(catchError(() => of(null))),
      vehicles: admin
        ? this.http.get<Vehicle[]>(`${this.apiUrl}/vehicles`).pipe(catchError(() => of(null)))
        : of(null),
      drivers: admin
        ? this.http.get<Driver[]>(`${this.apiUrl}/drivers`).pipe(catchError(() => of(null)))
        : of(null),
      delays: admin
        ? this.http.get<DelayAlert[]>(`${this.apiUrl}/tracking/delays`).pipe(catchError(() => of(null)))
        : of(null),
      invoices: this.http
        .get<InvoiceSummary[]>(`${this.apiUrl}/invoices`)
        .pipe(catchError(() => of(null))),
      reports: admin
        ? this.http.get<DailyReportSummary[]>(`${this.apiUrl}/reports/daily`).pipe(catchError(() => of(null)))
        : of(null)
    }).subscribe((res) => {
      this.clientsData.set(res.clients);
      this.shipmentsPage.set(res.shipments);
      this.vehiclesData.set(res.vehicles);
      this.driversData.set(res.drivers);
      this.delaysData.set(res.delays);
      this.invoicesData.set(res.invoices);
      this.reportsData.set(res.reports);
      this.lastUpdated.set(new Date());
      if (admin) this.loadMap(res.shipments?.content ?? []);
      this.loading.set(false);
      if (showToast) {
        this.toast.info('Indicateurs du cockpit actualisés.', 'Cockpit Live');
      }
    });
  }

  private loadMap(shipments: ShipmentResponse[]): void {
    const ids = shipments.filter(shipment => ['ASSIGNED', 'PICKED_UP', 'IN_TRANSIT', 'AT_HUB', 'OUT_FOR_DELIVERY'].includes(shipment.status))
      .slice(0, 8).map(shipment => shipment.id);
    const requestId = ++this.mapRequestId;
    this.mapRequested.set(ids.length);
    this.mapPositions.set([]);
    this.mapUnavailable.set(0);
    this.mapMissing.set(0);
    if (!ids.length) { this.mapLoading.set(false); return; }
    this.mapLoading.set(true);
    forkJoin(ids.map(id => this.http.get<ShipmentTrackingSummary>(`${this.apiUrl}/tracking/shipment/${id}/summary`)
      .pipe(timeout(8000), map(summary => ({ summary: summary as ShipmentTrackingSummary | null, status: 200 })),
        catchError(error => of({ summary: null, status: error.status ?? 0 }))))).subscribe(results => {
      if (requestId !== this.mapRequestId) return;
      this.mapMissing.set(results.filter(item => item.status === 404).length);
      this.mapUnavailable.set(results.filter(item => item.status !== 200 && item.status !== 404).length);
      this.mapPositions.set(results.map(item => item.summary).filter((item): item is ShipmentTrackingSummary => item !== null &&
        item.latitude != null && item.longitude != null && !['DELIVERED', 'CANCELLED'].includes(item.currentStatus)));
      this.mapLoading.set(false);
    });
  }

  statusLabel(status: ShipmentStatus): string {
    switch (status) {
      case 'CREATED':
        return 'Créée';
      case 'ASSIGNED':
        return 'Assignée';
      case 'PICKED_UP':
        return 'Récupérée';
      case 'IN_TRANSIT':
        return 'En transit';
      case 'AT_HUB':
        return 'Au hub';
      case 'OUT_FOR_DELIVERY':
        return 'En livraison';
      case 'DELIVERED':
        return 'Livrée';
      case 'DELAYED':
        return 'En retard';
      case 'CANCELLED':
        return 'Annulée';
      default:
        return status;
    }
  }

  statusBadgeClass(status: ShipmentStatus): string {
    switch (status) {
      case 'DELIVERED':
        return 'bg-emerald-50 text-emerald-700 border-emerald-200';
      case 'DELAYED':
      case 'CANCELLED':
        return 'bg-rose-50 text-rose-700 border-rose-200';
      case 'IN_TRANSIT':
      case 'OUT_FOR_DELIVERY':
      case 'PICKED_UP':
      case 'AT_HUB':
        return 'bg-emsi-soft text-emsi border-emsi/20';
      default:
        return 'bg-slate-100 text-slate-700 border-slate-200';
    }
  }
}
