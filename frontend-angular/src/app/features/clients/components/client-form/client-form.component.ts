import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ToastService } from '../../../../core/services/toast.service';
import { CompanyAccount, NotificationPreference } from '../../models/client.model';
import { ClientService } from '../../services/client.service';

@Component({
  selector: 'app-client-form',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './client-form.component.html'
})
export class ClientFormComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly clientService = inject(ClientService);
  private readonly toast = inject(ToastService);

  readonly isEditMode = signal(false);
  readonly clientId = signal<number | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly companies = signal<CompanyAccount[]>([]);

  readonly preferences: NotificationPreference[] = ['EMAIL', 'SMS', 'BOTH'];

  readonly clientForm = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email]],
    phone: ['', [Validators.required, Validators.minLength(6), Validators.maxLength(30)]],
    defaultCountry: ['Maroc', [Validators.maxLength(80)]],
    notificationPreference: ['BOTH' as NotificationPreference, [Validators.required]],
    companyId: ['']
  });

  ngOnInit(): void {
    this.clientService.getCompanies().subscribe({
      next: (list) => this.companies.set(list),
      error: () => this.companies.set([])
    });

    const idParam = this.route.snapshot.paramMap.get('id');
    if (idParam) {
      const id = Number(idParam);
      this.isEditMode.set(true);
      this.clientId.set(id);
      this.loadClient(id);
    }
  }

  private loadClient(id: number): void {
    this.loading.set(true);
    this.clientService.getById(id).subscribe({
      next: (client) => {
        this.clientForm.patchValue({
          fullName: client.fullName,
          email: client.email,
          phone: client.phoneE164 ?? client.phone,
          defaultCountry: client.phoneCountryIso ?? 'Maroc',
          notificationPreference: client.notificationPreference,
          companyId: client.companyId ? String(client.companyId) : ''
        });
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        const msg = err?.error?.message ?? 'Client introuvable.';
        this.errorMessage.set(msg);
        this.toast.error(msg);
      }
    });
  }

  onSubmit(): void {
    if (this.clientForm.invalid) {
      this.clientForm.markAllAsTouched();
      return;
    }

    this.saving.set(true);
    this.errorMessage.set(null);
    const raw = this.clientForm.getRawValue();
    const payload = {
      fullName: raw.fullName,
      email: raw.email,
      phone: raw.phone,
      defaultCountry: raw.defaultCountry || null,
      notificationPreference: raw.notificationPreference,
      companyId: raw.companyId ? Number(raw.companyId) : null
    };
    const id = this.clientId();

    const request$ =
      this.isEditMode() && id !== null
        ? this.clientService.update(id, payload)
        : this.clientService.create(payload);

    request$.subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.toast.success(
          this.isEditMode() ? 'Client mis à jour.' : `Client "${saved.fullName}" créé.`
        );
        this.router.navigate(['/clients', saved.id]);
      },
      error: (err) => {
        this.saving.set(false);
        const msg = err?.error?.message ?? "Erreur lors de l'enregistrement.";
        this.errorMessage.set(msg);
        this.toast.error(msg);
      }
    });
  }
}
