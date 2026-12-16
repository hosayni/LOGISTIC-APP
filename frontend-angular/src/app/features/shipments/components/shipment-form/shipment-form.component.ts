import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ShipmentService } from '../../services/shipment.service';
import { Priority } from '../../models/shipment.model';

@Component({
  selector: 'app-shipment-form',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './shipment-form.component.html'
})
export class ShipmentFormComponent {
  private readonly fb = inject(FormBuilder);
  private readonly shipmentService = inject(ShipmentService);
  private readonly router = inject(Router);

  readonly submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    clientId: [1, [Validators.required, Validators.min(1)]],
    originAddress: ['', [Validators.required, Validators.minLength(3)]],
    destinationAddress: ['', [Validators.required, Validators.minLength(3)]],
    priority: ['STANDARD' as Priority, [Validators.required]],
    estimatedDelivery: [''],
    parcels: this.fb.array([this.createParcelGroup()])
  });

  get parcels(): FormArray {
    return this.form.get('parcels') as FormArray;
  }

  createParcelGroup() {
    return this.fb.nonNullable.group({
      weightKg: [1.0, [Validators.required, Validators.min(0.1)]],
      volumeM3: [0.05, [Validators.required, Validators.min(0.01)]],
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

  onSubmit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.submitting.set(true);
    this.errorMessage.set(null);

    const raw = this.form.getRawValue();
    this.shipmentService
      .createShipment({
        clientId: Number(raw.clientId),
        originAddress: raw.originAddress,
        destinationAddress: raw.destinationAddress,
        priority: raw.priority,
        estimatedDelivery: raw.estimatedDelivery ? raw.estimatedDelivery : null,
        parcels: raw.parcels
      })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.router.navigate(['/shipments']);
        },
        error: (err) => {
          this.errorMessage.set(
            err.error?.message || 'Erreur lors de la création de l\'expédition.'
          );
          this.submitting.set(false);
        }
      });
  }
}
