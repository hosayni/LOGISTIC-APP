import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../../environments/environment';
import { AuthService } from '../../../core/services/auth.service';
import { BillingService } from '../services/billing.service';
import { Invoice, OverdueBuckets, OverdueInvoice } from '../models/billing.model';

@Component({
  standalone: true,
  selector: 'app-invoice-panel',
  imports: [DatePipe, DecimalPipe, FormsModule],
  template: `
    <div class="space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div><h2 class="text-lg font-bold text-slate-900">Factures &amp; avoirs</h2><p class="mt-1 text-sm text-slate-500">Factures, preuves de paiement et suivi des échéances.</p></div>
        <div class="flex flex-wrap items-center gap-2">
          <input [(ngModel)]="search" type="search" placeholder="Rechercher une facture" class="w-48 rounded-xl border border-slate-300 px-3 py-2 text-sm focus:border-emsi focus:outline-none sm:w-64" />
          <button type="button" (click)="load()" class="rounded-xl border border-slate-300 px-3 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50">Actualiser</button>
          @if (isAdmin()) {
            <button type="button" (click)="showCreate.set(!showCreate())" class="rounded-xl bg-emsi px-3.5 py-2 text-sm font-semibold text-white hover:bg-emsi-dark">
              {{ showCreate() ? 'Fermer' : '+ Nouvelle facture' }}
            </button>
          }
        </div>
      </div>
      @if (showCreate() && isAdmin()) {
        <form (ngSubmit)="submitCreate()" class="grid gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4 sm:grid-cols-3">
          <input [(ngModel)]="draft.invoiceNumber" name="invoiceNumber" required placeholder="Référence (ex: FAC-2026-001)" class="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" />
          <input [(ngModel)]="draft.shipmentId" name="shipmentId" type="number" min="1" required placeholder="ID expédition" class="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" />
          <input [(ngModel)]="draft.clientId" name="clientId" type="number" min="1" required placeholder="ID client" class="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" />
          <input [(ngModel)]="draft.amount" name="amount" type="number" min="0.01" step="0.01" required placeholder="Montant HT (MAD)" class="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" />
          <input [(ngModel)]="draft.clientEmail" name="clientEmail" type="email" placeholder="Email client (opt.)" class="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" />
          <input [(ngModel)]="draft.clientIce" name="clientIce" maxlength="15" placeholder="ICE client 15 chiffres (opt.)" class="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm" />
          <div class="sm:col-span-3 flex justify-end gap-2">
            <button type="button" (click)="showCreate.set(false)" class="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700">Annuler</button>
            <button type="submit" [disabled]="creating()" class="rounded-lg bg-emsi px-4 py-1.5 text-xs font-semibold text-white hover:bg-emsi-dark disabled:opacity-50">
              {{ creating() ? 'Création…' : 'Créer la facture' }}
            </button>
          </div>
        </form>
      }
      @if (message()) { <p role="status" class="rounded-xl border border-emsi/15 bg-emsi-soft p-3 text-sm text-emsi">{{ message() }}</p> }
      @if (error()) { <p role="alert" class="rounded-xl border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">{{ error() }}</p> }

      <div class="overflow-x-auto rounded-xl border border-slate-200">
        <table class="min-w-[850px] w-full text-left text-sm">
          <thead class="bg-slate-50 text-xs uppercase tracking-wide text-slate-500"><tr><th class="px-4 py-3">Référence</th><th class="px-4 py-3">Client / expédition</th><th class="px-4 py-3">Émise le</th><th class="px-4 py-3">Échéance</th><th class="px-4 py-3 text-right">Total TTC</th><th class="px-4 py-3">Statut</th><th class="px-4 py-3">Actions</th></tr></thead>
          <tbody>
            @if (loading()) { @for (row of skeletonRows; track row) { <tr class="border-t"><td colspan="7" class="px-4 py-3"><div class="h-5 animate-pulse rounded bg-slate-100"></div></td></tr> } }
            @else { @for (invoice of filteredInvoices(); track invoice.id) {
              <tr class="border-t border-slate-100 align-top hover:bg-slate-50/60">
                <td class="px-4 py-3"><div class="font-semibold text-slate-900">{{ invoice.invoiceNumber }}</div><div class="mt-1 text-xs text-slate-500">{{ invoice.documentType === 'CREDIT_NOTE' ? 'Avoir' : 'Facture' }}</div></td>
                <td class="px-4 py-3 text-slate-600">Client {{ invoice.clientId }}<div class="text-xs text-slate-400">Expédition {{ invoice.shipmentId }}</div></td>
                <td class="px-4 py-3 text-slate-600">{{ invoice.issuedAt ? (invoice.issuedAt | date:'dd/MM/yyyy') : '—' }}</td>
                <td class="px-4 py-3 text-slate-600">{{ invoice.dueDate ? (invoice.dueDate | date:'dd/MM/yyyy') : '—' }}</td>
                <td class="px-4 py-3 text-right font-semibold tabular-nums text-slate-900">{{ invoice.totalTtc ?? invoice.amount | number:'1.2-2' }} {{ invoice.currency }}</td>
                <td class="px-4 py-3"><span class="rounded-full border px-2.5 py-1 text-xs font-semibold" [class]="statusClass(invoice.status)">{{ statusLabel(invoice.status) }}</span></td>
                <td class="px-4 py-3"><div class="flex min-w-52 flex-wrap gap-2">
                  @if (invoice.status === 'PENDING' && isAdmin()) {
                    <button type="button" (click)="issue(invoice)" [disabled]="busyId() === invoice.id" class="rounded-lg bg-emsi px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-emsi-dark disabled:opacity-50">Émettre</button>
                  }
                  @if (invoice.status === 'ISSUED' || invoice.status === 'PAID') {
                    <button type="button" (click)="download(invoice)" class="rounded-lg bg-emsi-soft px-2.5 py-1.5 text-xs font-semibold text-emsi hover:bg-emsi hover:text-white">PDF officiel</button>
                    @if (isAdmin()) {
                      <button type="button" (click)="creditNote(invoice)" [disabled]="busyId() === invoice.id" class="rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:border-emsi hover:text-emsi">Créer un avoir</button>
                    }
                  }
                  @if (invoice.status === 'ISSUED') {
                    <label class="cursor-pointer rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:border-emsi hover:text-emsi">Joindre le reçu<input class="sr-only" type="file" accept="application/pdf,image/*" (change)="upload($event, invoice)" /></label>
                    @if (isAdmin()) {
                      <button type="button" (click)="confirmPay(invoice)" [disabled]="busyId() === invoice.id" class="rounded-lg bg-emerald-700 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-emerald-800 disabled:opacity-50">Confirmer paiement</button>
                      @if (!isProduction) {
                        <button type="button" (click)="simulate(invoice)" [disabled]="busyId() === invoice.id" class="rounded-lg bg-slate-900 px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-emsi">Simuler paiement (Démo)</button>
                      }
                    }
                  }
                </div></td>
              </tr>
            } @empty { <tr><td colspan="7" class="px-4 py-10 text-center text-sm text-slate-500">Aucune facture ne correspond à la recherche.</td></tr> } }
          </tbody>
        </table>
      </div>

      @if (isAdmin()) {
      <section>
        <div class="mb-3"><h3 class="font-bold text-slate-900">Relances des factures échues</h3><p class="mt-1 text-xs text-slate-500">Factures non contestées regroupées par ancienneté · {{ overdueLoading() ? 'chargement…' : 'mise à jour automatique' }}</p></div>
        @if (overdueLoading()) { <div class="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">@for (row of skeletonRows.slice(0, 4); track row) { <div class="h-28 animate-pulse rounded-xl bg-slate-100"></div> }</div> }
        @else { <div class="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          @for (band of overdueBands; track band.key) { <article class="rounded-xl border border-slate-200 p-4"><div class="flex items-center justify-between"><h4 class="text-sm font-bold text-slate-800">{{ band.label }}</h4><span class="rounded-full bg-slate-100 px-2 py-0.5 text-xs font-semibold text-slate-600">{{ overdue()[band.key].length }}</span></div>
            @for (item of overdue()[band.key]; track item.id) { <div class="mt-3 border-t border-slate-100 pt-2"><p class="text-xs font-semibold text-slate-800">{{ item.invoiceNumber }}</p><p class="mt-1 text-xs text-slate-500">{{ item.daysOverdue }} j · {{ item.amount | number:'1.2-2' }} {{ item.currency }}</p></div> }
            @if (!overdue()[band.key].length) { <p class="mt-3 text-xs text-slate-400">Aucune facture</p> }
          </article> }
        </div> }
      </section>
      }
    </div>
  `
})
export class InvoicePanelComponent implements OnInit {
  private readonly billing = inject(BillingService);
  private readonly auth = inject(AuthService);
  readonly metricsChanged = output<void>();
  readonly isAdmin = () => this.auth.userRole() === 'ADMIN';
  readonly isProduction = environment.production;
  readonly invoices = signal<Invoice[]>([]);
  readonly loading = signal(true);
  readonly overdueLoading = signal(true);
  readonly busyId = signal<number | null>(null);
  readonly showCreate = signal(false);
  readonly creating = signal(false);
  draft = { invoiceNumber: '', shipmentId: null as number | null, clientId: null as number | null, amount: null as number | null, clientEmail: '', clientIce: '' };
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  search = '';
  readonly overdue = signal<OverdueBuckets>({ '0-30': [], '31-60': [], '61-90': [], '90+': [] });
  readonly skeletonRows = [1, 2, 3, 4];
  readonly overdueBands: { key: keyof OverdueBuckets; label: string }[] = [
    { key: '0-30', label: '0 à 30 jours' }, { key: '31-60', label: '31 à 60 jours' }, { key: '61-90', label: '61 à 90 jours' }, { key: '90+', label: 'Plus de 90 jours' }
  ];

  ngOnInit(): void {
    this.load();
    if (this.isAdmin()) {
      this.loadOverdue();
    } else {
      this.overdueLoading.set(false);
    }
  }
  filteredInvoices(): Invoice[] {
    const query = this.search.trim().toLocaleLowerCase('fr');
    return this.invoices().filter((row) => !query || row.invoiceNumber.toLocaleLowerCase('fr').includes(query) || String(row.clientId).includes(query));
  }
  load(): void {
    this.loading.set(true); this.error.set(null);
    this.billing.getInvoices().subscribe({ next: (rows) => { this.invoices.set(rows); this.loading.set(false); this.metricsChanged.emit(); }, error: () => { this.error.set('Impossible de charger les factures.'); this.loading.set(false); } });
  }
  loadOverdue(): void {
    this.overdueLoading.set(true);
    this.billing.getOverdue().subscribe({ next: (rows) => { this.overdue.set({ '0-30': rows['0-30'] ?? [], '31-60': rows['31-60'] ?? [], '61-90': rows['61-90'] ?? [], '90+': rows['90+'] ?? [] }); this.overdueLoading.set(false); }, error: () => this.overdueLoading.set(false) });
  }
  statusLabel(status: Invoice['status']): string { return ({ PENDING: 'En attente', ISSUED: 'Émise', PAID: 'Payée', OVERDUE: 'Échue' })[status]; }
  statusClass(status: Invoice['status']): string {
    return status === 'PAID' ? 'border-emerald-200 bg-emerald-50 text-emerald-700' : status === 'OVERDUE' ? 'border-rose-200 bg-rose-50 text-rose-700' : status === 'ISSUED' ? 'border-emsi/20 bg-emsi-soft text-emsi' : 'border-amber-200 bg-amber-50 text-amber-800';
  }
  download(invoice: Invoice): void {
    this.busyId.set(invoice.id); this.error.set(null);
    this.billing.downloadInvoice(invoice.id).subscribe({ next: (blob) => { this.save(blob, `${invoice.invoiceNumber}.pdf`); this.busyId.set(null); }, error: () => { this.error.set('Le téléchargement du PDF officiel a échoué.'); this.busyId.set(null); } });
  }
  creditNote(invoice: Invoice): void {
    this.busyId.set(invoice.id); this.error.set(null);
    this.billing.createCreditNote(invoice.id).subscribe({ next: (credit) => { this.message.set(`Avoir ${credit.invoiceNumber} créé avec succès.`); this.busyId.set(null); this.load(); }, error: () => { this.error.set('La création de l’avoir a échoué.'); this.busyId.set(null); } });
  }
  upload(event: Event, invoice: Invoice): void {
    const input = event.target as HTMLInputElement; const file = input.files?.[0]; input.value = '';
    if (!file) return;
    if (file.size > 10 * 1024 * 1024) { this.error.set('Le fichier doit faire 10 Mo maximum.'); return; }
    this.busyId.set(invoice.id); this.error.set(null);
    this.billing.uploadTransferProof(invoice.id, file).subscribe({ next: () => { this.message.set('Justificatif de virement archivé dans le stockage des factures.'); this.busyId.set(null); }, error: () => { this.error.set('L’envoi du justificatif a échoué.'); this.busyId.set(null); } });
  }
  submitCreate(): void {
    if (!this.draft.invoiceNumber.trim() || !this.draft.shipmentId || !this.draft.clientId || !this.draft.amount) {
      this.error.set('Veuillez renseigner la référence, l’expédition, le client et le montant.');
      return;
    }
    this.creating.set(true); this.error.set(null); this.message.set(null);
    this.billing.createInvoice({
      invoiceNumber: this.draft.invoiceNumber.trim(),
      shipmentId: Number(this.draft.shipmentId),
      clientId: Number(this.draft.clientId),
      amount: Number(this.draft.amount),
      clientEmail: this.draft.clientEmail.trim() || null,
      clientIce: this.draft.clientIce.trim() || null
    }).subscribe({
      next: (created) => {
        this.creating.set(false);
        this.showCreate.set(false);
        this.draft = { invoiceNumber: '', shipmentId: null, clientId: null, amount: null, clientEmail: '', clientIce: '' };
        this.message.set(`Facture ${created.invoiceNumber} créée en brouillon.`);
        this.load();
      },
      error: (err) => { this.creating.set(false); this.error.set(err?.error?.message ?? 'La création de la facture a échoué.'); }
    });
  }
  issue(invoice: Invoice): void {
    this.busyId.set(invoice.id); this.error.set(null); this.message.set(null);
    this.billing.issueInvoice(invoice.id).subscribe({
      next: (issued) => { this.message.set(`Facture ${issued.invoiceNumber} émise avec succès.`); this.busyId.set(null); this.load(); },
      error: (err) => { this.error.set(err?.error?.message ?? 'Impossible d’émettre la facture (vérifiez ICE/IF/RC émetteur et MinIO).'); this.busyId.set(null); }
    });
  }
  confirmPay(invoice: Invoice): void {
    this.busyId.set(invoice.id); this.error.set(null); this.message.set(null);
    this.billing.confirmPayment(invoice.id).subscribe({
      next: () => { this.message.set(`Paiement confirmé pour la facture ${invoice.invoiceNumber}.`); this.busyId.set(null); this.load(); },
      error: (err) => { this.error.set(err?.error?.message ?? 'Impossible de confirmer le paiement.'); this.busyId.set(null); }
    });
  }
  simulate(invoice: Invoice): void {
    this.busyId.set(invoice.id); this.error.set(null);
    this.billing.simulatePayment(invoice.id).subscribe({ next: () => { this.message.set('Webhook HMAC sandbox accepté · montant de démonstration : 0 MAD.'); this.busyId.set(null); this.load(); }, error: () => { this.error.set('La simulation sandbox est réservée à un administrateur ou le service est indisponible.'); this.busyId.set(null); } });
  }
  private save(blob: Blob, filename: string): void { const url = URL.createObjectURL(blob); const link = document.createElement('a'); link.href = url; link.download = filename; link.click(); URL.revokeObjectURL(url); }
}
