import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Address, AddressType, Client } from '../../models/client.model';
import { ClientService } from '../../services/client.service';

@Component({
  selector: 'app-client-detail',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './client-detail.component.html'
})
export class ClientDetailComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly clientService = inject(ClientService);

  readonly client = signal<Client | null>(null);
  readonly addresses = signal<Address[]>([]);
  readonly loading = signal(true);
  readonly savingAddress = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly addressTypes: AddressType[] = ['SHIPPING', 'BILLING'];

  readonly addressForm = this.fb.nonNullable.group({
    street: ['', [Validators.required, Validators.maxLength(200)]],
    city: ['', [Validators.required, Validators.maxLength(100)]],
    postalCode: ['', [Validators.required, Validators.maxLength(20)]],
    country: ['Maroc', [Validators.required, Validators.maxLength(80)]],
    type: ['SHIPPING' as AddressType, [Validators.required]]
  });

  ngOnInit(): void {
    const idParam = this.route.snapshot.paramMap.get('id');
    if (idParam) {
      this.loadClientDetails(Number(idParam));
    }
  }

  private loadClientDetails(id: number): void {
    this.loading.set(true);
    this.errorMessage.set(null);

    this.clientService.getById(id).subscribe({
      next: (data) => {
        this.client.set(data);
        this.addresses.set(data.addresses ?? []);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err?.error?.message ?? 'Client introuvable.');
      }
    });
  }

  onAddAddress(): void {
    const current = this.client();
    if (!current || this.addressForm.invalid) {
      this.addressForm.markAllAsTouched();
      return;
    }

    this.savingAddress.set(true);
    this.errorMessage.set(null);

    this.clientService.addAddress(current.id, this.addressForm.getRawValue()).subscribe({
      next: (created) => {
        this.addresses.update((list) => [...list, created]);
        this.addressForm.reset({
          street: '',
          city: '',
          postalCode: '',
          country: 'Maroc',
          type: 'SHIPPING'
        });
        this.savingAddress.set(false);
      },
      error: (err) => {
        this.savingAddress.set(false);
        this.errorMessage.set(err?.error?.message ?? "Erreur lors de l'ajout d'adresse.");
      }
    });
  }
}
