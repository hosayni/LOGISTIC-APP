import { Routes } from '@angular/router';

export const VEHICLES_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./vehicles-placeholder.component').then((m) => m.VehiclesPlaceholderComponent)
  }
];
