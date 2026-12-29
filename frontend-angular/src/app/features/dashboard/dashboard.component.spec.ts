import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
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
});
