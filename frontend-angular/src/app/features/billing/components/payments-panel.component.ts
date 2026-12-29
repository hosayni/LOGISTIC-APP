import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { ConfirmDialogService } from '../../../core/services/confirm-dialog.service';
import { ToastService } from '../../../core/services/toast.service';
import { SimulatedPayment } from '../models/billing.model';
import { BillingService } from '../services/billing.service';

@Component({
  standalone: true,
  selector: 'app-payments-panel',
  imports: [DatePipe, DecimalPipe, RouterLink],
  template: `
    <div class="space-y-5">
      <div class="rounded-xl border border-amber-300 bg-amber-50 px-4 py-3 text-xs text-amber-950">
        <strong>MODE SIMULATION — aucun argent réel.</strong> Historique des règlements simulés (frais de port, liens COD et factures).
      </div>

      <div class="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 class="text-lg font-bold text-slate-900">Paiements simulés</h2>
          <p class="mt-0.5 text-sm text-slate-500">Suivez les paiements confirmés, les liens destinataires et les remboursements.</p>
        </div>
        <button type="button" (click)="load()" class="rounded-xl border border-slate-300 px-3 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 cursor-pointer">
          Actualiser
        </button>
      </div>

      @if (error()) {
        <div role="alert" class="flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">
          <span>{{ error() }}</span>
          <button type="button" (click)="load()" class="text-xs font-semibold underline cursor-pointer">Réessayer</button>
        </div>
      }

      <div class="overflow-x-auto rounded-xl border border-slate-200">
        <table class="min-w-[820px] w-full text-left text-sm">
          <thead class="bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th class="px-4 py-3">Expédition / Réf.</th>
              <th class="px-4 py-3">Type</th>
              <th class="px-4 py-3">Payeur</th>
              <th class="px-4 py-3 text-right">Montant</th>
              <th class="px-4 py-3">Statut</th>
              <th class="px-4 py-3">Date</th>
              <th class="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody>
            @if (loading()) {
              @for (r of [1, 2, 3]; track r) {
                <tr class="border-t"><td colspan="7" class="px-4 py-3"><div class="h-5 animate-pulse rounded bg-slate-100"></div></td></tr>
              }
            } @else {
              @for (pay of payments(); track pay.id) {
                <tr class="border-t border-slate-100 hover:bg-slate-50/60">
                  <td class="px-4 py-3">
                    <div class="font-mono font-semibold text-slate-900">{{ pay.trackingCode || ('#' + pay.shipmentId) }}</div>
                    @if (pay.providerReference) {
                      <div class="text-[11px] font-mono text-slate-400">{{ pay.providerReference }}</div>
                    }
                  </td>
                  <td class="px-4 py-3 text-slate-600">{{ purposeLabel(pay.purpose) }}</td>
                  <td class="px-4 py-3 text-slate-600">{{ pay.payerType === 'RECIPIENT' ? 'Destinataire' : 'Expéditeur' }}</td>
                  <td class="px-4 py-3 text-right font-semibold tabular-nums text-slate-900">{{ pay.amount | number:'1.2-2' }} {{ pay.currency }}</td>
                  <td class="px-4 py-3">
                    <span class="rounded-full border px-2.5 py-0.5 text-xs font-semibold" [class]="statusClass(pay.status)">
                      {{ statusLabel(pay.status) }}
                    </span>
                  </td>
                  <td class="px-4 py-3 text-xs text-slate-500">{{ (pay.paidAt || pay.createdAt) | date:'dd/MM/yyyy HH:mm' }}</td>
                  <td class="px-4 py-3 text-right space-x-1.5 whitespace-nowrap">
                    @if (pay.status === 'PENDING' || pay.status === 'FAILED') {
                      <a [routerLink]="['/billing/pay', pay.id]" class="inline-block rounded-lg bg-emsi px-2.5 py-1 text-xs font-semibold text-white hover:bg-emsi-dark">
                        Ouvrir
                      </a>
                    }
                    @if (pay.publicToken) {
                      <a [routerLink]="['/pay', pay.publicToken]" target="_blank" rel="noopener" class="inline-block rounded-lg border border-slate-300 px-2.5 py-1 text-xs font-semibold text-slate-700 hover:bg-slate-100">
                        Lien client
                      </a>
                    }
                    @if (pay.status === 'PAID' && isAdmin()) {
                      <button type="button" (click)="refund(pay)" [disabled]="busyId() === pay.id"
                        class="rounded-lg border border-rose-200 bg-rose-50 px-2.5 py-1 text-xs font-semibold text-rose-700 hover:bg-rose-100 disabled:opacity-50 cursor-pointer">
                        Rembourser
                      </button>
                    }
                  </td>
                </tr>
              } @empty {
                <tr><td colspan="7" class="px-4 py-10 text-center text-sm text-slate-500">Aucun paiement simulé enregistré.</td></tr>
              }
            }
          </tbody>
        </table>
      </div>
    </div>
  `
})
export class PaymentsPanelComponent implements OnInit {
  private readonly billing = inject(BillingService);
  private readonly auth = inject(AuthService);
  private readonly confirm = inject(ConfirmDialogService);
  private readonly toast = inject(ToastService);

  readonly isAdmin = () => this.auth.userRole() === 'ADMIN';
  readonly payments = signal<SimulatedPayment[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly busyId = signal<number | null>(null);

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    this.billing.getPayments().subscribe({
      next: (rows) => { this.payments.set(rows); this.loading.set(false); },
      error: () => { this.error.set('Impossible de charger les paiements simulés.'); this.loading.set(false); }
    });
  }

  async refund(pay: SimulatedPayment): Promise<void> {
    const ok = await this.confirm.confirm({
      title: `Rembourser ${pay.trackingCode || '#' + pay.shipmentId} ?`,
      message: `Le paiement simulé de ${pay.amount} ${pay.currency} passera au statut Remboursé.`,
      confirmLabel: 'Confirmer le remboursement',
      cancelLabel: 'Annuler',
      variant: 'danger'
    });
    if (!ok) return;
    this.busyId.set(pay.id);
    this.billing.refundPayment(pay.id).subscribe({
      next: () => {
        this.busyId.set(null);
        this.toast.success('Paiement simulé remboursé.');
        this.load();
      },
      error: (err) => {
        this.busyId.set(null);
        this.toast.error(err?.error?.message ?? 'Remboursement impossible.');
      }
    });
  }

  purposeLabel(purpose: string): string {
    return ({ SHIPPING_FEE: 'Frais de port', COD: 'COD en ligne', INVOICE: 'Facture' } as Record<string, string>)[purpose] ?? purpose;
  }

  statusLabel(status: string): string {
    return ({ PENDING: 'En attente', PAID: 'Payé', FAILED: 'Échoué', EXPIRED: 'Expiré', REFUNDED: 'Remboursé' } as Record<string, string>)[status] ?? status;
  }

  statusClass(status: string): string {
    return status === 'PAID' ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
      : status === 'FAILED' ? 'border-rose-200 bg-rose-50 text-rose-700'
      : status === 'EXPIRED' ? 'border-amber-200 bg-amber-50 text-amber-800'
      : status === 'REFUNDED' ? 'border-slate-300 bg-slate-100 text-slate-700'
      : 'border-sky-200 bg-sky-50 text-sky-700';
  }
}
