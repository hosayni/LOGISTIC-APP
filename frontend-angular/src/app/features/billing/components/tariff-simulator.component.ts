import { DecimalPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { BillingService } from '../services/billing.service';
import { TariffQuote } from '../models/billing.model';

@Component({
  standalone: true,
  selector: 'app-tariff-simulator',
  imports: [ReactiveFormsModule, DecimalPipe],
  template: `
    <div class="grid gap-6 xl:grid-cols-[1.35fr_.85fr]">
      <section>
        <div class="mb-5">
          <h2 class="text-lg font-bold text-slate-900">Simulateur de tarif d’expédition</h2>
          <p class="mt-1 text-sm text-slate-500">Estimation basée sur le barème actif du service de facturation.</p>
        </div>
        <form [formGroup]="form" (ngSubmit)="calculate()" class="grid gap-4 sm:grid-cols-2">
          <label class="text-sm font-medium text-slate-700">Zone d’origine
            <select formControlName="origin" class="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 focus:border-emsi focus:outline-none focus:ring-2 focus:ring-emsi/20">
              <option value="Z1_METRO">Z1 · Métropole</option><option value="Z2_REGIONAL">Z2 · Régionale</option><option value="Z3_REMOTE">Z3 · Éloignée</option>
            </select>
          </label>
          <label class="text-sm font-medium text-slate-700">Zone de destination
            <select formControlName="destination" class="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 focus:border-emsi focus:outline-none focus:ring-2 focus:ring-emsi/20">
              <option value="Z1_METRO">Z1 · Métropole</option><option value="Z2_REGIONAL">Z2 · Régionale</option><option value="Z3_REMOTE">Z3 · Éloignée</option>
            </select>
          </label>
          <label class="text-sm font-medium text-slate-700">Poids réel (kg)
            <input type="number" min="0.1" step="0.1" formControlName="weightKg" class="mt-1.5 w-full rounded-xl border border-slate-300 px-3 py-2.5 focus:border-emsi focus:outline-none focus:ring-2 focus:ring-emsi/20" />
          </label>
          <label class="text-sm font-medium text-slate-700">Priorité
            <select formControlName="priority" class="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 focus:border-emsi focus:outline-none focus:ring-2 focus:ring-emsi/20"><option value="STANDARD">Standard</option><option value="EXPRESS">Express</option></select>
          </label>
          <fieldset class="sm:col-span-2">
            <legend class="mb-2 text-sm font-semibold text-slate-700">Dimensions du colis (cm)</legend>
            <div class="grid grid-cols-3 gap-3">
              <label class="text-xs text-slate-500">Longueur<input type="number" min="1" formControlName="lengthCm" class="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm focus:border-emsi focus:outline-none" /></label>
              <label class="text-xs text-slate-500">Largeur<input type="number" min="1" formControlName="widthCm" class="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm focus:border-emsi focus:outline-none" /></label>
              <label class="text-xs text-slate-500">Hauteur<input type="number" min="1" formControlName="heightCm" class="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm focus:border-emsi focus:outline-none" /></label>
            </div>
          </fieldset>
          <label class="text-sm font-medium text-slate-700">Distance estimée (km)
            <input type="number" min="0" formControlName="distanceKm" class="mt-1.5 w-full rounded-xl border border-slate-300 px-3 py-2.5 focus:border-emsi focus:outline-none" />
          </label>
          <label class="text-sm font-medium text-slate-700">Surcharge carburant FSC (%)
            <input type="number" min="0" max="100" step="0.01" formControlName="fuelPercent" class="mt-1.5 w-full rounded-xl border border-slate-300 px-3 py-2.5 focus:border-emsi focus:outline-none" />
          </label>
          <button type="submit" [disabled]="form.invalid || loading()" class="inline-flex items-center justify-center gap-2 rounded-xl bg-emsi px-5 py-3 text-sm font-semibold text-white shadow-sm hover:bg-emsi-dark disabled:cursor-not-allowed disabled:opacity-50 sm:col-span-2">
            {{ loading() ? 'Calcul en cours…' : 'Calculer l’estimation' }}
          </button>
        </form>
        @if (error()) { <p role="alert" class="mt-4 rounded-xl border border-rose-200 bg-rose-50 p-3 text-sm text-rose-700">{{ error() }}</p> }
      </section>
      <aside class="rounded-2xl bg-slate-50 p-5 sm:p-6">
        <p class="text-xs font-bold uppercase tracking-wider text-slate-500">Estimation de transport</p>
        @if (quote(); as result) {
          <p class="mt-3 text-3xl font-bold tabular-nums text-emsi">{{ result.totalAmount | number:'1.2-2' }} <span class="text-base">{{ result.currency }}</span></p>
          <dl class="mt-5 space-y-3 border-t border-slate-200 pt-4 text-sm">
            <div class="flex justify-between gap-3"><dt class="text-slate-500">Tarif estimatif du service</dt><dd class="font-semibold text-slate-800">{{ result.baseAmount | number:'1.2-2' }} MAD</dd></div>
            <div class="flex justify-between gap-3"><dt class="text-slate-500">FSC saisie</dt><dd class="font-semibold text-slate-800">{{ result.fuelSurcharge | number:'1.2-2' }} MAD</dd></div>
            <div class="flex justify-between gap-3"><dt class="text-slate-500">Poids déclaré</dt><dd class="font-semibold text-slate-800">{{ result.billableWeightKg | number:'1.1-1' }} kg</dd></div>
          </dl>
        } @else {
          <div class="mt-5 space-y-3"><div class="h-8 w-2/3 animate-pulse rounded bg-slate-200"></div><div class="h-4 w-full animate-pulse rounded bg-slate-200"></div><div class="h-4 w-4/5 animate-pulse rounded bg-slate-200"></div></div>
          <p class="mt-6 text-sm text-slate-500">Renseignez les données du colis puis lancez le calcul.</p>
        }
        <p class="mt-5 rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs leading-5 text-amber-800">La route tarifaire actuelle calcule selon poids, volume, distance et priorité. Elle ne reçoit pas encore les codes de zone ; ceux-ci restent indicatifs. La FSC est ajoutée selon le pourcentage saisi.</p>
      </aside>
    </div>
  `
})
export class TariffSimulatorComponent {
  private readonly fb = inject(FormBuilder);
  private readonly billing = inject(BillingService);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly quote = signal<TariffQuote | null>(null);
  readonly form = this.fb.nonNullable.group({
    origin: ['Z1_METRO', Validators.required], destination: ['Z2_REGIONAL', Validators.required],
    weightKg: [1, [Validators.required, Validators.min(0.1)]],
    lengthCm: [20, [Validators.required, Validators.min(1)]], widthCm: [15, [Validators.required, Validators.min(1)]], heightCm: [10, [Validators.required, Validators.min(1)]],
    distanceKm: [100, [Validators.required, Validators.min(0)]], fuelPercent: [0, [Validators.required, Validators.min(0), Validators.max(100)]],
    priority: ['STANDARD', Validators.required]
  });

  calculate(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const value = this.form.getRawValue();
    const length = Number(value.lengthCm); const width = Number(value.widthCm); const height = Number(value.heightCm);
    const volumeM3 = length * width * height / 1_000_000;
    const volumetricWeightKg = length * width * height / 5_000;
    const billableWeightKg = Math.ceil(Math.max(Number(value.weightKg), volumetricWeightKg) * 2) / 2;
    this.loading.set(true); this.error.set(null);
    this.billing.calculate({ weightKg: billableWeightKg, volumeM3, distanceKm: Number(value.distanceKm), priority: value.priority, fuelPercent: Number(value.fuelPercent) }).subscribe({
      next: (result) => { this.quote.set(result); this.loading.set(false); },
      error: () => { this.error.set('Le calcul tarifaire est indisponible. Vérifiez que le service de facturation est démarré.'); this.loading.set(false); }
    });
  }
}
