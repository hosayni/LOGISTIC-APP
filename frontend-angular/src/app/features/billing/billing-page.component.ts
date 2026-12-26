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
};
type Report = {
  id: number;
  reportDate: string;
  totalShipments: number;
  deliveredCount: number;
  delayedCount: number;
  onTimeRatePercent: number;
  totalRevenue: number;
};
@Component({
  standalone: true,
  selector: 'app-billing-page',
  imports: [CommonModule, ReactiveFormsModule],
  template: ` <section class="space-y-6">
    <header>
      <p class="text-sm font-semibold text-indigo-600">FACTURATION & ANALYSE</p>
      <h1 class="text-3xl font-bold text-slate-900">Billing</h1>
      <p class="text-slate-500">Tarification, factures et rapports quotidiens</p>
    </header>
    <div class="grid gap-6 xl:grid-cols-2">
      <article class="rounded-2xl border bg-white p-6 shadow-sm">
        <h2 class="mb-4 text-xl font-semibold">Simulateur de frais</h2>
        <form [formGroup]="form" (ngSubmit)="calculate()" class="grid grid-cols-2 gap-4">
          <label class="text-sm"
            >Poids (kg)<input
              class="mt-1 w-full rounded-lg border p-2"
              type="number"
              formControlName="weightKg" /></label
          ><label class="text-sm"
            >Volume (m³)<input
              class="mt-1 w-full rounded-lg border p-2"
              type="number"
              formControlName="volumeM3" /></label
          ><label class="text-sm"
            >Distance (km)<input
              class="mt-1 w-full rounded-lg border p-2"
              type="number"
              formControlName="distanceKm" /></label
          ><label class="text-sm"
            >Priorité<select class="mt-1 w-full rounded-lg border p-2" formControlName="priority">
              <option>STANDARD</option>
              <option>EXPRESS</option>
            </select></label
          ><button class="col-span-2 rounded-lg bg-indigo-600 p-3 font-semibold text-white">
            Calculer le tarif
          </button>
        </form>
        <p *ngIf="quote !== null" class="mt-4 text-xl font-bold text-indigo-700">
          {{ quote | number: '1.2-2' }} MAD
        </p>
      </article>
      <article class="rounded-2xl border bg-white p-6 shadow-sm">
        <div class="mb-4 flex items-center justify-between">
          <h2 class="text-xl font-semibold">Factures</h2>
          <button (click)="loadInvoices()" class="text-sm text-indigo-600">Actualiser</button>
        </div>
        <div class="overflow-x-auto">
          <table class="w-full text-left text-sm">
            <thead class="text-slate-500">
              <tr>
                <th class="p-2">N°</th>
                <th>Client</th>
                <th>Montant</th>
                <th>Statut</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              <tr *ngFor="let i of invoices" class="border-t">
                <td class="p-2">{{ i.invoiceNumber }}</td>
                <td>{{ i.clientId }}</td>
                <td>{{ i.amount }} {{ i.currency }}</td>
                <td>{{ i.status }}</td>
                <td>
                  <button
                    *ngIf="i.status !== 'PAID'"
                    (click)="pay(i.id)"
                    class="rounded bg-emerald-50 px-2 py-1 text-emerald-700"
                  >
                    Marquer comme payée
                  </button>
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
        <div>
          <h2 class="text-xl font-semibold">Rapports quotidiens</h2>
          <p class="text-sm text-slate-500">Synthèse journalière et export CSV</p>
        </div>
        <button
          (click)="generate()"
          class="rounded-lg bg-indigo-600 px-4 py-2 font-semibold text-white"
        >
          Générer le rapport maintenant
        </button>
      </div>
      <p *ngIf="message" class="mt-3 text-sm text-indigo-700">{{ message }}</p>
      <div *ngIf="reports.length" class="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div *ngFor="let r of reports" class="rounded-xl bg-slate-50 p-4">
          <p class="text-xs text-slate-500">{{ r.reportDate }}</p>
          <p class="mt-2 text-sm">Livraisons</p>
          <strong class="text-2xl">{{ r.deliveredCount }} / {{ r.totalShipments }}</strong>
          <p class="mt-2 text-sm">
            Retards <b>{{ r.delayedCount }}</b>
          </p>
          <p class="text-sm">
            À l'heure <b>{{ r.onTimeRatePercent }}%</b>
          </p>
          <p class="text-sm">
            CA <b>{{ r.totalRevenue | number: '1.2-2' }} MAD</b>
          </p>
          <button (click)="download(r.id)" class="mt-3 text-sm font-semibold text-indigo-600">
            Télécharger CSV
          </button>
          <div class="mt-2 h-2 rounded bg-slate-200">
            <div class="h-2 rounded bg-indigo-500" [style.width.%]="r.onTimeRatePercent"></div>
          </div>
        </div>
      </div>
      <p *ngIf="!reports.length" class="mt-5 text-slate-500">
        Aucun rapport. Lancez une génération pour créer le premier export.
      </p>
    </article>
  </section>`,
})
export class BillingPageComponent implements OnInit {
  private http = inject(HttpClient);
  private readonly api = environment.apiUrl;
  private fb = inject(FormBuilder);
  invoices: Invoice[] = [];
  reports: Report[] = [];
  quote: number | null = null;
  message = '';
  form = this.fb.group({
    weightKg: [1, [Validators.required, Validators.min(0)]],
    volumeM3: [1, [Validators.required, Validators.min(0)]],
    distanceKm: [10, [Validators.required, Validators.min(0)]],
    priority: ['STANDARD', Validators.required],
  });
  ngOnInit() {
    this.loadInvoices();
    this.loadReports();
  }
  loadInvoices() {
    this.http.get<Invoice[]>(this.api + '/invoices').subscribe({
      next: (v) => (this.invoices = v),
      error: () => (this.message = 'Service factures indisponible'),
    });
  }
  loadReports() {
    this.http
      .get<Report[]>(this.api + '/reports/daily')
      .subscribe({ next: (v) => (this.reports = v), error: () => (this.reports = []) });
  }
  calculate() {
    if (this.form.invalid) return;
    this.http
      .post<{ amount: number }>(this.api + '/billing/calculate', this.form.getRawValue())
      .subscribe({
        next: (r) => (this.quote = r.amount),
        error: () => (this.message = 'Calcul impossible'),
      });
  }
  pay(id: number) {
    this.http.patch<Invoice>(this.api + '/invoices/' + id + '/pay', {}).subscribe({
      next: () => this.loadInvoices(),
      error: () => (this.message = 'Paiement impossible'),
    });
  }
  generate() {
    this.message = 'Génération en cours…';
    this.http.post<Report>(this.api + '/reports/daily/trigger', {}).subscribe({
      next: (r) => {
        this.message = 'Rapport du ' + r.reportDate + ' généré.';
        this.loadReports();
      },
      error: () => (this.message = 'échec de génération du rapport'),
    });
  }
  download(id: number) {
    firstValueFrom(
      this.http.get(this.api + '/reports/daily/' + id + '/csv', { responseType: 'blob' }),
    )
      .then((blob) => {
        const a = document.createElement('a');
        a.href = URL.createObjectURL(blob);
        a.download = 'daily-report.csv';
        a.click();
        URL.revokeObjectURL(a.href);
      })
      .catch(() => (this.message = 'Téléchargement impossible'));
  }
}
