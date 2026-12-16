import { Routes } from '@angular/router';

export const TRACKING_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./tracking-placeholder.component').then((m) => m.TrackingPlaceholderComponent)
  }
];
