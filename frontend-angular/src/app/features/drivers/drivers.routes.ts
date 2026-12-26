import { Routes } from '@angular/router';
import { roleGuard } from '../../core/guards/role.guard';

const loadComponent = () =>
  import('./components/drivers-page/drivers-page.component').then(m => m.DriversPageComponent);

export const DRIVERS_ROUTES: Routes = [
  { path: '', loadComponent },
  { path: 'history', canActivate: [roleGuard(['DRIVER'])], data: { view: 'history' }, loadComponent },
  { path: 'profile', canActivate: [roleGuard(['DRIVER'])], data: { view: 'profile' }, loadComponent }
];
