import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';

type Invoice = {
  id: number;
  invoiceNumber: string;
  clientId: number;
  shipmentId: number;
  amount: number;
  currency: string;
  status: string;
  documentType?: string;
};
type Report = {
  id: number;
  reportDate: string;
  totalShipments: number;
  deliveredCount: number;
  delayedCount: number;
  onTimeRatePercent: number;
  totalRevenue: number;
  currency?: string;
};
type OverdueInvoice = {
  id: number;
  invoiceNumber: string;
  amount: number;
  currency: string;
  daysOverdue: number;
};
type Remittance = {
  batchNumber: string;
  grossCodCollected: number;
  totalDeliveryFees: number;
  totalRtoFees: number;
  netPayoutAmount: number;
  status: string;
};

@Component({
  standalone: true,
  selector: 'app-billing-page',
  imports: [CommonModule, ReactiveFormsModule],
  template: `
    <section class="space-y-6">
      <header>
        <p class="text-sm font-semibold text-indigo-600">FACTURATION & ANALYSE</p>
        <h1 class="text-3xl font-bold text-slate-900">Facturation</h1>
        <p class="text-slate-500">Tarifs, factures, virements et rapprochement COD</p>
      </header>

      <div class="grid gap-6 xl:grid-cols-2">
        <article class="rounded-2xl border bg-white p-6 shadow-sm">
          <h2 class="mb-4 text-xl font-semibold">Simulateur de frais</h2>
          <form [formGroup]="form" (ngSubmit)="calculate()" class="grid grid-cols-2 gap-4">
            <label class="text-sm">Poids (kg)<input class="mt-1 w-full rounded-lg border p-2" type="number" formControlName="weightKg" /></label>
            <label class="text-sm">Volume (m³)<input class="mt-1 w-full rounded-lg border p-2" type="number" formControlName="volumeM3" /></label>
            <label class="text-sm">Distance (km)<input class="mt-1 w-full rounded-lg border p-2" type="number" formControlName="distanceKm" /></label>
            <label class="text-sm">Priorité<select class="mt-1 w-full rounded-lg border p-2" formControlName="priority"><option>STANDARD</option><option>EXPRESS</option></select></label>
            <button class="col-span-2 rounded-lg bg-indigo-600 p-3 font-semibold text-white">Calculer le tarif</button>
          </form>
          <p *ngIf="quote !== null" class="mt-4 text-xl font-bold text-indigo-700">{{ quote | number: '1.2-2' }} MAD</p>
        </article>

        <article class="rounded-2xl border bg-white p-6 shadow-sm">
          <div class="mb-4 flex items-center justify-between">
            <h2 class="text-xl font-semibold">Factures</h2>
            <button (click)="loadInvoices()" class="text-sm text-indigo-600">Actualiser</button>
          </div>
          <div class="overflow-x-auto">
            <table class="w-full text-left text-sm">
              <thead class="text-slate-500"><tr><th class="p-2">N°</th><th>Client</th><th>Montant</th><th>Statut</th><th>Actions</th></tr></thead>
              <tbody>
                <tr *ngFor="let invoice of invoices" class="border-t align-top">
                  <td class="p-2">{{ invoice.invoiceNumber }}</td><td>{{ invoice.clientId }}</td>
                  <td>{{ invoice.amount | number: '1.2-2' }} {{ invoice.currency }}</td><td>{{ invoice.status }}</td>
                  <td class="min-w-64 space-y-2 py-2">
                    <div class="flex flex-wrap gap-2">
                      <button *ngIf="invoice.status === 'ISSUED' || invoice.status === 'PAID'" (click)="downloadInvoice(invoice)" class="rounded bg-indigo-50 px-2 py-1 text-indigo-700">Télécharger Facture PDF</button>
                      <button *ngIf="invoice.status === 'ISSUED' || invoice.status === 'PAID'" (click)="createCreditNote(invoice.id)" class="rounded bg-amber-50 px-2 py-1 text-amber-800">Créer un Avoir</button>
                      <button *ngIf="invoice.status === 'ISSUED'" (click)="simulatePayment(invoice.id)" class="rounded bg-emerald-50 px-2 py-1 text-emerald-700">Simuler Paiement Webhook (Sandbox)</button>
                    </div>
                    <label *ngIf="invoice.status === 'ISSUED'" class="block text-xs text-slate-600">
                      Uploader Reçu Virement
                      <input class="mt-1 block max-w-56 text-xs" type="file" accept="application/pdf,image/*" (change)="uploadProof($event, invoice.id)" />
                    </label>
                  </td>
                </tr>
              </tbody>
            </table>
            <p *ngIf="!invoices.length" class="p-4 text-slate-500">Aucune facture à afficher.</p>
          </div>
        </article>
      </div>

      <article class="rounded-2xl border bg-white p-6 shadow-sm">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div><h2 class="text-xl font-semibold">Relances dunning</h2><p class="text-sm text-slate-500">Factures échues non contestées, classées par ancienneté</p></div>
          <button (click)="loadOverdue()" class="rounded-lg border px-4 py-2">Actualiser les échéances</button>
        </div>
        <div class="mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <div *ngFor="let band of overdueBands" class="rounded-xl bg-slate-50 p-4">
            <h3 class="font-semibold">{{ band.label }} jours ({{ band.rows.length }})</h3>
            <p *ngFor="let item of band.rows" class="mt-2 text-sm">{{ item.invoiceNumber }} · {{ item.daysOverdue }} j · {{ item.amount }} {{ item.currency }}</p>
            <p *ngIf="!band.rows.length" class="mt-2 text-sm text-slate-400">Aucune facture</p>
          </div>
        </div>
      </article>

      <article class="rounded-2xl border bg-white p-6 shadow-sm">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div><h2 class="text-xl font-semibold">Rapports quotidiens</h2><p class="text-sm text-slate-500">Synthèse journalière et export CSV</p></div>
          <button (click)="generate()" class="rounded-lg bg-indigo-600 px-4 py-2 font-semibold text-white">Générer le rapport maintenant</button>
        </div>
        <div *ngIf="reports.length" class="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div *ngFor="let report of reports" class="rounded-xl bg-slate-50 p-4">
            <p class="text-xs text-slate-500">{{ report.reportDate }} · {{ report.currency || 'MAD' }}</p>
            <p class="mt-2 text-sm">Livraisons</p><strong class="text-2xl">{{ report.deliveredCount }} / {{ report.totalShipments }}</strong>
            <p class="mt-2 text-sm">Retards <b>{{ report.delayedCount }}</b></p><p class="text-sm">À l'heure <b>{{ report.onTimeRatePercent }}%</b></p>
            <p class="text-sm">CA <b>{{ report.totalRevenue | number: '1.2-2' }} {{ report.currency || 'MAD' }}</b></p>
            <button (click)="downloadReport(report.id)" class="mt-3 text-sm font-semibold text-indigo-600">Télécharger CSV</button>
          </div>
        </div>
        <p *ngIf="!reports.length" class="mt-5 text-slate-500">Aucun rapport. Lancez une génération pour créer le premier export.</p>
      </article>

      <article class="rounded-2xl border bg-white p-6 shadow-sm">
        <div class="flex flex-wrap items-center justify-between gap-3">
          <div><h2 class="text-xl font-semibold">Réconciliation COD</h2><p class="text-sm text-slate-500">Rapprocher les encaissements déposés par numéro de suivi</p></div>
          <button (click)="codOpen = !codOpen" class="rounded-lg border px-4 py-2">{{ codOpen ? 'Fermer' : 'Ouvrir l’onglet COD' }}</button>
        </div>
        <div *ngIf="codOpen" class="mt-5 grid gap-5 lg:grid-cols-2">
          <form [formGroup]="codForm" (ngSubmit)="generateRemittance()" class="grid gap-3 sm:grid-cols-2">
            <label class="text-sm">ID marchand<input class="mt-1 w-full rounded border p-2" type="number" formControlName="merchantId" /></label>
            <label class="text-sm">N° de lot<input class="mt-1 w-full rounded border p-2" formControlName="batchNumber" /></label>
            <label class="text-sm sm:col-span-2">RIB (24 chiffres)<input class="mt-1 w-full rounded border p-2" maxlength="24" formControlName="bankRib24" /></label>
            <label class="text-sm sm:col-span-2">N° de suivi<input class="mt-1 w-full rounded border p-2" formControlName="trackingNumber" /></label>
            <label class="text-sm">Frais de livraison<input class="mt-1 w-full rounded border p-2" type="number" formControlName="deliveryFee" /></label>
            <label class="text-sm">Frais RTO<input class="mt-1 w-full rounded border p-2" type="number" formControlName="rtoFee" /></label>
            <button class="rounded-lg bg-indigo-600 p-3 font-semibold text-white sm:col-span-2">Générer le rapprochement COD</button>
          </form>
          <div *ngIf="remittance" class="rounded-xl bg-emerald-50 p-4 text-sm">
            <h3 class="font-semibold">Lot {{ remittance.batchNumber }} · {{ remittance.status }}</h3>
            <p class="mt-2">COD brut : {{ remittance.grossCodCollected | number: '1.2-2' }} MAD</p>
            <p>Frais livraison : {{ remittance.totalDeliveryFees | number: '1.2-2' }} MAD</p>
            <p>Frais RTO : {{ remittance.totalRtoFees | number: '1.2-2' }} MAD</p>
            <p class="mt-2 font-bold">Net à verser : {{ remittance.netPayoutAmount | number: '1.2-2' }} MAD</p>
          </div>
        </div>
      </article>
      <p *ngIf="message" class="rounded-lg bg-indigo-50 p-3 text-sm text-indigo-800">{{ message }}</p>
    </section>
  `,
})
export class BillingPageComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly api = environment.apiUrl;
  private readonly fb = inject(FormBuilder);
  invoices: Invoice[] = [];
  reports: Report[] = [];
  quote: number | null = null;
  message = '';
  codOpen = false;
  remittance: Remittance | null = null;
  overdueBands: { label: string; rows: OverdueInvoice[] }[] = [
    { label: '0–30', rows: [] }, { label: '31–60', rows: [] }, { label: '61–90', rows: [] }, { label: '90+', rows: [] },
  ];
  form = this.fb.group({
    weightKg: [1, [Validators.required, Validators.min(0)]],
    volumeM3: [1, [Validators.required, Validators.min(0)]],
    distanceKm: [10, [Validators.required, Validators.min(0)]],
    priority: ['STANDARD', Validators.required],
  });
  codForm = this.fb.group({
    merchantId: [1, [Validators.required, Validators.min(1)]],
    batchNumber: ['REM-' + new Date().getFullYear() + '-01', Validators.required],
    bankRib24: ['', [Validators.required, Validators.pattern(/^\d{24}$/)]],
    trackingNumber: ['', Validators.required],
    deliveryFee: [0, [Validators.required, Validators.min(0)]],
    rtoFee: [0, [Validators.required, Validators.min(0)]],
  });

  ngOnInit() { this.loadInvoices(); this.loadReports(); this.loadOverdue(); }
  loadInvoices() {
    this.http.get<Invoice[]>(this.api + '/invoices').subscribe({ next: (rows) => (this.invoices = rows), error: () => (this.message = 'Service factures indisponible') });
  }
  loadReports() {
    this.http.get<Report[]>(this.api + '/reports/daily').subscribe({ next: (rows) => (this.reports = rows), error: () => (this.reports = []) });
  }
  loadOverdue() {
    this.http.get<Record<string, OverdueInvoice[]>>(this.api + '/billing/dunning/overdue').subscribe({
      next: (data) => (this.overdueBands = [
        { label: '0–30', rows: data['0-30'] || [] }, { label: '31–60', rows: data['31-60'] || [] },
        { label: '61–90', rows: data['61-90'] || [] }, { label: '90+', rows: data['90+'] || [] },
      ]), error: () => (this.message = 'Relances indisponibles'),
    });
  }
  calculate() {
    if (this.form.invalid) return;
    this.http.post<{ amount: number }>(this.api + '/billing/calculate', this.form.getRawValue()).subscribe({
      next: (result) => (this.quote = result.amount), error: () => (this.message = 'Calcul impossible'),
    });
  }
  downloadInvoice(invoice: Invoice) {
    firstValueFrom(this.http.get(this.api + '/invoices/' + invoice.id + '/pdf', { responseType: 'blob' }))
      .then((blob) => this.saveBlob(blob, invoice.invoiceNumber + '.pdf'))
      .catch(() => (this.message = 'Téléchargement PDF impossible'));
  }
  createCreditNote(id: number) {
    this.http.post<Invoice>(this.api + '/invoices/' + id + '/credit-note', {}).subscribe({
      next: (credit) => { this.message = 'Avoir ' + credit.invoiceNumber + ' créé.'; this.loadInvoices(); }, error: () => (this.message = 'Création de l’avoir impossible'),
    });
  }
  uploadProof(event: Event, id: number) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    const body = new FormData(); body.append('file', file);
    this.http.post(this.api + '/invoices/' + id + '/bank-transfer-proof', body).subscribe({
      next: () => (this.message = 'Reçu de virement archivé dans MinIO.'), error: () => (this.message = 'Upload du reçu impossible'),
    });
    input.value = '';
  }
  simulatePayment(id: number) {
    this.http.post(this.api + '/billing/sandbox/simulate-payment/' + id, {}).subscribe({
      next: () => { this.message = 'Paiement sandbox de 0 MAD accepté.'; this.loadInvoices(); }, error: () => (this.message = 'Simulation sandbox impossible'),
    });
  }
  generateRemittance() {
    if (this.codForm.invalid) return;
    const value = this.codForm.getRawValue();
    const request = {
      merchantId: Number(value.merchantId), batchNumber: value.batchNumber!, bankRib24: value.bankRib24!,
      shipments: [{ trackingNumber: value.trackingNumber!, deliveryFee: Number(value.deliveryFee), rtoFee: Number(value.rtoFee) }],
    };
    this.http.post<Remittance>(this.api + '/billing/cod/remittances/generate', request).subscribe({
      next: (batch) => { this.remittance = batch; this.message = 'Rapprochement COD généré.'; }, error: () => (this.message = 'Rapprochement COD impossible. Vérifiez le suivi et le dépôt bancaire.'),
    });
  }
  generate() {
    this.message = 'Génération en cours…';
    this.http.post<Report>(this.api + '/reports/daily/trigger', {}).subscribe({
      next: (report) => { this.message = 'Rapport du ' + report.reportDate + ' généré.'; this.loadReports(); },
      error: () => (this.message = 'Échec de génération du rapport'),
    });
  }
  downloadReport(id: number) {
    firstValueFrom(this.http.get(this.api + '/reports/daily/' + id + '/csv', { responseType: 'blob' }))
      .then((blob) => this.saveBlob(blob, 'daily-report.csv')).catch(() => (this.message = 'Téléchargement impossible'));
  }
  private saveBlob(blob: Blob, filename: string) {
    const url = URL.createObjectURL(blob); const anchor = document.createElement('a');
    anchor.href = url; anchor.download = filename; anchor.click(); URL.revokeObjectURL(url);
  }
}
