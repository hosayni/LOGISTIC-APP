import { AuthService } from '../../../../core/services/auth.service';
import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { forkJoin, finalize } from 'rxjs';

import { TrackingService } from '../../services/tracking.service';
import {
  TrackingEvent,
  ShipmentTrackingSummary,
  TRACKING_STATUS_LABELS
} from '../../models/tracking.model';

@Component({
  selector: 'app-tracking-search',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './tracking-search.component.html',
  styleUrl: './tracking-search.component.css'
})
export class TrackingSearchComponent {
  readonly authService = inject(AuthService);

  private readonly trackingService = inject(TrackingService);

  trackingCode = inject(ActivatedRoute).snapshot.queryParamMap.get('code') ?? '';

  ngOnInit(): void {
    if (this.trackingCode) this.search();
  }

  readonly publicLink = signal('');
  readonly loading = signal(false);
  readonly error = signal('');
  readonly searched = signal(false);

  readonly summary = signal<ShipmentTrackingSummary | null>(null);
  readonly events = signal<TrackingEvent[]>([]);

  readonly statusLabels = TRACKING_STATUS_LABELS;

  search(): void {
    if (this.loading()) return;

    const code = this.trackingCode.trim();

    this.publicLink.set('');
    this.error.set('');
    this.summary.set(null);
    this.events.set([]);
    this.searched.set(false);

    if (!code) {
      this.error.set('Veuillez saisir un code de suivi.');
      return;
    }

    this.loading.set(true);
    this.searched.set(true);

    forkJoin({
      summary: this.trackingService.getSummaryByCode(code),
      events: this.trackingService.getHistoryByCode(code)
    })
    .pipe(finalize(() => this.loading.set(false)))
    .subscribe({
      next: result => {
        this.summary.set(result.summary);
        this.events.set(result.events);
      },
      error: err => {
        if (err.status === 404) {
          this.error.set('Aucun colis ne correspond a ce code.');
        } else if (err.status === 401) {
          this.error.set('Votre session a expire. Veuillez vous reconnecter.');
        } else if (err.status === 403) {
          this.error.set('Acces non autorise.');
        } else {
          this.error.set('Impossible de recuperer les informations du colis.');
        }
      }
    });
  }

  share(): void {
    const shipment = this.summary();
    if (!shipment) return;
    this.trackingService.issuePublicToken(shipment.shipmentId).subscribe({
      next: response => this.publicLink.set(location.origin + '/track/' + response.token),
      error: () => this.error.set('Impossible de générer le lien public.')
    });
  }

  reset(): void {
    if (this.loading()) return;
    this.trackingCode = '';
    this.summary.set(null);
    this.events.set([]);
    this.publicLink.set('');
    this.error.set('');
    this.searched.set(false);
  }
}
