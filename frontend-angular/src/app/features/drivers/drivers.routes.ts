import { Routes } from '@angular/router';

export const DRIVERS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./components/drivers-page/drivers-page.component').then((m) => m.DriversPageComponent)
  }
];
