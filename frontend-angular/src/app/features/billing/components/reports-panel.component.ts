import { DatePipe, DecimalPipe, registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../../environments/environment';
import { AuthService } from '../../../core/services/auth.service';
import { BillingService } from '../services/billing.service';
import { DailyReport } from '../models/billing.model';

registerLocaleData(localeFr);

@Component({
  standalone: true,
  selector: 'app-reports-panel',
  imports: [DatePipe, DecimalPipe, FormsModule],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-3"><div><h2 class="text-lg font-bold text-slate-900">Rapports journaliers &amp; export CSV</h2><p class="mt-1 text-sm text-slate-500">Clôture de la veille à 00 h 05. Les chiffres du jour sont provisoires. Le taux de ponctualité porte sur les livraisons avec date prévue.</p></div><button type="button" (click)="generate()" [disabled]="generating()" class="rounded-xl bg-emsi px-4 py-2.5 text-sm font-semibold text-white hover:bg-emsi-dark disabled:opacity-50">{{ generating() ? 'Génération…' : 'Actualiser le rapport du jour' }}</button></div>
      @if (message()) { <p role="status" class="rounded-xl border border-emsi/15 bg-emsi-soft p-3 text-sm text-emsi">{{ message() }}</p> }
      @if (error()) { <p role="alert" class="rounded-xl border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">{{ error() }}</p> }
      @if (loading()) { <div class="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">@for (row of skeletonRows; track row) { <div class="h-44 animate-pulse rounded-2xl border border-slate-200 bg-slate-100"></div> }</div> }
      @else if (reports().length) { <div class="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">@for (report of reports(); track report.id) {
        <article class="rounded-2xl border border-slate-200 p-4"><div class="flex items-start justify-between gap-3"><div><p class="text-xs font-semibold uppercase tracking-wide text-slate-500">Rapport quotidien</p><h3 class="mt-1 font-bold text-slate-900">{{ report.reportDate | date:'dd MMMM yyyy':'':'fr' }}</h3></div><span class="rounded-full bg-emsi-soft px-2.5 py-1 text-xs font-bold text-emsi">{{ report.currency || 'MAD' }}</span></div>
          <div class="mt-4 grid grid-cols-2 gap-3"><div class="rounded-xl bg-slate-50 p-3"><p class="text-xs text-slate-500">{{ report.failedCount == null ? 'Ancien calcul sur factures' : 'Livrées / actives' }}</p><p class="mt-1 font-bold text-slate-900">{{ report.deliveredCount }} / {{ report.totalShipments }}</p></div><div class="rounded-xl bg-slate-50 p-3"><p class="text-xs text-slate-500">Retards signalés ou livrées en retard</p><p class="mt-1 font-bold text-slate-900">{{ report.delayedCount }}</p></div><div class="rounded-xl bg-slate-50 p-3"><p class="text-xs text-slate-500">Livrées à l’heure</p><p class="mt-1 font-bold text-slate-900">@if (report.datedDeliveries) { {{ report.onTimeRatePercent | number:'1.0-1' }} % } @else { — }</p></div><div class="rounded-xl bg-slate-50 p-3"><p class="text-xs text-slate-500">Échecs</p><p class="mt-1 font-bold text-slate-900">{{ report.failedCount ?? '—' }}</p></div><div class="rounded-xl bg-slate-50 p-3"><p class="text-xs text-slate-500">Revenu</p><p class="mt-1 font-bold text-slate-900">{{ report.totalRevenue | number:'1.2-2' }} MAD</p></div></div>
          <button type="button" (click)="download(report)" class="mt-4 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm font-semibold text-slate-700 hover:border-emsi hover:text-emsi">Télécharger le CSV</button>
        </article>
      }</div> }
      @else { <div class="rounded-2xl border border-dashed border-slate-300 p-9 text-center"><p class="font-semibold text-slate-700">Aucun rapport journalier disponible</p><p class="mt-1 text-sm text-slate-500">Générez le rapport du jour pour préparer son export.</p></div> }

      @if (!isProduction) {
        <section class="rounded-2xl border border-slate-200 bg-slate-50 p-4 sm:p-5">
          <div class="flex items-start gap-3"><span class="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-emsi text-xs font-bold text-white">DEV</span><div><h3 class="font-bold text-slate-900">Test de notification de paiement (développement)</h3><p class="mt-1 text-sm text-slate-500">Outil réservé à l'environnement de développement pour valider une facture à 0 MAD.</p></div></div>
          <div class="mt-4 flex flex-col gap-3 sm:flex-row sm:items-end"><label class="text-xs font-semibold text-slate-600">Identifiant de facture<input [(ngModel)]="invoiceId" type="number" min="1" class="mt-1 block w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm sm:w-56" /></label><button type="button" (click)="simulateWebhook()" [disabled]="!isAdmin() || webhookLoading() || !invoiceId" class="rounded-xl bg-slate-900 px-4 py-2.5 text-sm font-semibold text-white hover:bg-emsi disabled:cursor-not-allowed disabled:opacity-40">{{ webhookLoading() ? 'Validation…' : 'Tester la confirmation · 0 MAD' }}</button></div>
          @if (!isAdmin()) { <p class="mt-2 text-xs text-amber-700">Cette action requiert un compte administrateur.</p> }
        </section>
      }
    </div>
  `
})
export class ReportsPanelComponent implements OnInit {
  private readonly billing = inject(BillingService);
  private readonly auth = inject(AuthService);
  readonly isProduction = environment.production;
  readonly reports = signal<DailyReport[]>([]);
  readonly loading = signal(true);
  readonly generating = signal(false);
  readonly webhookLoading = signal(false);
  readonly message = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  invoiceId: number | null = null;
  readonly isAdmin = () => this.auth.userRole() === 'ADMIN';
  readonly skeletonRows = [1, 2, 3];
  ngOnInit(): void { this.load(); }
  load(): void { this.loading.set(true); this.billing.getReports().subscribe({ next: (rows) => { this.reports.set(rows); this.loading.set(false); }, error: () => { this.loading.set(false); this.error.set('Impossible de charger les rapports journaliers.'); } }); }
  generate(): void {
    this.generating.set(true); this.error.set(null); this.message.set(null);
    this.billing.triggerReport().subscribe({ next: (report) => { this.message.set(`Rapport du ${report.reportDate} prêt à télécharger.`); this.generating.set(false); this.load(); }, error: () => { this.error.set('La génération du rapport journalier a échoué.'); this.generating.set(false); } });
  }
  download(report: DailyReport): void { this.error.set(null); this.billing.downloadReport(report.id).subscribe({ next: (blob) => this.save(blob, `rapport-journalier-${report.reportDate}.csv`), error: () => this.error.set('Le téléchargement CSV a échoué.') }); }
  simulateWebhook(): void {
    if (!this.invoiceId || !this.isAdmin()) return;
    this.webhookLoading.set(true); this.error.set(null); this.message.set(null);
    this.billing.simulatePayment(Number(this.invoiceId)).subscribe({ next: () => { this.message.set('Webhook HMAC-SHA256 signé et accepté · paiement sandbox de 0 MAD.'); this.webhookLoading.set(false); }, error: () => { this.error.set('La simulation du webhook a échoué. Vérifiez le rôle ADMIN et l’identifiant de facture.'); this.webhookLoading.set(false); } });
  }
  private save(blob: Blob, filename: string): void { const url = URL.createObjectURL(blob); const link = document.createElement('a'); link.href = url; link.download = filename; link.click(); URL.revokeObjectURL(url); }
}
