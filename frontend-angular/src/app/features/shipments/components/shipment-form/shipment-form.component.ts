import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ShipmentService } from '../../services/shipment.service';
import { ToastService } from '../../../../core/services/toast.service';
import { PaymentMode, Priority } from '../../models/shipment.model';

@Component({
  selector: 'app-shipment-form',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './shipment-form.component.html'
})
export class ShipmentFormComponent {
  private readonly fb = inject(FormBuilder);
  private readonly shipmentService = inject(ShipmentService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  readonly submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    clientId: [1, [Validators.required, Validators.min(1)]],
    originAddress: ['', [Validators.required, Validators.minLength(3)]],
    destinationAddress: ['', [Validators.required, Validators.minLength(3)]],
    priority: ['STANDARD' as Priority, [Validators.required]],
    paymentMode: ['PREPAID' as PaymentMode, [Validators.required]],
    codAmount: [0, [Validators.min(0)]],
    estimatedDelivery: [''],
    parcels: this.fb.array([this.createParcelGroup()])
  });

  get parcels(): FormArray {
    return this.form.get('parcels') as FormArray;
  }

  get isCod(): boolean {
    return this.form.controls.paymentMode.value === 'COD';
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

  totalBillableWeight(): number {
    let sum = 0;
    for (let i = 0; i < this.parcels.length; i++) {
      sum += this.parcelBillableWeight(i);
    }
    return Math.round(sum * 100) / 100;
  }

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();
    if (raw.paymentMode === 'COD' && (!raw.codAmount || raw.codAmount <= 0)) {
      this.errorMessage.set('Veuillez saisir un montant COD strictement positif.');
      return;
    }

    this.submitting.set(true);
    this.errorMessage.set(null);

    const idempotencyKey =
      typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
        ? crypto.randomUUID()
        : `ship-${Date.now()}`;

    this.shipmentService
      .createShipment(
        {
          clientId: Number(raw.clientId),
          originAddress: raw.originAddress,
          destinationAddress: raw.destinationAddress,
          priority: raw.priority,
          paymentMode: raw.paymentMode,
          codAmount: raw.paymentMode === 'COD' ? Number(raw.codAmount) : null,
          estimatedDelivery: raw.estimatedDelivery ? raw.estimatedDelivery : null,
          parcels: raw.parcels.map((p) => ({
            weightKg: Number(p.weightKg),
            lengthCm: Number(p.lengthCm),
            widthCm: Number(p.widthCm),
            heightCm: Number(p.heightCm),
            volumeM3: Math.round(((Number(p.lengthCm) * Number(p.widthCm) * Number(p.heightCm)) / 1_000_000) * 10000) / 10000,
            fragile: p.fragile,
            volumetricDivisor: 5000
          }))
        },
        idempotencyKey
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
}
