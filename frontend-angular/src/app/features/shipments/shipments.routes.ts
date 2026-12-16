import { Routes } from '@angular/router';

export const SHIPMENTS_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./components/shipment-list/shipment-list.component').then(
        (m) => m.ShipmentListComponent
      )
  },
  {
    path: 'new',
    loadComponent: () =>
      import('./components/shipment-form/shipment-form.component').then(
        (m) => m.ShipmentFormComponent
      )
  }
];
