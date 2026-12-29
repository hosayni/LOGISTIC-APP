import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, map, tap } from 'rxjs';
import { ClientService } from '../clients/services/client.service';
import { ShipmentService } from '../shipments/services/shipment.service';
import { VehicleService } from '../vehicles/services/vehicle.service';
import { DriverService } from '../drivers/services/driver.service';
import { TRACKING_STATUS_LABELS } from '../tracking/models/tracking.model';
import { TrackingService } from '../tracking/services/tracking.service';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { Role } from '../../core/models/auth.model';

interface ModuleCard {
  title: string;
  description: string;
  route: string;
  owner: string;
  status: 'Intégré' | 'En attente';
  roles: Role[];
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './dashboard.component.html'
})
export class DashboardComponent {
  private readonly authService = inject(AuthService);
  readonly currentUser = this.authService.currentUser;

  private readonly clientService = inject(ClientService);
  private readonly shipmentService = inject(ShipmentService);
  private readonly vehicleService = inject(VehicleService);
  private readonly driverService = inject(DriverService);
  private readonly trackingService = inject(TrackingService);
  readonly metrics = signal<{ label: string; value: number | null; failed: boolean; route: string }[]>([]);
  readonly distribution = signal<{ label: string; count: number }[]>([]);
  readonly distributionState = signal<'loading' | 'ready' | 'error'>('loading');
  readonly delayDistribution = signal<{ label: string; count: number }[]>([]);
  readonly delayState = signal<'loading' | 'ready' | 'error'>('loading');
  readonly maxDelayCount = computed(() => Math.max(1, ...this.delayDistribution().map(item => item.count)));
  readonly maxCount = computed(() => Math.max(1, ...this.distribution().map(item => item.count)));

  constructor() {
    if (this.authService.userRole() !== 'ADMIN') return;
    this.loadMetric('Clients', '/clients', this.clientService.getAll().pipe(map(items => items.length)));
    this.loadMetric('Expéditions', '/shipments', this.shipmentService.getShipments({ size: 1 }).pipe(map(page => page.totalElements)));
    this.loadMetric('Véhicules', '/vehicles', this.vehicleService.getAll().pipe(
      tap({
        next: items => {
          this.distribution.set([
            { label: 'Disponibles', count: items.filter(item => item.status === 'AVAILABLE').length },
            { label: 'En mission', count: items.filter(item => item.status === 'IN_USE').length },
            { label: 'Maintenance', count: items.filter(item => item.status === 'MAINTENANCE').length }
          ]);
          this.distributionState.set('ready');
        },
        error: () => this.distributionState.set('error')
      }),
      map(items => items.length)
    ));
    this.loadMetric('Chauffeurs', '/drivers', this.driverService.getAllDrivers().pipe(map(items => items.length)));
    this.loadMetric('Alertes actives', '/tracking/delays', this.trackingService.getDelays().pipe(
      map(items => items.filter(item => !item.resolved)),
      tap({
        next: items => {
          const counts = new Map<string, number>();
          for (const alert of items) {
            const label = TRACKING_STATUS_LABELS[alert.status] ?? alert.status;
            counts.set(label, (counts.get(label) ?? 0) + 1);
          }
          this.delayDistribution.set([...counts].map(([label, count]) => ({ label, count })));
          this.delayState.set('ready');
        },
        error: () => this.delayState.set('error')
      }),
      map(items => items.length)
    ));
  }

  private loadMetric(label: string, route: string, source: Observable<number>): void {
    this.metrics.update(items => [...items, { label, route, value: null, failed: false }]);
    source.pipe(takeUntilDestroyed()).subscribe({
      next: value => this.metrics.update(items => items.map(item => item.label === label ? { ...item, value } : item)),
      error: () => this.metrics.update(items => items.map(item => item.label === label ? { ...item, failed: true } : item))
    });
  }

  private readonly cards: ModuleCard[] = [
    {
      title: 'Gestion Clients',
      description: 'Gérez les comptes clients et leurs adresses de livraison et de facturation.',
      route: '/clients',
      owner: 'Membre 1 • port 8081',
      status: 'Intégré',
      roles: ['ADMIN', 'CLIENT']
    },
    {
      title: 'Expéditions',
      description: 'Création, suivi des colis et statuts de livraison.',
      route: '/shipments',
      owner: 'Membre 2 • port 8082',
      status: 'Intégré',
      roles: ['ADMIN', 'CLIENT', 'DRIVER']
    },
    {
      title: 'Véhicules',
      description: 'Flotte de véhicules, capacités et maintenance.',
      route: '/vehicles',
      owner: 'Membre 3 • port 8083',
      status: 'Intégré',
      roles: ['ADMIN', 'DRIVER']
    },
    {
      title: 'Chauffeurs & Affectations',
      description: 'Gestion des conducteurs et affectation aux tournées.',
      route: '/drivers',
      owner: 'Membre 4 • port 8084',
      status: 'Intégré',
      roles: ['ADMIN', 'DRIVER']
    },
    {
      title: 'Suivi Temps Réel',
      description: 'Consultez les positions, les événements de parcours et les alertes.',
      route: '/tracking',
      owner: 'Membre 5 • port 8085',
      status: 'Intégré',
      roles: ['ADMIN', 'CLIENT', 'DRIVER']
    },
    {
      title: 'Facturation & Rapports',
      description: 'Module de facturation et rapports en attente d’intégration.',
      route: '/billing',
      owner: 'Membre 6 • port 8086',
      status: 'En attente',
      roles: ['ADMIN', 'CLIENT']
    }
  ];

  readonly visibleCards = computed(() => {
    const role = this.authService.userRole();
    if (!role) {
      return [];
    }
    return this.cards.filter((card) => card.roles.includes(role));
  });
}
