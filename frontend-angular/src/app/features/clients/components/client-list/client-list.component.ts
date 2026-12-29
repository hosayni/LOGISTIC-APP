import { DecimalPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../../core/services/auth.service';
import { ConfirmDialogService } from '../../../../core/services/confirm-dialog.service';
import { ToastService } from '../../../../core/services/toast.service';
import {
  Client,
  CompanyAccount,
  CompanyAccountStatus,
  CreditCheckMode,
  CreditCheckResponse
} from '../../models/client.model';
import { ClientService } from '../../services/client.service';

@Component({
  selector: 'app-client-list',
  standalone: true,
  imports: [RouterLink, ReactiveFormsModule, DecimalPipe],
  templateUrl: './client-list.component.html'
})
export class ClientListComponent implements OnInit {
  private readonly clientService = inject(ClientService);
  private readonly authService = inject(AuthService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  readonly activeTab = signal<'clients' | 'companies'>('clients');

  readonly clients = signal<Client[]>([]);
  readonly companies = signal<CompanyAccount[]>([]);
  readonly searchTerm = signal('');
  readonly loadingClients = signal(true);
  readonly loadingCompanies = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly companyError = signal<string | null>(null);
  readonly isAdmin = computed(() => this.authService.userRole() === 'ADMIN');

  // Création entreprise B2B
  readonly companyModalOpen = signal(false);
  readonly savingCompany = signal(false);
  readonly creditCheckModes: CreditCheckMode[] = ['WARN', 'BLOCK'];
  readonly companyStatuses: CompanyAccountStatus[] = ['ACTIVE', 'SUSPENDED', 'CLOSED'];

  readonly companyForm = this.fb.nonNullable.group({
    legalName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(180)]],
    taxIdIce: ['', [Validators.required, Validators.pattern(/^\d{15}$/)]],
    vatNumber: ['', [Validators.maxLength(30)]],
    creditLimit: [50000, [Validators.required, Validators.min(0)]],
    currentExposure: [0, [Validators.min(0)]],
    creditCheckMode: ['WARN' as CreditCheckMode, [Validators.required]],
    status: ['ACTIVE' as CompanyAccountStatus, [Validators.required]]
  });

  // Simulateur contrôle crédit B2B
  readonly creditModalCompany = signal<CompanyAccount | null>(null);
  readonly checkingCredit = signal(false);
  readonly creditResult = signal<CreditCheckResponse | null>(null);
  readonly creditForm = this.fb.nonNullable.group({
    amount: [5000, [Validators.required, Validators.min(0.01)]],
    shipmentReference: ['']
  });

  readonly filteredClients = computed(() => {
    const query = this.searchTerm().trim().toLowerCase();
    if (!query) {
      return this.clients();
    }
    return this.clients().filter(
      (c) =>
        c.fullName.toLowerCase().includes(query) ||
        c.email.toLowerCase().includes(query) ||
        c.phone.toLowerCase().includes(query) ||
        (c.phoneE164 ?? '').toLowerCase().includes(query)
    );
  });

  readonly companyNameById = computed(() => {
    const map = new Map<number, string>();
    for (const c of this.companies()) {
      map.set(c.id, c.legalName);
    }
    return map;
  });

  ngOnInit(): void {
    this.loadClients();
    this.loadCompanies();
  }

  switchTab(tab: 'clients' | 'companies'): void {
    this.activeTab.set(tab);
  }

  loadClients(): void {
    this.loadingClients.set(true);
    this.errorMessage.set(null);
    this.clientService.getAll().subscribe({
      next: (data) => {
        this.clients.set(data);
        this.loadingClients.set(false);
      },
      error: (err) => {
        this.loadingClients.set(false);
        const msg = err?.error?.message ?? 'Impossible de charger la liste des clients.';
        this.errorMessage.set(msg);
      }
    });
  }

  loadCompanies(): void {
    this.loadingCompanies.set(true);
    this.companyError.set(null);
    this.clientService.getCompanies().subscribe({
      next: (data) => {
        this.companies.set(data);
        this.loadingCompanies.set(false);
      },
      error: (err) => {
        this.loadingCompanies.set(false);
        this.companyError.set(
          err?.error?.message ?? 'Service des comptes B2B temporairement indisponible.'
        );
      }
    });
  }

  onSearch(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.searchTerm.set(input.value);
  }

  async deleteClient(client: Client): Promise<void> {
    const confirmed = await this.confirmDialog.confirm({
      title: 'Désactiver le client',
      message: `Voulez-vous désactiver le client "${client.fullName}" ? Ses historiques seront conservés.`,
      confirmLabel: 'Désactiver',
      variant: 'danger'
    });
    if (!confirmed) {
      return;
    }

    this.clientService.softDelete(client.id).subscribe({
      next: () => {
        this.clients.update((list) => list.filter((item) => item.id !== client.id));
        this.toast.success(`Client "${client.fullName}" désactivé.`);
      },
      error: (err) => {
        const msg = err?.error?.message ?? 'Suppression impossible.';
        this.errorMessage.set(msg);
        this.toast.error(msg);
      }
    });
  }

  exportClientsCsv(): void {
    const rows = this.filteredClients();
    if (rows.length === 0) {
      this.toast.warning('Aucun client à exporter.');
      return;
    }
    const header = [
      'ID',
      'Nom complet',
      'Email',
      'Telephone E164',
      'Pays ISO',
      'Tel verifie',
      'Consentement CNDP',
      'Entreprise B2B',
      'Nb Adresses'
    ];
    const escape = (val: unknown) => `"${String(val ?? '').replace(/"/g, '""')}"`;
    const lines = [
      header.join(','),
      ...rows.map((c) =>
        [
          c.id,
          escape(c.fullName),
          escape(c.email),
          escape(c.phoneE164 ?? c.phone),
          escape(c.phoneCountryIso ?? 'MA'),
          c.phoneVerified ? 'OUI' : 'NON',
          escape(c.notificationPreference),
          escape(c.companyId ? this.companyNameById().get(c.companyId) ?? `#${c.companyId}` : 'Particulier'),
          c.addresses?.length ?? 0
        ].join(',')
      )
    ];
    const blob = new Blob([lines.join('\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `smartlogistics-clients-${new Date().toISOString().slice(0, 10)}.csv`;
    link.click();
    URL.revokeObjectURL(url);
    this.toast.success(`Export CSV généré (${rows.length} client(s)).`);
  }

  openCompanyModal(): void {
    this.companyForm.reset({
      legalName: '',
      taxIdIce: '',
      vatNumber: '',
      creditLimit: 50000,
      currentExposure: 0,
      creditCheckMode: 'WARN',
      status: 'ACTIVE'
    });
    this.companyModalOpen.set(true);
  }

  closeCompanyModal(): void {
    this.companyModalOpen.set(false);
  }

  submitCompany(): void {
    if (this.companyForm.invalid) {
      this.companyForm.markAllAsTouched();
      return;
    }
    this.savingCompany.set(true);
    const raw = this.companyForm.getRawValue();
    this.clientService
      .createCompany({
        legalName: raw.legalName,
        taxIdIce: raw.taxIdIce,
        vatNumber: raw.vatNumber || null,
        creditLimit: Number(raw.creditLimit),
        currentExposure: Number(raw.currentExposure ?? 0),
        creditCheckMode: raw.creditCheckMode,
        status: raw.status
      })
      .subscribe({
        next: (created) => {
          this.companies.update((list) => [created, ...list]);
          this.savingCompany.set(false);
          this.companyModalOpen.set(false);
          this.toast.success(`Compte B2B "${created.legalName}" créé (ICE ${created.taxIdIce}).`);
        },
        error: (err) => {
          this.savingCompany.set(false);
          this.toast.error(err?.error?.message ?? 'Erreur lors de la création du compte B2B.');
        }
      });
  }

  openCreditCheck(company: CompanyAccount): void {
    this.creditModalCompany.set(company);
    this.creditResult.set(null);
    this.creditForm.reset({ amount: 5000, shipmentReference: '' });
  }

  closeCreditCheck(): void {
    this.creditModalCompany.set(null);
    this.creditResult.set(null);
  }

  submitCreditCheck(): void {
    const company = this.creditModalCompany();
    if (!company || this.creditForm.invalid) {
      this.creditForm.markAllAsTouched();
      return;
    }
    this.checkingCredit.set(true);
    const raw = this.creditForm.getRawValue();
    this.clientService
      .checkCompanyCredit(company.id, {
        amount: Number(raw.amount),
        shipmentReference: raw.shipmentReference || null
      })
      .subscribe({
        next: (res) => {
          this.creditResult.set(res);
          this.checkingCredit.set(false);
          if (res.approved) {
            this.toast.success(res.message, 'Contrôle crédit');
          } else {
            this.toast.warning(res.message, 'Crédit bloqué');
          }
        },
        error: (err) => {
          this.checkingCredit.set(false);
          this.toast.error(err?.error?.message ?? 'Échec de la vérification de crédit.');
        }
      });
  }

  exposurePercent(company: CompanyAccount): number {
    if (!company.creditLimit || company.creditLimit <= 0) {
      return 0;
    }
    return Math.min(100, Math.round((company.currentExposure / company.creditLimit) * 100));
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

  companyStatusLabel(status: string): string {
    switch (status) {
      case 'ACTIVE': return 'Actif';
      case 'SUSPENDED': return 'Suspendu';
      case 'CLOSED': return 'Fermé';
      default: return status;
    }
  }
}
