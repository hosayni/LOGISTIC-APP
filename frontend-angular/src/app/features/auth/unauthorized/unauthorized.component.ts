import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-unauthorized',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="min-h-[70vh] flex items-center justify-center">
      <div class="max-w-md w-full bg-white rounded-2xl border border-slate-200 shadow-sm p-8 text-center">
        <div class="w-14 h-14 mx-auto rounded-full bg-red-50 text-red-600 flex items-center justify-center text-xl font-bold">
          403
        </div>
        <h2 class="mt-4 text-xl font-bold text-slate-900">Accès non autorisé</h2>
        <p class="mt-2 text-sm text-slate-600">
          Votre rôle actuel ne permet pas d'accéder à cette ressource.
        </p>
        <a
          routerLink="/dashboard"
          class="inline-block mt-6 px-5 py-2.5 rounded-lg bg-emsi text-white text-sm font-semibold hover:bg-emsi-dark transition-colors"
        >
          Retour au tableau de bord
        </a>
      </div>
    </div>
  `
})
export class UnauthorizedComponent {}
