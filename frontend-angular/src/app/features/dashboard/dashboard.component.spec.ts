import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { describe, expect, it } from 'vitest';
import { AuthService } from '../../core/services/auth.service';
import { ExtendedShipmentStatus, ShipmentResponse } from '../shipments/models/shipment.model';
import { DashboardComponent } from './dashboard.component';

describe('Dashboard shipment status distribution', () => {
  it('keeps shipment delays, cancellations and returns separate', () => {
    TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { userRole: () => 'ADMIN', currentUser: () => null } }]
    });
    const component = TestBed.createComponent(DashboardComponent).componentInstance;
    const statuses: ExtendedShipmentStatus[] = ['CREATED', 'IN_TRANSIT', 'DELIVERED', 'DELAYED', 'CANCELLED', 'CANCELLED', 'FAILED', 'RETURNED'];
    const content = statuses.map((status, index) => ({ id: index + 1, status } as ShipmentResponse));
    component.shipmentsPage.set({content, totalElements: content.length, totalPages: 1, number: 0, size: content.length});
    expect(component.statusSegments().map(segment => segment.count)).toEqual([1, 1, 1, 1, 2, 2]);
    expect(component.statusSegments().reduce((sum, segment) => sum + segment.count, 0)).toBe(content.length);
  });

  it('loads map positions via batch /tracking/summaries without individual 404 calls', () => {
    TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: AuthService, useValue: { userRole: () => 'ADMIN', currentUser: () => null } }]
    });
    const fixture = TestBed.createComponent(DashboardComponent);
    const component = fixture.componentInstance;
    const http = TestBed.inject(HttpTestingController);
    const shipments = [
      { id: 1, status: 'IN_TRANSIT' } as ShipmentResponse,
      { id: 3, status: 'ASSIGNED' } as ShipmentResponse,
      { id: 7, status: 'OUT_FOR_DELIVERY' } as ShipmentResponse,
    ];
    (component as any).loadMap(shipments);
    const req = http.expectOne(r => r.url.endsWith('/tracking/summaries') && r.params.get('shipmentIds') === '1,3,7');
    req.flush([
      { shipmentId: 1, currentStatus: 'IN_TRANSIT', latitude: 33.57, longitude: -7.59 },
    ]);
    expect(component.mapMissing()).toBe(2);
    expect(component.mapUnavailable()).toBe(0);
    expect(component.mapPositions().length).toBe(1);
    http.verify();
  });
});
