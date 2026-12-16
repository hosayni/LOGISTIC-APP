import { Routes } from '@angular/router';

export const SHIPMENTS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./shipments-placeholder.component').then((m) => m.ShipmentsPlaceholderComponent)
  }
];
