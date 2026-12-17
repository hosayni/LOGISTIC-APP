import { Routes } from '@angular/router';
import { roleGuard } from '../../core/guards/role.guard';

export const TRACKING_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./components/tracking-search/tracking-search.component')
        .then(m => m.TrackingSearchComponent)
  },
  {
    path: 'delays',
    canActivate: [roleGuard(['ADMIN'])],
    loadComponent: () =>
      import('./components/tracking-delays/tracking-delays.component')
        .then(m => m.TrackingDelaysComponent)
  }
];
