import { AuthService } from '../../../../core/services/auth.service';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { forkJoin, finalize, interval, map, switchMap } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { TrackingService } from '../../services/tracking.service';
import { TrackingMapComponent } from '../tracking-map/tracking-map.component';
import { TrackingSimulationComponent } from '../tracking-simulation/tracking-simulation.component';
import { TrackingOperationsComponent } from '../tracking-operations/tracking-operations.component';
import { TrackingIconComponent } from '../tracking-icon/tracking-icon.component';
import {
  TrackingEvent, GpsPosition,
  ShipmentTrackingSummary,
  TRACKING_STATUS_LABELS
} from '../../models/tracking.model';

@Component({
  selector: 'app-tracking-search',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, TrackingMapComponent, TrackingOperationsComponent, TrackingSimulationComponent, TrackingIconComponent],
  templateUrl: './tracking-search.component.html',
  styleUrls: ['./tracking-search.component.css', './tracking-search-details.css']
})
export class TrackingSearchComponent {
  readonly authService = inject(AuthService);
  private readonly trackingService = inject(TrackingService);
  private readonly destroyRef = inject(DestroyRef);
  trackingCode = inject(ActivatedRoute).snapshot.queryParamMap.get('code') ?? '';
  readonly publicLink = signal('');
  readonly loading = signal(false);
  readonly error = signal('');
  readonly searched = signal(false);
  readonly refreshing = signal(false);
  readonly shareMessage = signal('');
  readonly summary = signal<ShipmentTrackingSummary | null>(null);
  readonly events = signal<TrackingEvent[]>([]);
  readonly gpsHistory = signal<GpsPosition[]>([]);
  readonly gpsHistoryError = signal('');
  readonly statusLabels = TRACKING_STATUS_LABELS;

  constructor() {
    interval(5000).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.refresh());
  }

  ngOnInit(): void {
    if (this.trackingCode) this.search();
  }

  search(): void {
    if (this.loading()) return;
    const code = this.trackingCode.trim();
    this.publicLink.set('');
    this.shareMessage.set('');
    this.error.set('');
    this.summary.set(null);
    this.events.set([]);
    this.gpsHistory.set([]);
    this.gpsHistoryError.set('');
    this.searched.set(false);
    if (!code) {
      this.error.set('Veuillez saisir un code de suivi.');
      return;
    }
    this.loading.set(true);
    this.searched.set(true);
    this.trackingService.getSummaryByCode(code).pipe(
      switchMap(summary => this.trackingService.getHistory(summary.shipmentId)
        .pipe(map(events => ({ summary, events })))),
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading.set(false))
    ).subscribe({
      next: result => { this.summary.set(result.summary); this.events.set(result.events); this.loadGpsHistory(result.summary.shipmentId); },
      error: err => {
        if (err.status === 404) this.error.set('Aucun colis ne correspond à ce code.');
        else if (err.status === 401) this.error.set('Votre session a expiré.');
        else if (err.status === 403) this.error.set('Accès non autorisé.');
        else if (err.status === 503) this.error.set('Le service de suivi est temporairement indisponible.');
        else this.error.set('Impossible de récupérer les informations du colis.');
      }
    });
  }

  refresh(): void {
    const current = this.summary();
    if (!current || this.loading() || this.refreshing()) return;
    this.refreshing.set(true);
    forkJoin({summary: this.trackingService.getSummary(current.shipmentId),
      events: this.trackingService.getHistory(current.shipmentId)})
      .pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.refreshing.set(false)))
      .subscribe({
        next: result => {
          if (this.summary()?.shipmentId !== current.shipmentId) return;
          const newPosition = current.positionRecordedAt !== result.summary.positionRecordedAt;
          this.summary.set(result.summary);
          if (newPosition) this.loadGpsHistory(result.summary.shipmentId);
          this.events.set(result.events);
          this.error.set('');
        },
        error: () => { if (this.summary()?.shipmentId === current.shipmentId) this.error.set('Actualisation temporairement indisponible.'); }
      });
  }

  private loadGpsHistory(shipmentId: number): void {
    if (!this.authService.hasRole(['ADMIN'])) return;
    this.trackingService.getGpsHistory(shipmentId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: points => {
        if (this.summary()?.shipmentId === shipmentId) {
          this.gpsHistory.set(points);
          this.gpsHistoryError.set('');
        }
      },
      error: () => {
        if (this.summary()?.shipmentId === shipmentId) this.gpsHistoryError.set('Historique GPS indisponible. La position actuelle provient du résumé.');
      }
    });
  }
  share(): void {
    const shipment = this.summary();
    if (!shipment) return;
    this.trackingService.issuePublicToken(shipment.shipmentId)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: response => {
          if (this.summary()?.shipmentId !== shipment.shipmentId) return;
          this.publicLink.set(location.origin + '/track/' + response.token);
          this.shareMessage.set('Lien public créé.');
        },
        error: () => this.error.set('Impossible de générer le lien public.')
      });
  }

  async copyLink(input: HTMLInputElement): Promise<void> {
    input.select();
    try {
      if (navigator.clipboard && window.isSecureContext) {
        await navigator.clipboard.writeText(input.value);
        this.shareMessage.set('Lien copié.');
      } else {
        this.shareMessage.set('Lien sélectionné. Copiez-le avec Ctrl+C.');
      }
    } catch {
      this.shareMessage.set('Lien sélectionné. Copiez-le manuellement.');
    }
  }

  reset(): void {
    if (this.loading()) return;
    this.trackingCode = '';
    this.summary.set(null);
    this.events.set([]);
    this.gpsHistory.set([]);
    this.gpsHistoryError.set('');
    this.publicLink.set('');
    this.shareMessage.set('');
    this.error.set('');
    this.searched.set(false);
  }
}
