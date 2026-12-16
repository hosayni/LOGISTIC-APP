import { Routes } from '@angular/router';

export const BILLING_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./billing-placeholder.component').then((m) => m.BillingPlaceholderComponent)
  }
];
