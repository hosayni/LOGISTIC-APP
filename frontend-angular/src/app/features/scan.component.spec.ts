import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, ActivatedRoute, convertToParamMap } from '@angular/router';
import { describe, expect, it } from 'vitest';
import { AuthService } from '../core/services/auth.service';
import { ScanComponent } from './scan.component';

describe('Hub parcel scan', () => {
  it('requires and sends the route plan for HUB_RECEIVE', () => {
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
});
