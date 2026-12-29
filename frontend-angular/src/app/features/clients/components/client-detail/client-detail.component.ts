import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ToastService } from '../../../../core/services/toast.service';
import {
  Address,
  AddressType,
  AddressValidationResponse,
  Client,
  CompanyAccount,
  CreditCheckResponse
} from '../../models/client.model';
import { ClientService } from '../../services/client.service';

@Component({
  selector: 'app-client-detail',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, DecimalPipe, DatePipe],
  templateUrl: './client-detail.component.html'
})
export class ClientDetailComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly clientService = inject(ClientService);
  private readonly toast = inject(ToastService);

  readonly client = signal<Client | null>(null);
  readonly company = signal<CompanyAccount | null>(null);
  readonly addresses = signal<Address[]>([]);
  readonly loading = signal(true);
  readonly savingAddress = signal(false);
  readonly validatingAddress = signal(false);
  readonly validationResult = signal<AddressValidationResponse | null>(null);
  readonly linkMessage = signal('');
  linkAccount(id: number) {
    this.clientService.linkAccount(id).subscribe({
      next: () => this.linkMessage.set('Compte associé au client.'),
      error: () => this.linkMessage.set('Vérifiez le compte CLIENT actif, son email et les associations existantes.')
    });
  }
  readonly errorMessage = signal<string | null>(null);
  readonly addressTypes: AddressType[] = ['SHIPPING', 'BILLING'];

  // Contrôle crédit inline B2B
  readonly checkingCredit = signal(false);
  readonly creditResult = signal<CreditCheckResponse | null>(null);
  readonly creditForm = this.fb.nonNullable.group({
    amount: [5000, [Validators.required, Validators.min(0.01)]]
  });

  readonly addressForm = this.fb.nonNullable.group({
    street: ['', [Validators.required, Validators.maxLength(200)]],
    city: ['', [Validators.required, Validators.maxLength(100)]],
    postalCode: ['', [Validators.maxLength(20)]], // Optionnel (adresses rurales)
    country: ['Maroc', [Validators.required, Validators.maxLength(80)]],
    type: ['SHIPPING' as AddressType, [Validators.required]],
    deliveryInstructions: ['', [Validators.maxLength(500)]],
    pudoCode: ['', [Validators.maxLength(64)]]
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
        if (data.companyId) {
          this.clientService.getCompanyById(data.companyId).subscribe({
            next: (comp) => this.company.set(comp),
            error: () => this.company.set(null)
          });
        }
      },
      error: (err) => {
        this.loading.set(false);
        const msg = err?.error?.message ?? 'Client introuvable.';
        this.errorMessage.set(msg);
        this.toast.error(msg);
      }
    });
  }

  onValidateAddress(): void {
    if (this.addressForm.controls.street.invalid || this.addressForm.controls.city.invalid || this.addressForm.controls.country.invalid) {
      this.addressForm.markAllAsTouched();
      return;
    }
    this.validatingAddress.set(true);
    const raw = this.addressForm.getRawValue();
    this.clientService
      .validateAddress({
        street: raw.street,
        city: raw.city,
        postalCode: raw.postalCode || null,
        country: raw.country,
        deliveryInstructions: raw.deliveryInstructions || null,
        pudoCode: raw.pudoCode || null
      })
      .subscribe({
        next: (res) => {
          this.validationResult.set(res);
          this.validatingAddress.set(false);
          if (res.validationStatus === 'VERIFIED') {
            this.toast.success('Adresse normalisée et vérifiée.', 'Validation adresse');
          } else {
            this.toast.warning(res.warnings[0] ?? 'Avertissements détectés sur l’adresse.', 'Validation consultative');
          }
        },
        error: (err) => {
          this.validatingAddress.set(false);
          this.toast.error(err?.error?.message ?? "Erreur lors de la validation d'adresse.");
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
    const raw = this.addressForm.getRawValue();

    this.clientService
      .addAddress(current.id, {
        street: raw.street,
        city: raw.city,
        postalCode: raw.postalCode || null,
        country: raw.country,
        type: raw.type,
        deliveryInstructions: raw.deliveryInstructions || null,
        pudoCode: raw.pudoCode || null
      })
      .subscribe({
        next: (created) => {
          this.addresses.update((list) => [...list, created]);
          this.addressForm.reset({
            street: '',
            city: '',
            postalCode: '',
            country: 'Maroc',
            type: 'SHIPPING',
            deliveryInstructions: '',
            pudoCode: ''
          });
          this.validationResult.set(null);
          this.savingAddress.set(false);
          this.toast.success(`Adresse ajoutée (${created.validationStatus ?? 'PENDING'}).`);
        },
        error: (err) => {
          this.savingAddress.set(false);
          const msg = err?.error?.message ?? "Erreur lors de l'ajout d'adresse.";
          this.errorMessage.set(msg);
          this.toast.error(msg);
        }
      });
  }

  onCheckCompanyCredit(): void {
    const comp = this.company();
    if (!comp || this.creditForm.invalid) {
      return;
    }
    this.checkingCredit.set(true);
    this.clientService
      .checkCompanyCredit(comp.id, { amount: Number(this.creditForm.getRawValue().amount) })
      .subscribe({
        next: (res) => {
          this.creditResult.set(res);
          this.checkingCredit.set(false);
        },
        error: (err) => {
          this.checkingCredit.set(false);
          this.toast.error(err?.error?.message ?? 'Erreur lors du contrôle crédit.');
        }
      });
  }

  exportRgpdBundle(): void {
    const current = this.client();
    if (!current) {
      return;
    }
    const bundle = {
      exportedAt: new Date().toISOString(),
      standard: 'CNDP (Loi 09-08) / RGPD',
      client: current,
      consentSummary: {
        emailNotifications: current.notificationPreference === 'EMAIL' || current.notificationPreference === 'BOTH',
        smsNotifications: current.notificationPreference === 'SMS' || current.notificationPreference === 'BOTH',
        preference: current.notificationPreference
      },
      companyAccount: this.company(),
      addresses: this.addresses()
    };
    const blob = new Blob([JSON.stringify(bundle, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `rgpd-client-${current.id}.json`;
    link.click();
    URL.revokeObjectURL(url);
    this.toast.success(`Dossier CNDP/RGPD exporté (rgpd-client-${current.id}.json).`);
  }

  exposurePercent(comp: CompanyAccount): number {
    if (!comp.creditLimit || comp.creditLimit <= 0) {
      return 0;
    }
    return Math.min(100, Math.round((comp.currentExposure / comp.creditLimit) * 100));
  }

  notificationLabel(pref: string): string {
    switch (pref) {
      case 'EMAIL': return 'Email';
      case 'SMS': return 'SMS';
      case 'BOTH': return 'Email & SMS';
      default: return pref;
    }
  }

  creditModeLabel(mode: string): string {
    return mode === 'BLOCK' ? 'Blocage' : mode === 'WARN' ? 'Avertissement' : mode;
  }

  addressTypeLabel(type: string): string {
    return type === 'SHIPPING' ? 'Livraison' : type === 'BILLING' ? 'Facturation' : type;
  }

  validationStatusLabel(status: string): string {
    switch (status) {
      case 'VERIFIED': return 'Vérifiée';
      case 'WARNING': return 'À vérifier';
      case 'INVALID': return 'Invalide';
      case 'PENDING': return 'En attente';
      default: return status;
    }
  }
}
