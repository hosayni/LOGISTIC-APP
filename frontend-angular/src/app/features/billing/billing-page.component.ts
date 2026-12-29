import { DecimalPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { InvoicePanelComponent } from './components/invoice-panel.component';
import { CodPanelComponent } from './components/cod-panel.component';
import { ReportsPanelComponent } from './components/reports-panel.component';
import { PaymentsPanelComponent } from './components/payments-panel.component';
import { TariffSimulatorComponent } from './components/tariff-simulator.component';
import { BillingService } from './services/billing.service';
import { Invoice } from './models/billing.model';
import { AuthService } from '../../core/services/auth.service';
import { ToastService } from '../../core/services/toast.service';

type BillingTab = 'tarif' | 'factures' | 'paiements' | 'cod' | 'rapports';

@Component({
  standalone: true,
  selector: 'app-billing-page',
  imports: [DecimalPipe, InvoicePanelComponent, PaymentsPanelComponent, CodPanelComponent, ReportsPanelComponent, TariffSimulatorComponent],
  template: `
    <section class="page-stack billing-page">
      <header class="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p class="text-xs font-bold uppercase tracking-[.18em] text-emsi">Pilotage financier</p>
          <h1 class="mt-1 text-3xl font-bold tracking-tight text-slate-900">Facturation &amp; règlements</h1>
          <p class="mt-2 text-sm text-slate-500">Tarification, conformité fiscale et suivi des encaissements</p>
        </div>
        <span class="rounded-full border border-emsi/15 bg-emsi-soft px-3 py-1.5 text-xs font-semibold text-emsi">Devise de référence · MAD</span>
      </header>

      <section aria-label="Indicateurs financiers" [attr.aria-busy]="kpiLoading()" class="billing-kpis">
        @if (kpiLoading()) {
          @for (card of [1, 2, 3, 4]; track card) {
            <article class="billing-kpi" [class.billing-kpi-primary]="card === 1" aria-hidden="true">
              <div class="flex items-center justify-between"><div class="h-4 w-32 animate-pulse rounded bg-slate-100"></div><div class="h-9 w-9 animate-pulse rounded-xl bg-slate-100"></div></div>
              <div class="mt-4 h-7 w-36 animate-pulse rounded bg-slate-100"></div>
              <div class="mt-2 h-3 w-28 animate-pulse rounded bg-slate-100"></div>
            </article>
          }
        } @else if (kpisUnavailable()) {
          @for (card of [1, 2, 3, 4]; track card) {
            <article class="billing-kpi billing-kpi-unavailable" [class.billing-kpi-primary]="card === 1" role="status">
              <p>Indicateurs financiers</p>
              <p>—</p>
              <p>Service factures indisponible</p>
            </article>
          }
        } @else {
          @for (kpi of kpis(); track kpi.label) {
            <article class="billing-kpi" [class.billing-kpi-primary]="kpi.primary">
              <div class="flex items-center justify-between">
                <p class="text-sm font-medium text-slate-500">{{ kpi.label }}</p>
                <span class="billing-kpi-icon">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                    <path [attr.d]="kpi.iconPath" />
                  </svg>
                </span>
              </div>
              <p class="mt-3 text-2xl font-bold tabular-nums text-slate-900">{{ kpi.value | number:'1.0-2' }} <span class="text-sm font-semibold text-slate-500">{{ kpi.unit }}</span></p>
              <p class="mt-1 text-xs text-slate-400">{{ kpi.caption }}</p>
            </article>
          }
        }
      </section>

      <section class="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
        <nav class="flex gap-1 overflow-x-auto border-b border-slate-200 px-3 pt-3" aria-label="Sections de facturation">
          @for (tab of visibleTabs(); track tab.id) {
            <button type="button" (click)="activeTab.set(tab.id)"
              class="whitespace-nowrap rounded-t-xl border-b-2 px-4 py-3 text-sm font-semibold transition"
              [class.border-emsi]="activeTab() === tab.id" [class.text-emsi]="activeTab() === tab.id"
              [class.border-transparent]="activeTab() !== tab.id" [class.text-slate-500]="activeTab() !== tab.id"
              [attr.aria-current]="activeTab() === tab.id ? 'page' : null">{{ tab.label }}</button>
          }
        </nav>
        <div class="p-4 sm:p-6">
          @switch (activeTab()) {
            @case ('tarif') { <app-tariff-simulator /> }
            @case ('factures') { <app-invoice-panel (metricsChanged)="refreshKpis()" /> }
            @case ('paiements') { <app-payments-panel /> }
            @case ('cod') { <app-cod-panel (codCollected)="codCollected.set($event)" /> }
            @case ('rapports') { <app-reports-panel /> }
          }
        </div>
      </section>
    </section>
  `
})
export class BillingPageComponent implements OnInit {
  private readonly billing = inject(BillingService);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);
  readonly activeTab = signal<BillingTab>('tarif');
  readonly invoices = signal<Invoice[]>([]);
  readonly kpiLoading = signal(true);
  readonly kpisUnavailable = signal(false);
  readonly codCollected = signal(0);
  readonly isAdmin = computed(() => this.auth.userRole() === 'ADMIN');
  readonly tabs: { id: BillingTab; label: string; adminOnly?: boolean }[] = [
    { id: 'tarif', label: 'Calculateur de tarif' },
    { id: 'factures', label: 'Factures & avoirs' },
    { id: 'paiements', label: 'Paiements simulés' },
    { id: 'cod', label: 'Suivi des encaissements', adminOnly: true },
    { id: 'rapports', label: 'Rapports CSV', adminOnly: true }
  ];
  readonly visibleTabs = computed(() => this.tabs.filter((tab) => !tab.adminOnly || this.isAdmin()));

  readonly kpis = computed(() => {
    const rows = this.invoices();
    const paid = rows.filter((invoice) => invoice.status === 'PAID');
    const outstanding = rows.filter((invoice) => invoice.status === 'PENDING' || invoice.status === 'ISSUED' || invoice.status === 'OVERDUE');
    const paidTotal = paid.reduce((sum, invoice) => sum + Number(invoice.totalTtc ?? invoice.amount ?? 0), 0);
    const outstandingTotal = outstanding.reduce((sum, invoice) => sum + Number(invoice.totalTtc ?? invoice.amount ?? 0), 0);
    if (!this.isAdmin()) {
      return [
        { primary: true, label: 'Montant réglé', value: paidTotal, unit: 'MAD', iconPath: 'M3 17l6-6 4 4 8-8M15 7h6v6', caption: 'Total de vos factures payées' },
        { primary: false, label: 'Factures payées', value: paid.length, unit: '', iconPath: 'm5 12 4 4L19 6', caption: 'Statut payé confirmé' },
        { primary: false, label: 'À régler', value: outstanding.length, unit: '', iconPath: 'M12 8v4l3 2M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20', caption: 'Factures en attente ou émises' },
        { primary: false, label: 'Montant dû', value: outstandingTotal, unit: 'MAD', iconPath: 'M5 3h14v18l-7-4-7 4V3zM9 8h6', caption: 'Reste à payer' }
      ];
    }
    return [
      { primary: true, label: 'Revenu total', value: paidTotal, unit: 'MAD', iconPath: 'M3 17l6-6 4 4 8-8M15 7h6v6', caption: 'Factures réglées' },
      { primary: false, label: 'Factures payées', value: paid.length, unit: '', iconPath: 'm5 12 4 4L19 6', caption: 'Statut payé confirmé' },
      { primary: false, label: 'Impayés / en attente', value: outstanding.length, unit: '', iconPath: 'M12 8v4l3 2M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20', caption: 'À suivre ou à relancer' },
      { primary: false, label: 'COD collecté', value: this.codCollected(), unit: 'MAD', iconPath: 'M5 3h14v18l-7-4-7 4V3zM9 8h6', caption: 'Collectes enregistrées dans cette session' }
    ];
  });

  ngOnInit(): void { this.refreshKpis(); }

  refreshKpis(): void {
    this.kpiLoading.set(true);
    this.kpisUnavailable.set(false);
    this.billing.getInvoices().subscribe({
      next: (rows) => { this.invoices.set(rows); this.kpisUnavailable.set(false); this.kpiLoading.set(false); },
      error: () => {
        this.invoices.set([]);
        this.kpisUnavailable.set(true);
        this.kpiLoading.set(false);
        this.toast.error('Service factures indisponible.');
      }
    });
  }
}
