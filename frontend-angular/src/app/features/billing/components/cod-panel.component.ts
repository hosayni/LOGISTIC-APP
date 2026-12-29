import { DecimalPipe, DatePipe } from '@angular/common';
import { Component, OnInit, inject, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, forkJoin, of } from 'rxjs';
import { Client } from '../../clients/models/client.model';
import { ClientService } from '../../clients/services/client.service';
import { Driver } from '../../drivers/models/driver.model';
import { DriverService } from '../../drivers/services/driver.service';
import { ShipmentResponse } from '../../shipments/models/shipment.model';
import { ShipmentService } from '../../shipments/services/shipment.service';
import { CodCustodyEntry, MerchantRemittanceBatch } from '../models/billing.model';
import { BillingService } from '../services/billing.service';

@Component({
  standalone: true,
  selector: 'app-cod-panel',
  imports: [DecimalPipe, DatePipe, ReactiveFormsModule],
  template: `
    <div class="space-y-6">
      <div><h2 class="text-lg font-bold text-slate-900">Réconciliation COD</h2><p class="mt-1 text-sm text-slate-500">Suivi de garde et rapprochement strict par numéro de suivi.</p></div>
      @if (error()) { <p role="alert" class="rounded-xl border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">{{ error() }}</p> }
      @if (message()) { <p role="status" class="rounded-xl border border-emsi/15 bg-emsi-soft p-3 text-sm text-emsi">{{ message() }}</p> }
      <div class="grid gap-6 xl:grid-cols-[1fr_1fr]">
        <section class="rounded-2xl border border-slate-200 p-4 sm:p-5">
          <h3 class="font-bold text-slate-900">Enregistrer une collecte</h3>
          <form [formGroup]="form" (ngSubmit)="collect()" class="mt-4 grid gap-3 sm:grid-cols-2">
            @if (codShipments().length > 0) {
              <label class="text-xs font-semibold text-slate-600 sm:col-span-2">Expédition COD
                <select (change)="onShipmentPicked($event)" class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal focus:border-emsi focus:outline-none">
                  <option value="">Choisir une expédition COD…</option>
                  @for (s of codShipments(); track s.id) {
                    <option [value]="s.id">{{ s.trackingCode }} — {{ s.codAmount ?? 0 | number:'1.2-2' }} MAD</option>
                  }
                </select>
              </label>
            }
            <label class="text-xs font-semibold text-slate-600">Numéro de suivi<input formControlName="trackingNumber" placeholder="SL-..." class="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm font-normal focus:border-emsi focus:outline-none" /></label>
            <label class="text-xs font-semibold text-slate-600">Montant COD (MAD)<input type="number" min="0.01" step="0.01" formControlName="amount" class="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm font-normal focus:border-emsi focus:outline-none" /></label>
            @if (drivers().length > 0) {
              <label class="text-xs font-semibold text-slate-600 sm:col-span-2">Chauffeur
                <select formControlName="driverId" class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal focus:border-emsi focus:outline-none">
                  <option value="">Choisir un chauffeur…</option>
                  @for (d of drivers(); track d.id) {
                    <option [value]="d.id">{{ d.fullName }} ({{ d.email }})</option>
                  }
                </select>
              </label>
            } @else {
              <label class="text-xs font-semibold text-slate-600">ID livreur<input type="number" min="1" formControlName="driverId" class="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm font-normal focus:border-emsi focus:outline-none" /></label>
              <label class="text-xs font-semibold text-slate-600">ID expédition<input type="number" min="1" formControlName="shipmentId" class="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm font-normal focus:border-emsi focus:outline-none" /></label>
            }
            <button [disabled]="form.invalid || busy()" class="rounded-xl bg-emsi px-4 py-2.5 text-sm font-semibold text-white hover:bg-emsi-dark disabled:opacity-50 sm:col-span-2">{{ busy() ? 'Enregistrement…' : 'Confirmer la collecte' }}</button>
          </form>
        </section>
        <section class="rounded-2xl border border-slate-200 p-4 sm:p-5">
          <h3 class="font-bold text-slate-900">Transfert de garde</h3>
          <p class="mt-1 text-xs text-slate-500">La transition est contrôlée par le grand livre immuable.</p>
          <div class="mt-4 grid gap-2 sm:grid-cols-2">
            <button type="button" (click)="handoverToDepot()" [disabled]="!current() || busy()" class="rounded-xl border border-slate-300 px-3 py-3 text-left text-sm font-semibold text-slate-700 hover:border-emsi hover:text-emsi disabled:opacity-40">01 · Livreur → coffre dépôt</button>
            <button type="button" (click)="depositToBank()" [disabled]="!depotEntry() || busy()" class="rounded-xl border border-slate-300 px-3 py-3 text-left text-sm font-semibold text-slate-700 hover:border-emsi hover:text-emsi disabled:opacity-40">02 · Coffre dépôt → banque</button>
          </div>
          <p class="mt-3 rounded-lg bg-slate-50 p-3 text-xs leading-5 text-slate-600">Les opérations affichées ci-dessous correspondent à la session en cours. Les paiements COD réglés en ligne sont automatiquement crédités en banque.</p>
        </section>
      </div>

      <section class="rounded-2xl border border-slate-200 p-4 sm:p-5">
        <div class="flex flex-wrap items-center justify-between gap-3"><div><h3 class="font-bold text-slate-900">Étapes de garde</h3><p class="mt-1 text-xs text-slate-500">Les remises sont archivées en entrées distinctes et immuables.</p></div><span class="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-600">{{ entries().length }} événements</span></div>
        @if (!entries().length) { <div class="mt-5 rounded-xl border border-dashed border-slate-300 p-8 text-center text-sm text-slate-500">Aucune opération dans cette session. Enregistrez une collecte pour commencer.</div> }
        @else { @for (item of entries(); track item.id) {
          <article class="mt-4 rounded-xl border border-slate-200 p-4">
            <div class="flex flex-wrap items-start justify-between gap-3"><div><p class="font-mono text-sm font-bold text-slate-900">{{ item.trackingNumber }}</p><p class="mt-1 text-xs text-slate-500">{{ item.fromAccount }} <span class="px-1 text-emsi">→</span> {{ item.toAccount }}</p></div><p class="text-sm font-bold tabular-nums text-slate-900">{{ item.amount | number:'1.2-2' }} MAD</p></div>
            <div class="mt-4 grid grid-cols-2 gap-2 md:grid-cols-4">
              @for (step of steps; track step.label; let index = $index) {
                <div class="rounded-lg p-2.5" [class.bg-emsi-soft]="progress(item) > index" [class.bg-slate-50]="progress(item) <= index">
                  <div class="flex items-center gap-2"><span class="grid h-5 w-5 place-items-center rounded-full text-[10px] font-bold" [class.bg-emsi]="progress(item) > index" [class.text-white]="progress(item) > index" [class.bg-slate-200]="progress(item) <= index" [class.text-slate-500]="progress(item) <= index">{{ progress(item) > index ? '✓' : index + 1 }}</span><span class="text-[11px] font-semibold" [class.text-emsi]="progress(item) > index" [class.text-slate-500]="progress(item) <= index">{{ step.label }}</span></div>
                </div>
              }
            </div>
            <p class="mt-3 text-[11px] text-slate-400">Dernier événement : {{ item.recordedAt | date:'dd/MM/yyyy HH:mm' }} · {{ item.status }}</p>
          </article>
        } }
      </section>

      <section class="rounded-2xl bg-slate-50 p-4 sm:p-5">
        <div class="flex flex-wrap items-center justify-between gap-3"><div><h3 class="font-bold text-slate-900">Générer un lot de reversement marchand</h3><p class="mt-1 text-xs text-slate-500">Le service vérifie que chaque suivi est déposé en banque et n’a pas déjà été rapproché.</p></div></div>
        <form [formGroup]="remittanceForm" (ngSubmit)="generateRemittance()" class="mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
          @if (clients().length > 0) {
            <label class="text-xs font-semibold text-slate-600">Client / Marchand
              <select formControlName="merchantId" class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal">
                <option value="">Choisir un marchand…</option>
                @for (c of clients(); track c.id) {
                  <option [value]="c.id">{{ c.fullName }} ({{ c.email }})</option>
                }
              </select>
            </label>
          } @else {
            <label class="text-xs font-semibold text-slate-600">ID marchand<input type="number" formControlName="merchantId" class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal" /></label>
          }
          <label class="text-xs font-semibold text-slate-600">Numéro de lot<input formControlName="batchNumber" class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal" /></label>
          <label class="text-xs font-semibold text-slate-600">RIB · 24 chiffres<input maxlength="24" formControlName="bankRib24" class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal" /></label>
          <label class="text-xs font-semibold text-slate-600">Suivi déposé<input formControlName="trackingNumber" placeholder="SL-..." class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal" /></label>
          <label class="text-xs font-semibold text-slate-600">Frais de livraison (MAD)<input type="number" min="0" step="0.01" formControlName="deliveryFee" class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal" /></label>
          <label class="text-xs font-semibold text-slate-600">Frais RTO (MAD)<input type="number" min="0" step="0.01" formControlName="rtoFee" class="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-normal" /></label>
          <button [disabled]="remittanceForm.invalid || busy()" class="rounded-xl bg-emsi px-4 py-2.5 text-sm font-semibold text-white hover:bg-emsi-dark disabled:opacity-50 sm:col-span-2 xl:col-span-3">Créer le rapprochement COD</button>
        </form>
        @if (batch(); as value) { <div class="mt-4 grid gap-3 rounded-xl border border-emsi/15 bg-white p-4 text-sm sm:grid-cols-2 xl:grid-cols-4"><div><p class="text-xs text-slate-500">Lot</p><p class="font-bold text-slate-900">{{ value.batchNumber }} · {{ value.status }}</p></div><div><p class="text-xs text-slate-500">COD brut</p><p class="font-semibold">{{ value.grossCodCollected | number:'1.2-2' }} MAD</p></div><div><p class="text-xs text-slate-500">Frais totaux</p><p class="font-semibold">{{ value.totalDeliveryFees + value.totalRtoFees | number:'1.2-2' }} MAD</p></div><div><p class="text-xs text-slate-500">Net à verser</p><p class="font-bold text-emsi">{{ value.netPayoutAmount | number:'1.2-2' }} MAD</p></div></div> }
      </section>
    </div>
  `
})
export class CodPanelComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly billing = inject(BillingService);
  private readonly shipmentService = inject(ShipmentService);
  private readonly driverService = inject(DriverService);
  private readonly clientService = inject(ClientService);

  readonly codCollected = output<number>();
  readonly codShipments = signal<ShipmentResponse[]>([]);
  readonly drivers = signal<Driver[]>([]);
  readonly clients = signal<Client[]>([]);
  readonly entries = signal<CodCustodyEntry[]>([]);
  readonly current = signal<CodCustodyEntry | null>(null);
  readonly depotEntry = signal<CodCustodyEntry | null>(null);
  readonly batch = signal<MerchantRemittanceBatch | null>(null);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly steps = [{ label: 'Collecte' }, { label: 'Coffre dépôt' }, { label: 'Banque' }, { label: 'Lot marchand' }];
  readonly form = this.fb.nonNullable.group({
    trackingNumber: ['', Validators.required],
    shipmentId: ['', [Validators.required, Validators.min(1)]],
    driverId: ['', [Validators.required, Validators.min(1)]],
    amount: [0, [Validators.required, Validators.min(0.01)]]
  });
  readonly remittanceForm = this.fb.nonNullable.group({
    merchantId: ['', [Validators.required, Validators.min(1)]],
    batchNumber: [`REM-${new Date().getFullYear()}-01`, Validators.required],
    bankRib24: ['', [Validators.required, Validators.pattern(/^\d{24}$/)]],
    trackingNumber: ['', Validators.required],
    deliveryFee: [0, [Validators.required, Validators.min(0)]],
    rtoFee: [0, [Validators.required, Validators.min(0)]]
  });

  ngOnInit(): void {
    forkJoin({
      shipments: this.shipmentService.getShipments({ page: 0, size: 100 }).pipe(catchError(() => of({ content: [] as ShipmentResponse[] }))),
      drivers: this.driverService.getAllDrivers().pipe(catchError(() => of([] as Driver[]))),
      clients: this.clientService.getAll().pipe(catchError(() => of([] as Client[])))
    }).subscribe(({ shipments, drivers, clients }) => {
      this.codShipments.set((shipments.content ?? []).filter(s => s.paymentMode === 'COD'));
      this.drivers.set(drivers);
      this.clients.set(clients);
    });
  }

  onShipmentPicked(event: Event): void {
    const id = Number((event.target as HTMLSelectElement).value);
    const picked = this.codShipments().find(s => s.id === id);
    if (!picked) return;
    this.form.patchValue({
      shipmentId: String(picked.id),
      trackingNumber: picked.trackingCode,
      amount: Number(picked.codAmount ?? 0)
    });
    this.remittanceForm.patchValue({
      trackingNumber: picked.trackingCode,
      merchantId: picked.clientId ? String(picked.clientId) : ''
    });
  }

  progress(item: CodCustodyEntry): number { return item.status === 'DEPOSITED' ? (this.batch()?.batchNumber ? 4 : 3) : item.status === 'HANDED_OVER' ? 2 : 1; }
  collect(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const value = this.form.getRawValue(); this.start();
    this.billing.collectCod({ trackingNumber: value.trackingNumber.trim(), shipmentId: Number(value.shipmentId), driverId: Number(value.driverId), amount: Number(value.amount) }).subscribe({
      next: (entry) => { const rows = [entry, ...this.entries()]; this.entries.set(rows); this.current.set(entry); this.depotEntry.set(null); this.codCollected.emit(rows.filter((row) => row.status === 'COLLECTED').reduce((sum, row) => sum + Number(row.amount), 0)); this.message.set('Collecte enregistrée dans le grand livre COD.'); this.done(); }, error: () => { this.error.set('La collecte a échoué. Vérifiez le suivi et l’absence de doublon.'); this.done(); }
    });
  }
  handoverToDepot(): void {
    const item = this.current(); if (!item) return;
    this.start(); this.billing.handoverCod({ trackingNumber: item.trackingNumber, fromAccount: item.toAccount, toAccount: 'DEPOT_SAFE' }).subscribe({ next: (entry) => { this.entries.update((rows) => [entry, ...rows]); this.depotEntry.set(entry); this.message.set('Remise au coffre du dépôt enregistrée.'); this.done(); }, error: () => { this.error.set('La remise au dépôt a échoué.'); this.done(); } });
  }
  depositToBank(): void {
    const item = this.depotEntry(); if (!item) return;
    this.start(); this.billing.handoverCod({ trackingNumber: item.trackingNumber, fromAccount: 'DEPOT_SAFE', toAccount: 'BANK' }).subscribe({ next: (entry) => { this.entries.update((rows) => [entry, ...rows]); this.current.set(entry); this.message.set('Dépôt bancaire enregistré dans le grand livre.'); this.done(); }, error: () => { this.error.set('Le dépôt bancaire a échoué.'); this.done(); } });
  }
  generateRemittance(): void {
    if (this.remittanceForm.invalid) { this.remittanceForm.markAllAsTouched(); return; }
    const value = this.remittanceForm.getRawValue(); this.start();
    this.billing.generateRemittance({ merchantId: Number(value.merchantId), batchNumber: value.batchNumber, bankRib24: value.bankRib24, shipments: [{ trackingNumber: value.trackingNumber.trim(), deliveryFee: Number(value.deliveryFee), rtoFee: Number(value.rtoFee) }] }).subscribe({ next: (batch) => { this.batch.set(batch); this.message.set(`Lot ${batch.batchNumber} créé et rapproché.`); this.done(); }, error: () => { this.error.set('Le lot n’a pas pu être généré. Le suivi doit être déposé en banque et non déjà rapproché.'); this.done(); } });
  }
  private start(): void { this.busy.set(true); this.error.set(null); this.message.set(null); }
  private done(): void { this.busy.set(false); }
}
