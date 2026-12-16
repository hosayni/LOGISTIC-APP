import { Component } from '@angular/core';

@Component({
  selector: 'app-drivers-placeholder',
  standalone: true,
  template: `
    <div class="bg-white rounded-2xl border border-slate-200 p-8 shadow-sm max-w-2xl">
      <span class="px-2.5 py-1 rounded-full text-xs font-semibold bg-emsi-soft text-emsi">
        Membre 4 &bull; driver-service (port 8084)
      </span>
      <h2 class="text-2xl font-bold text-slate-900 mt-3">Module Chauffeurs & Affectations</h2>
      <p class="text-sm text-slate-600 mt-2">
        Emplacement réservé pour l'implémentation du domaine Chauffeurs dans
        <code class="px-1.5 py-0.5 rounded bg-slate-100 text-xs">src/app/features/drivers/</code>.
      </p>
      <p class="text-xs text-slate-500 mt-4">
        Routes Gateway pré-configurées : <code class="font-semibold">/api/drivers/**, /api/assignments/**</code>
      </p>
    </div>
  `
})
export class DriversPlaceholderComponent {}
