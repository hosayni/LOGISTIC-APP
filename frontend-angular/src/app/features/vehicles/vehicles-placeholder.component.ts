import { Component } from '@angular/core';

@Component({
  selector: 'app-vehicles-placeholder',
  standalone: true,
  template: `
    <div class="bg-white rounded-2xl border border-slate-200 p-8 shadow-sm max-w-2xl">
      <span class="px-2.5 py-1 rounded-full text-xs font-semibold bg-emsi-soft text-emsi">
        Membre 3 &bull; vehicle-service (port 8083)
      </span>
      <h2 class="text-2xl font-bold text-slate-900 mt-3">Module Véhicules</h2>
      <p class="text-sm text-slate-600 mt-2">
        Emplacement réservé pour l'implémentation du domaine Véhicules dans
        <code class="px-1.5 py-0.5 rounded bg-slate-100 text-xs">src/app/features/vehicles/</code>.
      </p>
      <p class="text-xs text-slate-500 mt-4">
        Route Gateway pré-configurée : <code class="font-semibold">/api/vehicles/**</code>
      </p>
    </div>
  `
})
export class VehiclesPlaceholderComponent {}
