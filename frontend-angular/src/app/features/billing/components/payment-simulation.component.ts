import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BillingService } from '../services/billing.service';
import { PublicSimulatedPayment, SimulatedPayment } from '../models/billing.model';

@Component({
  standalone: true,
  selector: 'app-payment-simulation',
  imports: [DatePipe, DecimalPipe, RouterLink],
  template: `
    <div class="mx-auto max-w-xl px-4 py-8 space-y-5">
      <div class="rounded-2xl border-2 border-amber-400 bg-amber-50 p-4 text-amber-950 shadow-sm" role="alert">
        <p class="text-sm font-bold uppercase tracking-wide">MODE SIMULATION — aucun argent réel</p>
        <p class="mt-1 text-xs leading-relaxed">
          Cette page simule un règlement en ligne à des fins de démonstration et de test. Aucune carte bancaire n'est demandée et aucun montant réel n'est débité.
        </p>
      </div>

      @if (loading()) {
        <div class="rounded-2xl border border-slate-200 bg-white p-8 space-y-4 animate-pulse">
          <div class="h-6 w-48 rounded bg-slate-200"></div>
          <div class="h-12 w-36 rounded bg-slate-100"></div>
          <div class="h-10 w-full rounded bg-slate-100"></div>
        </div>
      } @else if (error()) {
        <div class="rounded-2xl border border-rose-200 bg-rose-50 p-6 text-center space-y-3">
          <p class="text-sm font-semibold text-rose-800">{{ error() }}</p>
          @if (!isPublicMode()) {
            <a routerLink="/shipments" class="inline-flex rounded-xl border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700">Retour aux expéditions</a>
          }
        </div>
      } @else if (display(); as p) {
        <section class="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm space-y-5">
          <header class="flex flex-wrap items-start justify-between gap-3 border-b border-slate-100 pb-4">
            <div>
              <p class="text-xs font-semibold uppercase tracking-wider text-emsi">Règlement en ligne simulé</p>
              <h1 class="mt-1 text-2xl font-bold text-slate-900">
                {{ p.trackingCode || 'Paiement expédition' }}
              </h1>
              <p class="mt-1 text-xs text-slate-500">
                {{ purposeLabel(p.purpose) }} · {{ p.payerType === 'RECIPIENT' ? 'Destinataire' : 'Expéditeur' }}
              </p>
            </div>
            <span class="rounded-full border px-3 py-1 text-xs font-semibold" [class]="statusClass(p.status)">
              {{ statusLabel(p.status) }}
            </span>
          </header>

          <div class="rounded-xl bg-slate-50 p-5 text-center border border-slate-100">
            <p class="text-xs font-medium uppercase tracking-wide text-slate-500">Montant calculé par le serveur</p>
            <p class="mt-2 text-4xl font-bold tabular-nums text-slate-900">
              {{ p.amount | number:'1.2-2' }} <span class="text-lg font-semibold text-slate-500">{{ p.currency }}</span>
            </p>
            @if (p.expiresAt && p.status === 'PENDING') {
              <p class="mt-2 text-xs text-slate-500">Valable jusqu'au {{ p.expiresAt | date:'dd/MM/yyyy HH:mm' }}</p>
            }
          </div>

          @if (p.status === 'PENDING') {
            <div class="space-y-3 pt-1">
              <p class="text-center text-xs text-slate-500">Choisissez le résultat à simuler (sans aucune donnée bancaire) :</p>
              <div class="grid gap-3 sm:grid-cols-2">
                <button type="button" (click)="simulate(true)" [disabled]="submitting()"
                  class="rounded-xl bg-emerald-700 px-4 py-3 text-sm font-semibold text-white hover:bg-emerald-800 disabled:opacity-50 cursor-pointer">
                  {{ submitting() ? 'Traitement…' : 'Simuler un succès' }}
                </button>
                <button type="button" (click)="simulate(false)" [disabled]="submitting()"
                  class="rounded-xl border border-rose-300 bg-rose-50 px-4 py-3 text-sm font-semibold text-rose-800 hover:bg-rose-100 disabled:opacity-50 cursor-pointer">
                  Simuler un échec
                </button>
              </div>
            </div>
          } @else if (p.status === 'PAID') {
            <div class="rounded-xl border border-emerald-200 bg-emerald-50 p-4 space-y-2 text-sm text-emerald-900">
              <p class="font-bold">Reçu de paiement simulé confirmé</p>
              <p class="text-xs">Référence : <span class="font-mono font-semibold">{{ p.providerReference }}</span></p>
              @if (p.paidAt) {
                <p class="text-xs">Date : {{ p.paidAt | date:'dd/MM/yyyy HH:mm:ss' }}</p>
              }
              <p class="text-xs text-emerald-800">Aucun argent réel n'a été débité. L'expédition a été marquée comme réglée.</p>
            </div>
          } @else if (p.status === 'FAILED') {
            <div class="space-y-3">
              <div class="rounded-xl border border-rose-200 bg-rose-50 p-4 text-xs text-rose-800">
                <p class="font-semibold">Échec simulé enregistré</p>
                <p class="mt-1">Référence : <span class="font-mono">{{ p.providerReference }}</span>. Vous pouvez retenter la simulation.</p>
              </div>
              <div class="grid gap-3 sm:grid-cols-2">
                <button type="button" (click)="simulate(true)" [disabled]="submitting()"
                  class="rounded-xl bg-emerald-700 px-4 py-3 text-sm font-semibold text-white hover:bg-emerald-800 disabled:opacity-50 cursor-pointer">
                  Simuler un succès
                </button>
                <button type="button" (click)="simulate(false)" [disabled]="submitting()"
                  class="rounded-xl border border-rose-300 bg-rose-50 px-4 py-3 text-sm font-semibold text-rose-800 hover:bg-rose-100 disabled:opacity-50 cursor-pointer">
                  Simuler un échec
                </button>
              </div>
            </div>
          } @else if (p.status === 'EXPIRED') {
            <div class="rounded-xl border border-amber-200 bg-amber-50 p-4 text-xs text-amber-900">
              Ce lien de paiement a expiré. Demandez un nouveau lien à l'expéditeur.
            </div>
          } @else if (p.status === 'REFUNDED') {
            <div class="rounded-xl border border-slate-200 bg-slate-100 p-4 text-xs text-slate-700">
              Ce paiement simulé a été remboursé par un administrateur.
            </div>
          }

          @if (!isPublicMode()) {
            <div class="flex flex-wrap justify-between gap-2 border-t border-slate-100 pt-4">
              <a routerLink="/shipments" class="text-xs font-semibold text-slate-600 hover:text-emsi">&larr; Retour aux expéditions</a>
              <a routerLink="/billing" class="text-xs font-semibold text-emsi hover:underline">Voir l'historique des paiements &rarr;</a>
            </div>
          }
        </section>
      }
    </div>
  `
})
export class PaymentSimulationComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly billing = inject(BillingService);

  readonly isPublicMode = signal(false);
  readonly loading = signal(true);
  readonly submitting = signal(false);
  readonly error = signal<string | null>(null);
  readonly authPayment = signal<SimulatedPayment | null>(null);
  readonly publicPayment = signal<PublicSimulatedPayment | null>(null);

  readonly display = computed(() => this.isPublicMode() ? this.publicPayment() : this.authPayment());

  private token = '';
  private paymentId = 0;

  ngOnInit(): void {
    const token = this.route.snapshot.paramMap.get('token');
    const idParam = this.route.snapshot.paramMap.get('id');
    if (token) {
      this.isPublicMode.set(true);
      this.token = token;
      this.loadPublic();
    } else if (idParam) {
      this.isPublicMode.set(false);
      this.paymentId = Number(idParam);
      this.loadAuth();
    } else {
      this.error.set('Lien de paiement invalide.');
      this.loading.set(false);
    }
  }

  private loadPublic(): void {
    this.loading.set(true);
    this.error.set(null);
    this.billing.getPublicPayment(this.token).subscribe({
      next: (data) => { this.publicPayment.set(data); this.loading.set(false); },
      error: (err) => { this.error.set(err?.error?.message ?? 'Lien de paiement introuvable ou expiré.'); this.loading.set(false); }
    });
  }

  private loadAuth(): void {
    this.loading.set(true);
    this.error.set(null);
    this.billing.getPaymentById(this.paymentId).subscribe({
      next: (data) => { this.authPayment.set(data); this.loading.set(false); },
      error: (err) => { this.error.set(err?.error?.message ?? 'Paiement introuvable.'); this.loading.set(false); }
    });
  }

  simulate(succeed: boolean): void {
    if (this.submitting()) return;
    this.submitting.set(true);
    this.error.set(null);
    if (this.isPublicMode()) {
      this.billing.simulatePublicPaymentOutcome(this.token, succeed).subscribe({
        next: (updated) => { this.publicPayment.set(updated); this.submitting.set(false); },
        error: (err) => { this.error.set(err?.error?.message ?? 'La simulation a échoué.'); this.submitting.set(false); }
      });
    } else {
      this.billing.simulatePaymentOutcome(this.paymentId, succeed).subscribe({
        next: (updated) => { this.authPayment.set(updated); this.submitting.set(false); },
        error: (err) => { this.error.set(err?.error?.message ?? 'La simulation a échoué.'); this.submitting.set(false); }
      });
    }
  }

  purposeLabel(purpose: string): string {
    return ({ SHIPPING_FEE: 'Frais de transport', COD: 'Paiement à la livraison (COD)', INVOICE: 'Règlement facture' } as Record<string, string>)[purpose] ?? purpose;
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
