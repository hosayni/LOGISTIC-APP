import { Routes } from '@angular/router';

export const VEHICLES_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./components/vehicles-page/vehicles-page.component').then(
        (m) => m.VehiclesPageComponent
      )
  }
];
