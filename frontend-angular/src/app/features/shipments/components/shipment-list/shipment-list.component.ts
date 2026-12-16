import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ShipmentService } from '../../services/shipment.service';
import {
  NotificationLogResponse,
  ShipmentResponse,
  ShipmentStatus
} from '../../models/shipment.model';

const NEXT_STATUSES: Record<ShipmentStatus, ShipmentStatus[]> = {
  CREATED: ['ASSIGNED', 'CANCELLED'],
  ASSIGNED: ['PICKED_UP', 'CANCELLED'],
  PICKED_UP: ['IN_TRANSIT', 'DELAYED'],
  IN_TRANSIT: ['AT_HUB', 'OUT_FOR_DELIVERY', 'DELAYED'],
  AT_HUB: ['IN_TRANSIT', 'OUT_FOR_DELIVERY', 'DELAYED'],
  OUT_FOR_DELIVERY: ['DELIVERED', 'DELAYED'],
  DELAYED: ['IN_TRANSIT', 'AT_HUB', 'OUT_FOR_DELIVERY', 'DELIVERED'],
  DELIVERED: [],
  CANCELLED: []
};

@Component({
  selector: 'app-shipment-list',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './shipment-list.component.html'
})
export class ShipmentListComponent implements OnInit {
  private readonly shipmentService = inject(ShipmentService);

  readonly shipments = signal<ShipmentResponse[]>([]);
  readonly notifications = signal<NotificationLogResponse[]>([]);
  readonly loading = signal(false);
  readonly loadingNotifications = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly showNotifications = signal(true);

  readonly trackingCodeFilter = signal('');
  readonly statusFilter = signal<ShipmentStatus | ''>('');
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly totalElements = signal(0);
  readonly pageSize = 8;

  readonly allStatuses: ShipmentStatus[] = [
    'CREATED',
    'ASSIGNED',
    'PICKED_UP',
    'IN_TRANSIT',
    'AT_HUB',
    'OUT_FOR_DELIVERY',
    'DELIVERED',
    'DELAYED',
    'CANCELLED'
  ];

  ngOnInit(): void {
    this.loadShipments();
    this.loadNotifications();
  }

  loadShipments(): void {
    this.loading.set(true);
    this.errorMessage.set(null);

    this.shipmentService
      .getShipments({
        status: this.statusFilter(),
        trackingCode: this.trackingCodeFilter(),
        page: this.page(),
        size: this.pageSize
      })
      .subscribe({
        next: (res) => {
          this.shipments.set(res.content);
          this.totalPages.set(res.totalPages);
          this.totalElements.set(res.totalElements);
          this.loading.set(false);
        },
        error: (err) => {
          this.errorMessage.set(err.error?.message || 'Erreur lors du chargement des expéditions.');
          this.loading.set(false);
        }
      });
  }

  loadNotifications(): void {
    this.loadingNotifications.set(true);
    this.shipmentService.getNotifications().subscribe({
      next: (logs) => {
        this.notifications.set(logs);
        this.loadingNotifications.set(false);
      },
      error: () => {
        this.loadingNotifications.set(false);
      }
    });
  }

  applyFilters(): void {
    this.page.set(0);
    this.loadShipments();
  }

  resetFilters(): void {
    this.trackingCodeFilter.set('');
    this.statusFilter.set('');
    this.page.set(0);
    this.loadShipments();
  }

  previousPage(): void {
    if (this.page() > 0) {
      this.page.update((p) => p - 1);
      this.loadShipments();
    }
  }

  nextPage(): void {
    if (this.page() + 1 < this.totalPages()) {
      this.page.update((p) => p + 1);
      this.loadShipments();
    }
  }

  getAllowedNextStatuses(status: ShipmentStatus): ShipmentStatus[] {
    return NEXT_STATUSES[status] ?? [];
  }

  onStatusChange(shipment: ShipmentResponse, newStatus: string): void {
    if (!newStatus || newStatus === shipment.status) {
      return;
    }
    this.shipmentService.updateStatus(shipment.id, newStatus as ShipmentStatus).subscribe({
      next: () => {
        this.loadShipments();
        this.loadNotifications();
      },
      error: (err) => {
        this.errorMessage.set(err.error?.message || 'Transition de statut impossible.');
      }
    });
  }

  canCancel(shipment: ShipmentResponse): boolean {
    return shipment.status === 'CREATED' || shipment.status === 'ASSIGNED';
  }

  cancelShipment(shipment: ShipmentResponse): void {
    this.shipmentService.cancelShipment(shipment.id).subscribe({
      next: () => {
        this.loadShipments();
        this.loadNotifications();
      },
      error: (err) => {
        this.errorMessage.set(err.error?.message || 'Annulation impossible.');
      }
    });
  }

  totalWeight(shipment: ShipmentResponse): number {
    return shipment.parcels.reduce((acc, p) => acc + p.weightKg, 0);
  }

  statusBadgeClass(status: ShipmentStatus): string {
    switch (status) {
      case 'CREATED':
        return 'bg-slate-100 text-slate-700';
      case 'ASSIGNED':
      case 'PICKED_UP':
        return 'bg-blue-100 text-blue-700';
      case 'IN_TRANSIT':
      case 'AT_HUB':
      case 'OUT_FOR_DELIVERY':
        return 'bg-amber-100 text-amber-800';
      case 'DELIVERED':
        return 'bg-emerald-100 text-emerald-800';
      case 'DELAYED':
        return 'bg-orange-100 text-orange-800';
      case 'CANCELLED':
        return 'bg-red-100 text-red-700';
    }
  }
}
