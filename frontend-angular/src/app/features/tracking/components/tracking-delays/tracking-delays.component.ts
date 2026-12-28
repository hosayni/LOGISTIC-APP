import { Component, OnInit, inject, signal, computed } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TrackingIconComponent } from '../tracking-icon/tracking-icon.component';
import { finalize } from 'rxjs';

import { TrackingService } from '../../services/tracking.service';
import {
  DelayAlert,
  TRACKING_STATUS_LABELS
} from '../../models/tracking.model';

@Component({
  selector: 'app-tracking-delays',
  standalone: true,
  imports: [CommonModule, RouterLink, TrackingIconComponent],
  templateUrl: './tracking-delays.component.html',
  styleUrl: './tracking-delays.component.css'
})
export class TrackingDelaysComponent implements OnInit {

  private readonly trackingService = inject(TrackingService);

  readonly alerts = signal<DelayAlert[]>([]);
  readonly loading = signal(false);
  readonly error = signal('');

  readonly statusLabels = TRACKING_STATUS_LABELS;

  readonly totalAlerts = computed(() => this.alerts().length);

  readonly affectedShipments = computed(() =>
    new Set(this.alerts().map(alert => alert.shipmentId)).size
  );

  ngOnInit(): void {
    this.loadAlerts();
  }

  loadAlerts(): void {
    if (this.loading()) return;

    this.loading.set(true);
    this.error.set('');

    this.trackingService.getDelays()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: alerts => this.alerts.set(alerts),
        error: err => {
          this.alerts.set([]);

          if (err.status === 403) {
            this.error.set('Accès non autorisé.');
          } else if (err.status === 401) {
            this.error.set('Session expirée. Veuillez vous reconnecter.');
          } else {
            this.error.set('Impossible de charger les alertes.');
          }
        }
      });
  }

  reasonLabel(reason: string): string {
    switch (reason) {
      case 'Estimated delivery date exceeded':
        return 'Date de livraison estimée dépassée';
      case 'Maximum stage duration exceeded':
        return 'Durée maximale de cette étape dépassée';
      default:
        return reason;
    }
  }
}
