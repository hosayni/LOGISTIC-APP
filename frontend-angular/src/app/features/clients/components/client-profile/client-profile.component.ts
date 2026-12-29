import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ToastService } from '../../../../core/services/toast.service';
import { Address, AddressType, Client, NotificationPreference } from '../../models/client.model';
import { ClientService } from '../../services/client.service';

@Component({
  standalone: true,
  selector: 'app-client-profile',
  imports: [ReactiveFormsModule],
  template: `
    <div class="mx-auto max-w-4xl space-y-6">
      <header>
        <p class="text-xs font-bold uppercase tracking-wider text-emsi">Espace client</p>
        <h1 class="mt-1 text-2xl font-bold text-slate-900">Mon profil &amp; mes adresses</h1>
        <p class="mt-1 text-sm text-slate-500">Mettez à jour vos coordonnées de contact et votre carnet d'adresses.</p>
      </header>

      @if (loading()) {
        <div class="rounded-2xl border border-slate-200 bg-white p-6 space-y-3 animate-pulse">
          <div class="h-5 w-48 rounded bg-slate-200"></div>
          <div class="h-10 w-full rounded bg-slate-100"></div>
          <div class="h-10 w-full rounded bg-slate-100"></div>
        </div>
      } @else if (error()) {
        <div role="alert" class="flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-700">
          <span>{{ error() }}</span>
          <button type="button" (click)="load()" class="text-xs font-semibold underline cursor-pointer">Réessayer</button>
        </div>
      } @else if (profile(); as client) {
        <section class="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h2 class="text-base font-bold text-slate-900 mb-4">Informations du compte</h2>
          <form [formGroup]="profileForm" (ngSubmit)="saveProfile()" class="grid gap-4 sm:grid-cols-2">
            <div>
              <label for="profFullName" class="block text-xs font-semibold text-slate-700 mb-1">Nom complet *</label>
              <input id="profFullName" formControlName="fullName" class="w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm" />
            </div>
            <div>
              <label class="block text-xs font-semibold text-slate-700 mb-1">Email (non modifiable)</label>
              <input [value]="client.email" disabled class="w-full rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm text-slate-500" />
            </div>
            <div>
              <label for="profPhone" class="block text-xs font-semibold text-slate-700 mb-1">Téléphone *</label>
              <input id="profPhone" formControlName="phone" placeholder="+212600000000" class="w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm" />
            </div>
            <div>
              <label for="profNotif" class="block text-xs font-semibold text-slate-700 mb-1">Préférence de notification *</label>
              <select id="profNotif" formControlName="notificationPreference" class="w-full rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm">
                <option value="EMAIL">Email</option>
                <option value="SMS">SMS</option>
                <option value="BOTH">Email &amp; SMS</option>
              </select>
            </div>
            @if (client.companyId) {
              <div class="sm:col-span-2 text-xs text-slate-500 bg-slate-50 rounded-xl px-3.5 py-2.5 border border-slate-200">
                Rattachement entreprise B2B : <strong class="text-slate-800">#{{ client.companyId }}</strong> (géré par l'administrateur).
              </div>
            }
            <div class="sm:col-span-2 flex justify-end">
              <button type="submit" [disabled]="savingProfile() || profileForm.invalid"
                class="rounded-xl bg-emsi px-5 py-2.5 text-sm font-semibold text-white hover:bg-emsi-dark disabled:opacity-50 cursor-pointer">
                {{ savingProfile() ? 'Enregistrement…' : 'Enregistrer les modifications' }}
              </button>
            </div>
          </form>
        </section>

        <section class="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm space-y-5">
          <div class="flex items-center justify-between">
            <h2 class="text-base font-bold text-slate-900">Carnet d'adresses ({{ addresses().length }})</h2>
          </div>

          @if (addresses().length === 0) {
            <p class="rounded-xl border border-dashed border-slate-300 p-6 text-center text-sm text-slate-500">
              Aucune adresse enregistrée pour le moment.
            </p>
          } @else {
            <div class="grid gap-3 sm:grid-cols-2">
              @for (addr of addresses(); track addr.id) {
                <article class="rounded-xl border border-slate-200 p-4 text-sm space-y-1">
                  <div class="flex items-center justify-between">
                    <span class="rounded-full bg-emsi-soft px-2.5 py-0.5 text-[11px] font-semibold text-emsi">
                      {{ addr.type === 'BILLING' ? 'Facturation' : 'Livraison' }}
                    </span>
                    <span class="text-[11px] text-slate-500">{{ addr.validationStatus || 'Vérifiée' }}</span>
                  </div>
                  <p class="font-semibold text-slate-900">{{ addr.street }}</p>
                  <p class="text-xs text-slate-600">{{ addr.postalCode ? addr.postalCode + ' ' : '' }}{{ addr.city }}, {{ addr.country }}</p>
                </article>
              }
            </div>
          }

          <form [formGroup]="addressForm" (ngSubmit)="addAddress()" class="grid gap-3 border-t border-slate-100 pt-5 sm:grid-cols-2">
            <h3 class="sm:col-span-2 text-sm font-bold text-slate-900">Ajouter une adresse</h3>
            <input formControlName="street" placeholder="Rue / Boulevard *" class="rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm sm:col-span-2" />
            <input formControlName="city" placeholder="Ville *" class="rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm" />
            <input formControlName="postalCode" placeholder="Code postal (optionnel)" class="rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm" />
            <input formControlName="country" placeholder="Pays *" class="rounded-xl border border-slate-300 px-3.5 py-2.5 text-sm" />
            <select formControlName="type" class="rounded-xl border border-slate-300 bg-white px-3.5 py-2.5 text-sm">
              <option value="SHIPPING">Livraison</option>
              <option value="BILLING">Facturation</option>
            </select>
            <div class="sm:col-span-2 flex justify-end">
              <button type="submit" [disabled]="savingAddress() || addressForm.invalid"
                class="rounded-xl bg-emsi px-4 py-2 text-sm font-semibold text-white hover:bg-emsi-dark disabled:opacity-50 cursor-pointer">
                {{ savingAddress() ? 'Ajout…' : 'Ajouter l’adresse' }}
              </button>
            </div>
          </form>
        </section>
      }
    </div>
  `
})
export class ClientProfileComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly clientService = inject(ClientService);
  private readonly toast = inject(ToastService);

  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly profile = signal<Client | null>(null);
  readonly addresses = signal<Address[]>([]);
  readonly savingProfile = signal(false);
  readonly savingAddress = signal(false);

  readonly profileForm = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.minLength(2)]],
    phone: ['', [Validators.required, Validators.minLength(6)]],
    notificationPreference: ['BOTH' as NotificationPreference, Validators.required]
  });

  readonly addressForm = this.fb.nonNullable.group({
    street: ['', Validators.required],
    city: ['', Validators.required],
    postalCode: [''],
    country: ['Maroc', Validators.required],
    type: ['SHIPPING' as AddressType, Validators.required]
  });

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    this.clientService.getAll().subscribe({
      next: (rows) => {
        const own = rows[0] ?? null;
        if (!own) {
          this.error.set('Aucun profil client lié à ce compte.');
          this.loading.set(false);
          return;
        }
        this.profile.set(own);
        this.profileForm.reset({
          fullName: own.fullName,
          phone: own.phone,
          notificationPreference: own.notificationPreference
        });
        this.addresses.set(own.addresses ?? []);
        this.loading.set(false);
        this.clientService.getAddresses(own.id).subscribe({
          next: (addrs) => this.addresses.set(addrs),
          error: () => {}
        });
      },
      error: () => {
        this.error.set('Impossible de charger votre profil client.');
        this.loading.set(false);
      }
    });
  }

  saveProfile(): void {
    const current = this.profile();
    if (!current || this.profileForm.invalid) return;
    this.savingProfile.set(true);
    const val = this.profileForm.getRawValue();
    this.clientService.update(current.id, {
      fullName: val.fullName.trim(),
      email: current.email,
      phone: val.phone.trim(),
      notificationPreference: val.notificationPreference,
      companyId: current.companyId ?? undefined
    }).subscribe({
      next: (updated) => {
        this.profile.set(updated);
        this.savingProfile.set(false);
        this.toast.success('Profil mis à jour.');
      },
      error: (err) => {
        this.savingProfile.set(false);
        this.toast.error(err?.error?.message ?? 'Échec de mise à jour du profil.');
      }
    });
  }

  addAddress(): void {
    const current = this.profile();
    if (!current || this.addressForm.invalid) return;
    this.savingAddress.set(true);
    const val = this.addressForm.getRawValue();
    this.clientService.addAddress(current.id, {
      street: val.street.trim(),
      city: val.city.trim(),
      postalCode: val.postalCode.trim() || undefined,
      country: val.country.trim(),
      type: val.type
    }).subscribe({
      next: (addr) => {
        this.addresses.update(list => [...list, addr]);
        this.addressForm.reset({ street: '', city: '', postalCode: '', country: 'Maroc', type: 'SHIPPING' });
        this.savingAddress.set(false);
        this.toast.success('Adresse ajoutée à votre carnet.');
      },
      error: (err) => {
        this.savingAddress.set(false);
        this.toast.error(err?.error?.message ?? "Impossible d'ajouter cette adresse.");
      }
    });
  }
}
