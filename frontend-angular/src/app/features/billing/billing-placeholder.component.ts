import { Component } from '@angular/core';

@Component({
  selector: 'app-billing-placeholder',
  standalone: true,
  template: `
    <div class="bg-white rounded-2xl border border-slate-200 p-8 shadow-sm max-w-2xl">
      <span class="px-2.5 py-1 rounded-full text-xs font-semibold bg-emsi-soft text-emsi">
        Membre 6 &bull; billing-service (port 8086)
      </span>
      <h2 class="text-2xl font-bold text-slate-900 mt-3">Module Facturation & Rapports</h2>
      <p class="text-sm text-slate-600 mt-2">
        Emplacement réservé pour l'implémentation du domaine Billing dans
        <code class="px-1.5 py-0.5 rounded bg-slate-100 text-xs">src/app/features/billing/</code>.
      </p>
      <p class="text-xs text-slate-500 mt-4">
        Routes Gateway pré-configurées : <code class="font-semibold">/api/billing/**, /api/invoices/**, /api/reports/**</code>
      </p>
    </div>
  `
})
export class BillingPlaceholderComponent {}
