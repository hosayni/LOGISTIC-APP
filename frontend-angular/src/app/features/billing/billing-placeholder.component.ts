import { Component } from '@angular/core';

@Component({
  selector: 'app-billing-placeholder',
  standalone: true,
  template: `
    <section class="surface empty-panel max-w-2xl mx-auto">
      <span class="empty-icon" aria-hidden="true">▤</span>
      <span class="module-status pending">En attente</span>
      <h2 class="page-heading mt-4">Facturation &amp; Rapports</h2>
      <p class="muted mt-3">Ce module sera disponible après son intégration.</p>
    </section>
  `
})
export class BillingPlaceholderComponent {}
