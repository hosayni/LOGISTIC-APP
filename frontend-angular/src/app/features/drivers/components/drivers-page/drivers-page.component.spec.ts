import { ShipmentService } from '../../../shipments/services/shipment.service';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../../../core/services/auth.service';
import { DriverService } from '../../services/driver.service';
import { Router, provideRouter } from '@angular/router';
import { AppComponent } from '../../../../app.component';
import { DRIVERS_ROUTES } from '../../drivers.routes';

describe('Driver missions', () => {
  it('separates history from delivery actions and refreshes the list', async () => {
    const user = { id: 1, fullName: 'Test Driver', email: 'test@example.org', status: 'ON_DELIVERY' };
    const getAssignmentsByDriver = vi.fn(() => of([
      { id: 1, shipmentId: 12, status: 'ACTIVE', notes: 'Entrée nord' },
      { id: 3, shipmentId: 56, status: 'ACTIVE' },
      { id: 2, shipmentId: 34, status: 'COMPLETED' },
    ]));
    TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [
        provideRouter([{ path: 'drivers', children: DRIVERS_ROUTES }]),
        { provide: ShipmentService, useValue: {
          getShipmentById: (id: number) => of({ destinationAddress: 'Rue ' + id, trackingCode: 'TR' + id, parcels: [] })
        } },
        { provide: AuthService, useValue: { isAuthenticated: () => true, hasRole: () => true, userRole: () => 'DRIVER', currentUser: () => user } },
        { provide: DriverService, useValue: {
          getDriverByEmail: () => of(user),
          payment: () => of({paymentMode: 'PREPAID'}),
          getAssignmentsByDriver,
          getDeliveryProofs: () => of([]),
          getDeliveryAttempts: () => of([{ id: 1, attemptNumber: 1, failureReason: 'CUSTOMER_ABSENT' }]),
        } },
      ],
    });
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/drivers');
    await fixture.whenStable();
    const page: HTMLElement = fixture.nativeElement;
    function click(label: string) {
      const button = Array.from(page.querySelectorAll('button')).find(
        b => b.textContent.includes(label) || b.getAttribute('aria-label') === label
      );
      expect(button, label).toBeDefined();
      button!.click();
      fixture.detectChanges();
    }

    fixture.detectChanges();
    expect(page.textContent).toContain('Entrée nord');
    expect(page.textContent).toContain('Rue 12');
    expect(page.textContent).not.toContain('Expédition #34');
    const search = page.querySelector<HTMLInputElement>('input[type=search]')!;
    search.value = '99';
    search.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    click('Effacer la recherche');
    expect(page.textContent).toContain('Expédition #56');
    search.value = '#12';
    search.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(page.textContent).not.toContain('Expédition #56');
    click('Preuve et encaissement');
    expect(page.textContent).toContain('Valider le colis #12');
    expect(page.textContent).toContain('Ouvrir la caméra');
    click('Fermer');
    click('Historique');
    await fixture.whenStable();
    expect(router.url).toBe('/drivers/history');
    expect(page.textContent).toContain('Colis #34');
    expect(page.textContent).not.toContain('Valider avec photo');
    click('Preuves et tentatives');
    expect(page.textContent).toContain('Client absent');
    click('À livrer');
    await fixture.whenStable();
    click('Actualiser');
    expect(getAssignmentsByDriver).toHaveBeenCalledTimes(4);
    expect(page.textContent).toContain('Expédition #12');
    await router.navigateByUrl('/drivers/profile');
    await fixture.whenStable();
    expect(page.textContent).toContain(user.email);
    expect(page.textContent).not.toContain('Valider avec photo');
    expect(getAssignmentsByDriver).toHaveBeenCalledTimes(4);
  });

  it('loads ePOD images via authenticated blob URL and revokes on destroy', async () => {
    const user = { id: 1, fullName: 'Test Driver', email: 'test@example.org', status: 'ON_DELIVERY' };
    const getProofFileBlob = vi.fn(() => of(new Blob(['png'], { type: 'image/png' })));
    const createObjectURL = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:mock-proof-9');
    const revokeObjectURL = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
    TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [
        provideRouter([{ path: 'drivers', children: DRIVERS_ROUTES }]),
        { provide: ShipmentService, useValue: {
          getShipmentById: (id: number) => of({ destinationAddress: 'Rue ' + id, trackingCode: 'TR' + id, parcels: [] })
        } },
        { provide: AuthService, useValue: { isAuthenticated: () => true, hasRole: () => true, userRole: () => 'DRIVER', currentUser: () => user } },
        { provide: DriverService, useValue: {
          getDriverByEmail: () => of(user),
          payment: () => of({ paymentMode: 'PREPAID' }),
          getAssignmentsByDriver: () => of([{ id: 1, shipmentId: 12, status: 'ACTIVE' }]),
          getDeliveryProofs: () => of([{
            id: 9,
            assignmentId: 1,
            proofType: 'PHOTO',
            originalFilename: 'pod.png',
            contentType: 'image/png',
            fileSize: 3,
            downloadUrl: '/api/assignments/1/pod/9/file',
            capturedAt: '2026-12-30T08:00:00Z'
          }]),
          getDeliveryAttempts: () => of([]),
          getProofFileBlob,
          getProofFileUrl: (url: string) => url,
        } },
      ],
    });
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/drivers');
    await fixture.whenStable();
    fixture.detectChanges();
    const page: HTMLElement = fixture.nativeElement;
    const btn = Array.from(page.querySelectorAll('button')).find(b => b.textContent.includes('Preuve et encaissement'));
    expect(btn).toBeDefined();
    btn!.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(getProofFileBlob).toHaveBeenCalledWith('/api/assignments/1/pod/9/file');
    const img = page.querySelector<HTMLImageElement>('img[alt="pod.png"]');
    expect(img).not.toBeNull();
    expect(img!.getAttribute('src')).toBe('blob:mock-proof-9');

    fixture.destroy();
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:mock-proof-9');
    createObjectURL.mockRestore();
    revokeObjectURL.mockRestore();
  });
});
