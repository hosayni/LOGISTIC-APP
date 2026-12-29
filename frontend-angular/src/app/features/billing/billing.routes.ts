import { Routes } from '@angular/router';
import { BillingPageComponent } from './billing-page.component';
import { PaymentSimulationComponent } from './components/payment-simulation.component';
export const BILLING_ROUTES: Routes = [
  { path: '', component: BillingPageComponent },
  { path: 'pay/:id', component: PaymentSimulationComponent }
];
