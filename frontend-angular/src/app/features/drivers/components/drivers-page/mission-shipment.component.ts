import { DatePipe } from '@angular/common';
import { Component, inject, input } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, of, switchMap } from 'rxjs';
import { ShipmentService } from '../../../shipments/services/shipment.service';
import { TRACKING_STATUS_LABELS } from '../../../tracking/models/tracking.model';

@Component({
  selector: 'app-mission-shipment',
  imports: [DatePipe, RouterLink],
  template: `
    @if (shipment(); as parcel) {
      <div class="space-y-3 border-y border-slate-100 py-4 text-sm">
        <div class="flex flex-wrap items-center gap-2 text-xs font-semibold text-slate-600">
          <span>{{ labels[parcel.status] }}</span>
          @if (parcel.paymentMode === 'COD' && (parcel.codStatus ? parcel.codStatus === 'PAID' : parcel.paymentStatus === 'PAID')) {
            <span class="rounded-md bg-emerald-100 px-2 py-1 text-emerald-800">Déjà payé en ligne — ne rien encaisser</span>
          } @else if (parcel.paymentMode === 'COD' && parcel.codAmount) {
            <span class="rounded-md bg-amber-100 px-2 py-1 text-amber-900">COD à encaisser : {{ parcel.codAmount }} MAD</span>
          }
          @if (parcel.priority === 'EXPRESS') {
            <span class="rounded-md bg-amber-100 px-2 py-1 text-amber-900">Express</span>
          }
          @if (parcel.estimatedDelivery) {
            <span>Livraison prévue le {{ parcel.estimatedDelivery | date:'dd/MM/yyyy' }}</span>
          }
        </div>
        <dl class="space-y-3 border-l-2 border-emsi/30 pl-3">
          <div>
            <dt class="text-xs text-slate-600">Départ</dt>
            <dd>{{ parcel.originAddress }}</dd>
          </div>
          <div>
            <dt class="text-xs text-slate-600">Destination</dt>
            <dd class="font-semibold">{{ parcel.destinationAddress }}</dd>
          </div>
        </dl>
        @for (item of parcel.parcels; track item.id) {
          <p>Article {{ $index + 1 }} · {{ item.weightKg }} kg · {{ item.volumeM3 }} m³
            @if (item.fragile) { <strong class="text-amber-800"> · Fragile</strong> }
          </p>
        }
        <a routerLink="/tracking" [queryParams]="{ code: parcel.trackingCode }"
           class="inline-flex min-h-11 items-center font-semibold text-emsi hover:underline">
          Suivre {{ parcel.trackingCode }} →
        </a>
      </div>
    } @else if (shipment() === null) {
      <p class="text-sm text-amber-800">Adresse indisponible. Actualisez les missions pour réessayer.</p>
    } @else {
      <p class="text-sm text-slate-600" role="status">Chargement de l’adresse…</p>
    }
  `
})
export class MissionShipmentComponent {
  readonly shipmentId = input.required<number>();
  readonly labels = TRACKING_STATUS_LABELS;
  private readonly service = inject(ShipmentService);
  readonly shipment = toSignal(toObservable(this.shipmentId).pipe(
    switchMap(id => this.service.getShipmentById(id).pipe(catchError(() => of(null))))
  ));
}
