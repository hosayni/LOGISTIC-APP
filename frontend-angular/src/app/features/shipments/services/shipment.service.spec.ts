import '@angular/compiler';
import { Injector, runInInjectionContext } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { ShipmentService } from './shipment.service';
import { environment } from '../../../../environments/environment';

describe('ShipmentService', () => {
  const createService = () => {
    const httpMock = {
      get: vi.fn(() => of({})),
      post: vi.fn(() => of({})),
      patch: vi.fn(() => of({})),
      put: vi.fn(() => of({}))
    };
    const injector = Injector.create({
      providers: [{ provide: HttpClient, useValue: httpMock }]
    });
    const service = runInInjectionContext(injector, () => new ShipmentService());
    return { service, httpMock };
  };

  it('sends Idempotency-Key header on createShipment', () => {
    const { service, httpMock } = createService();

    service.createShipment(
      {
        clientId: 1,
        originAddress: 'Casa',
        destinationAddress: 'Rabat',
        priority: 'EXPRESS',
        parcels: [{ weightKg: 2, volumeM3: 0.02, fragile: false }]
      },
      'idem-uuid-001'
    );

    expect(httpMock.post).toHaveBeenCalledTimes(1);
    const [url, , options] = httpMock.post.mock.calls[0] as unknown as [
      string,
      unknown,
      { headers: HttpHeaders }
    ];
    expect(url).toBe(`${environment.apiUrl}/shipments`);
    expect(options.headers.get('Idempotency-Key')).toBe('idem-uuid-001');
  });

  it('calls PATCH /cod when updating COD amount', () => {
    const { service, httpMock } = createService();

    service.updateCodAmount(12, 420);

    expect(httpMock.patch).toHaveBeenCalledWith(`${environment.apiUrl}/shipments/12/cod`, {
      codAmount: 420
    });
  });

  it('calls POST /quote with priority and parcels', () => {
    const { service, httpMock } = createService();
    const parcels = [{ weightKg: 3, volumeM3: 0.04, fragile: true }];

    service.calculateQuote('STANDARD', parcels);

    expect(httpMock.post).toHaveBeenCalledWith(`${environment.apiUrl}/shipments/quote`, {
      priority: 'STANDARD',
      parcels
    });
  });

  it('downloads ZPL label with ZPL_203DPI format query param', () => {
    const { service, httpMock } = createService();

    service.downloadLabelZpl(9);

    expect(httpMock.get).toHaveBeenCalledWith(
      `${environment.apiUrl}/shipments/9/labels/download?format=ZPL_203DPI`,
      { responseType: 'blob' }
    );
  });

  it('passes status and trackingCode params in getShipments', () => {
    const { service, httpMock } = createService();

    service.getShipments({ status: 'FAILED', trackingCode: 'SL-99', page: 1, size: 10 });

    const [url, options] = httpMock.get.mock.calls[0] as unknown as [string, { params: HttpParams }];
    expect(url).toBe(`${environment.apiUrl}/shipments`);
    expect(options.params.get('status')).toBe('FAILED');
    expect(options.params.get('trackingCode')).toBe('SL-99');
    expect(options.params.get('page')).toBe('1');
  });
});
