import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { roleGuard } from './core/guards/role.guard';
import { MainLayoutComponent } from './layout/main-layout/main-layout.component';

export const routes: Routes = [
  { path: 'track/:token', loadComponent: () => import('./features/tracking/components/public-tracking/public-tracking.component').then(m => m.PublicTrackingComponent) },
  { path: 'pay/:token', loadComponent: () => import('./features/billing/components/payment-simulation.component').then(m => m.PaymentSimulationComponent) },
  {
    path: 'login',
    loadComponent: () =>
      import('./features/auth/login/login.component').then((m) => m.LoginComponent)
  },
  {
    path: 'register',
    loadComponent: () =>
      import('./features/auth/register/register.component').then((m) => m.RegisterComponent)
  },
  {
    path: '',
    component: MainLayoutComponent,
    canActivate: [authGuard],
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      {
        path: 'dashboard',
        loadComponent: () =>
          import('./features/dashboard/dashboard.component').then((m) => m.DashboardComponent)
      },
      {
        path: 'users',
        canActivate: [roleGuard(['ADMIN'])],
        loadChildren: () =>
          import('./features/users/users.routes').then((m) => m.USERS_ROUTES)
      },
      {
        path: 'clients',
        canActivate: [roleGuard(['ADMIN'])],
        loadChildren: () =>
          import('./features/clients/clients.routes').then((m) => m.CLIENTS_ROUTES)
      },
      {
        path: 'profile',
        canActivate: [roleGuard(['CLIENT'])],
        loadComponent: () =>
          import('./features/clients/components/client-profile/client-profile.component').then((m) => m.ClientProfileComponent)
      },
      {
        path: 'shipments',
        canActivate: [roleGuard(['ADMIN', 'CLIENT', 'DRIVER'])],
        loadChildren: () =>
          import('./features/shipments/shipments.routes').then((m) => m.SHIPMENTS_ROUTES)
      },
      {
        path: 'vehicles',
        canActivate: [roleGuard(['ADMIN'])],
        loadChildren: () =>
          import('./features/vehicles/vehicles.routes').then((m) => m.VEHICLES_ROUTES)
      },
      {
        path: 'scan',
        canActivate: [roleGuard(['ADMIN', 'DRIVER'])],
        loadComponent: () => import('./features/scan.component').then(m => m.ScanComponent)
      },
      {
        path: 'dispatch',
        canActivate: [roleGuard(['ADMIN'])],
        loadComponent: () => import('./features/drivers/components/drivers-page/drivers-page.component').then(m => m.DriversPageComponent)
      },
      {
        path: 'drivers',
        canActivate: [roleGuard(['ADMIN', 'DRIVER'])],
        loadChildren: () =>
          import('./features/drivers/drivers.routes').then((m) => m.DRIVERS_ROUTES)
      },
      {
        path: 'tracking',
        canActivate: [roleGuard(['ADMIN', 'CLIENT', 'DRIVER'])],
        loadChildren: () =>
          import('./features/tracking/tracking.routes').then((m) => m.TRACKING_ROUTES)
      },
      {
        path: 'billing',
        canActivate: [roleGuard(['ADMIN', 'CLIENT'])],
        loadChildren: () =>
          import('./features/billing/billing.routes').then((m) => m.BILLING_ROUTES)
      },
      {
        path: 'unauthorized',
        loadComponent: () =>
          import('./features/auth/unauthorized/unauthorized.component').then(
            (m) => m.UnauthorizedComponent
          )
      }
    ]
  },
  { path: '**', redirectTo: 'dashboard' }
];
