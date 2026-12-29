import '@angular/compiler';
import { Injector, runInInjectionContext } from '@angular/core';
import { FormBuilder } from '@angular/forms';
import { Router } from '@angular/router';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { ClientService } from '../../../clients/services/client.service';
import { ShipmentFormComponent } from './shipment-form.component';
import { ShipmentService } from '../../services/shipment.service';
import { AuthService } from '../../../../core/services/auth.service';
import { ToastService } from '../../../../core/services/toast.service';

describe('ShipmentFormComponent', () => {
  it('calculates volumetric weight (L x W x H / 5000), billable weight, and COD fee', () => {
    const mockService = {
      calculateQuote: vi.fn(() =>
        of({ totalActualWeightKg: 2, totalVolumetricWeightKg: 3.2, totalBillableWeightKg: 3.2, parcels: [] })
      ),
      createShipment: vi.fn()
    };
    const mockAuth = { currentUser: () => ({ userId: 1 }) };
    const mockToast = { info: vi.fn(), success: vi.fn(), error: vi.fn() };

    const injector = Injector.create({
      providers: [
        { provide: FormBuilder, useValue: new FormBuilder() },
        { provide: Router, useValue: { navigate: vi.fn() } },
        { provide: ClientService, useValue: { getAll: () => of([
          {id: 9, addresses: [{type: 'SHIPPING', street: 'Rue A', city: 'Rabat', country: 'Maroc'}]},
          {id: 10, addresses: []}
        ]) } },
        { provide: ShipmentService, useValue: mockService },
        { provide: AuthService, useValue: mockAuth },
        { provide: ToastService, useValue: mockToast }
      ]
    });

    const component = runInInjectionContext(injector, () => new ShipmentFormComponent());
    expect(component.form.controls.clientId.invalid).toBe(true);
    component.selectSender(9);
    expect(component.form.controls.originAddress.value).toBe('Rue A, Rabat, Maroc');
    component.selectSender(10);
    expect(component.form.controls.originAddress.value).toBe('');
    component.parcels.at(0).patchValue({ weightKg: 2, lengthCm: 40, widthCm: 20, heightCm: 20 });

    expect(component.parcelVolumetricWeight(0)).toBe(3.2);
    expect(component.parcelBillableWeight(0)).toBe(3.2);
    expect(component.totalBillableWeight()).toBe(3.2);

    component.setPaymentMode('COD');
    component.form.controls.codAmount.setValue(250);
    expect(component.estimatedCodFee()).toBe(10);

    component.form.controls.codAmount.setValue(1000);
    expect(component.estimatedCodFee()).toBe(20);

    component.requestServerQuote();
    expect(mockService.calculateQuote).toHaveBeenCalledTimes(1);
    expect(component.serverQuote()?.totalBillableWeightKg).toBe(3.2);
  });
});
