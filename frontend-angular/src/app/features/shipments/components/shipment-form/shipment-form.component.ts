import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ShipmentService } from '../../services/shipment.service';
import { ClientService } from '../../../clients/services/client.service';
import { Client } from '../../../clients/models/client.model';
import { AuthService } from '../../../../core/services/auth.service';
import { ToastService } from '../../../../core/services/toast.service';
import { PaymentMode, Priority, ShipmentQuoteResponse } from '../../models/shipment.model';

@Component({
  selector: 'app-shipment-form',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './shipment-form.component.html'
})
export class ShipmentFormComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly shipmentService = inject(ShipmentService);
  private readonly clientService = inject(ClientService, { optional: true });
  private readonly authService = inject(AuthService);
  readonly ownAccount = this.authService.currentUser()?.role === 'CLIENT';
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  readonly clients = signal<Client[]>([]);
  readonly directoryError = signal(false);
  readonly addressBook = signal<string[]>([]);

  constructor() {
    this.clientService?.getAll().subscribe({
      next: clients => {
        this.clients.set(clients);
        if (this.ownAccount && clients.length === 1) {
          this.form.controls.clientId.setValue(clients[0].id);
          this.selectSender(clients[0].id);
        }
      },
      error: () => this.directoryError.set(true)
    });
  }

  selectSender(id: number): void {
    const client = this.clients().find(c => c.id === id);
    const addresses = (client?.addresses ?? []).filter(a => a.type === 'SHIPPING' && a.validationStatus !== 'INVALID')
      .map(a => [a.street, a.city, a.postalCode, a.country].map(p => p?.trim()).filter(Boolean).join(', '));
    if (this.addressBook().includes(this.form.controls.destinationAddress.value))
      this.form.controls.destinationAddress.setValue('');
    if (!this.form.controls.originAddress.dirty || this.addressBook().includes(this.form.controls.originAddress.value))
      this.form.controls.originAddress.setValue(addresses.length === 1 ? addresses[0] : '');
    this.addressBook.set(addresses);
  }
  readonly submitting = signal(false);
  readonly quoting = signal(false);
  readonly serverQuote = signal<ShipmentQuoteResponse | null>(null);
  readonly errorMessage = signal<string | null>(null);
  readonly idempotencyKey = signal(this.generateIdempotencyKey());

  readonly form = this.fb.nonNullable.group({
    clientId: [this.ownAccount ? (this.authService.currentUser()?.userId ?? 0) : 0, [Validators.required, Validators.min(1)]],
    originAddress: ['', [Validators.required, Validators.minLength(3)]],
    recipientEmail: ['', [Validators.email, Validators.maxLength(254)]],
    destinationAddress: ['', [Validators.required, Validators.minLength(3)]],
    priority: ['STANDARD' as Priority, [Validators.required]],
    paymentMode: ['PREPAID' as PaymentMode, [Validators.required]],
    codAmount: [0, [Validators.min(0)]],
    estimatedDelivery: [''],
    parcels: this.fb.array([this.createParcelGroup()])
  });

  ngOnInit(): void {
    if (!this.ownAccount && this.clientService && this.clients().length === 0) {
      this.clientService.getAll().subscribe({
        next: (rows) => {
          this.clients.set(rows);
          if (rows.length > 0 && !rows.some((c) => c.id === this.form.controls.clientId.value)) {
            this.form.controls.clientId.setValue(rows[0].id);
            this.selectSender(rows[0].id);
          }
        },
        error: () => this.directoryError.set(true)
      });
    }
  }

  get parcels(): FormArray {
    return this.form.get('parcels') as FormArray;
  }

  get isCod(): boolean {
    return this.form.controls.paymentMode.value === 'COD';
  }

  setPaymentMode(mode: PaymentMode): void {
    this.form.controls.paymentMode.setValue(mode);
    if (mode === 'PREPAID') {
      this.form.controls.codAmount.setValue(0);
    }
  }

  createParcelGroup() {
    return this.fb.nonNullable.group({
      weightKg: [2.0, [Validators.required, Validators.min(0.1)]],
      lengthCm: [30, [Validators.required, Validators.min(1)]],
      widthCm: [20, [Validators.required, Validators.min(1)]],
      heightCm: [20, [Validators.required, Validators.min(1)]],
      fragile: [false]
    });
  }

  addParcel(): void {
    this.parcels.push(this.createParcelGroup());
  }

  removeParcel(index: number): void {
    if (this.parcels.length > 1) {
      this.parcels.removeAt(index);
    }
  }

  parcelVolumetricWeight(index: number): number {
    const group = this.parcels.at(index);
    const l = Number(group.get('lengthCm')?.value ?? 0);
    const w = Number(group.get('widthCm')?.value ?? 0);
    const h = Number(group.get('heightCm')?.value ?? 0);
    return Math.round(((l * w * h) / 5000) * 100) / 100;
  }

  parcelBillableWeight(index: number): number {
    const actual = Number(this.parcels.at(index).get('weightKg')?.value ?? 0);
    return Math.max(actual, this.parcelVolumetricWeight(index));
  }

  totalActualWeight(): number {
    let sum = 0;
    for (let i = 0; i < this.parcels.length; i++) {
      sum += Number(this.parcels.at(i).get('weightKg')?.value ?? 0);
    }
    return Math.round(sum * 100) / 100;
  }

  totalVolumetricWeight(): number {
    let sum = 0;
    for (let i = 0; i < this.parcels.length; i++) {
      sum += this.parcelVolumetricWeight(i);
    }
    return Math.round(sum * 100) / 100;
  }

  totalBillableWeight(): number {
    let sum = 0;
    for (let i = 0; i < this.parcels.length; i++) {
      sum += this.parcelBillableWeight(i);
    }
    return Math.round(sum * 100) / 100;
  }

  estimatedCodFee(): number {
    if (!this.isCod) {
      return 0;
    }
    const amount = Number(this.form.controls.codAmount.value ?? 0);
    if (amount <= 0) {
      return 0;
    }
    return Math.max(10, Math.round(amount * 0.02 * 100) / 100);
  }

  requestServerQuote(): void {
    const raw = this.form.getRawValue();
    this.quoting.set(true);
    this.shipmentService
      .calculateQuote(
        raw.priority,
        raw.parcels.map((p) => ({
          weightKg: Number(p.weightKg),
          lengthCm: Number(p.lengthCm),
          widthCm: Number(p.widthCm),
          heightCm: Number(p.heightCm),
          volumeM3:
            Math.round(((Number(p.lengthCm) * Number(p.widthCm) * Number(p.heightCm)) / 1_000_000) * 10000) / 10000,
          fragile: p.fragile,
          volumetricDivisor: 5000
        }))
      )
      .subscribe({
        next: (quote) => {
          this.serverQuote.set(quote);
          this.quoting.set(false);
          this.toast.info(`Devis serveur validé : ${quote.totalBillableWeightKg} kg facturables.`);
        },
        error: () => {
          this.quoting.set(false);
          this.toast.error('Impossible de calculer le devis serveur.');
        }
      });
  }

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();
    if (raw.paymentMode === 'COD' && (!raw.codAmount || raw.codAmount <= 0)) {
      this.errorMessage.set('Veuillez saisir un montant COD strictement positif (en MAD).');
      return;
    }

    this.submitting.set(true);
    this.errorMessage.set(null);

    this.shipmentService
      .createShipment(
        {
          clientId: Number(raw.clientId),
          originAddress: raw.originAddress,
          destinationAddress: raw.destinationAddress,
          recipientEmail: raw.recipientEmail?.trim() || undefined,
          priority: raw.priority,
          paymentMode: raw.paymentMode,
          codAmount: raw.paymentMode === 'COD' ? Number(raw.codAmount) : null,
          estimatedDelivery: raw.estimatedDelivery ? raw.estimatedDelivery : null,
          parcels: raw.parcels.map((p) => ({
            weightKg: Number(p.weightKg),
            lengthCm: Number(p.lengthCm),
            widthCm: Number(p.widthCm),
            heightCm: Number(p.heightCm),
            volumeM3:
              Math.round(((Number(p.lengthCm) * Number(p.widthCm) * Number(p.heightCm)) / 1_000_000) * 10000) / 10000,
            fragile: p.fragile,
            volumetricDivisor: 5000
          }))
        },
        this.idempotencyKey()
      )
      .subscribe({
        next: (created) => {
          this.submitting.set(false);
          this.toast.success(`Expédition ${created.trackingCode} créée avec succès.`);
          this.router.navigate(['/shipments']);
        },
        error: (err) => {
          const msg = err.error?.message || "Erreur lors de la création de l'expédition.";
          this.errorMessage.set(msg);
          this.toast.error(msg);
          this.submitting.set(false);
        }
      });
  }

  private generateIdempotencyKey(): string {
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
      return crypto.randomUUID();
    }
    return `ship-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
  }
}
