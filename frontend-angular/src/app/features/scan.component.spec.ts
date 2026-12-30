import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, ActivatedRoute, convertToParamMap } from '@angular/router';
import { describe, expect, it } from 'vitest';
import { AuthService } from '../core/services/auth.service';
import { ScanComponent } from './scan.component';

function setupScan() {
  TestBed.configureTestingModule({
    imports: [ScanComponent],
    providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      { provide: AuthService, useValue: { userRole: () => 'ADMIN', currentUser: () => ({userId: 1}) } },
      { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({}) } } }]
  });
  const fixture = TestBed.createComponent(ScanComponent);
  fixture.detectChanges();
  const component = fixture.componentInstance;
  const http = TestBed.inject(HttpTestingController);
  http.expectOne(r => r.url.endsWith('/route-plans/hubs')).flush([{code: 'RABAT-01', label: 'Rabat'}]);
  return { fixture, component, http };
}

describe('Hub parcel scan', () => {
  it('requires and sends the route plan for HUB_RECEIVE', () => {
    const { component, http } = setupScan();
    component.operation = 'HUB_RECEIVE';
    component.hub = 'RABAT-01';
    component.code = 'PCL-123';
    component.submit();
    expect(component.error()).toBe(true);
    http.expectNone(request => request.url.endsWith('/shipments/scans'));
    component.route = 42;
    component.submit();
    const request = http.expectOne(value => value.url.endsWith('/shipments/scans'));
    expect(request.request.body.routePlanId).toBe(42);
    expect(request.request.body.operation).toBe('HUB_RECEIVE');
    request.error(new ProgressEvent('error'));
    expect(component.code).toBe('PCL-123');
    component.submit();
    const replay = http.expectOne(value => value.url.endsWith('/shipments/scans'));
    expect(replay.request.body.eventId).toBe(request.request.body.eventId);
    replay.flush({parcelId: 123, eventId: 'qa', operation: 'HUB_RECEIVE', hub: 'RABAT-01'});
    http.verify();
  });

  it('loads scan history for lowercase parcel codes', () => {
    const { component, http } = setupScan();
    component.code = 'pcl-123';
    component.history();
    const req = http.expectOne(r => r.url.endsWith('/shipments/scans/123'));
    req.flush([{ eventId: 'e1', parcelId: 123, operation: 'RECEIVE', hub: 'CASA-01', scannedAt: '2026-12-30T08:00:00Z' }]);
    expect(component.error()).toBe(false);
    expect(component.message()).toBe('1 scan(s)');
    expect(component.events().length).toBe(1);
    http.verify();
  });

  it('resolves shipment tracking codes SL-... to merged parcel scan history', () => {
    const { component, http } = setupScan();
    component.code = 'sl-7198b594';
    component.history();
    const trackingReq = http.expectOne(r => r.url.endsWith('/shipments/tracking/SL-7198B594'));
    trackingReq.flush({ parcels: [{ id: 10 }, { id: 11 }] });
    http.expectOne(r => r.url.endsWith('/shipments/scans/10')).flush([
      { eventId: 'e1', parcelId: 10, operation: 'RECEIVE', hub: 'CASA-01', scannedAt: '2026-12-30T07:00:00Z' }
    ]);
    http.expectOne(r => r.url.endsWith('/shipments/scans/11')).flush([
      { eventId: 'e2', parcelId: 11, operation: 'LOAD', hub: 'CASA-01', scannedAt: '2026-12-30T09:00:00Z' }
    ]);
    expect(component.error()).toBe(false);
    expect(component.message()).toBe('2 scan(s) pour SL-7198B594');
    expect(component.events().map(e => e.eventId)).toEqual(['e2', 'e1']);
    http.verify();
  });

  it('distinguishes empty input from invalid format and falls back to DOM value', () => {
    const { component, http } = setupScan();
    component.code = '';
    component.field.nativeElement.value = '';
    component.history();
    expect(component.error()).toBe(true);
    expect(component.message()).toContain('Saisissez le code du colis');

    component.code = 'ABC-XYZ';
    component.history();
    expect(component.error()).toBe(true);
    expect(component.message()).toContain('Format invalide');

    component.code = '';
    component.field.nativeElement.value = 'PCL-45';
    component.history();
    http.expectOne(r => r.url.endsWith('/shipments/scans/45')).flush([]);
    expect(component.error()).toBe(false);
    expect(component.message()).toBe('0 scan(s)');
    http.verify();
  });

  it('prefills parcel code from shipment query parameter on init', () => {
    TestBed.configureTestingModule({
      imports: [ScanComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { userRole: () => 'ADMIN', currentUser: () => ({userId: 1}) } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ shipment: '14', operation: 'DELIVERY_SCAN' }) } } }]
    });
    const fixture = TestBed.createComponent(ScanComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    const http = TestBed.inject(HttpTestingController);
    http.expectOne(r => r.url.endsWith('/route-plans/hubs')).flush([{code: 'HUB-CASA', label: 'Casa'}]);
    http.expectOne(r => r.url.endsWith('/shipments/14')).flush({ parcels: [{ id: 14 }] });
    expect(component.code).toBe('PCL-14');
    http.verify();
  });
});
