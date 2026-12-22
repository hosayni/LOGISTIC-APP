import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthService } from '../../../../core/services/auth.service';
import {
  Assignment,
  AssignmentStatus,
  AvailableVehicle,
  Driver,
  DriverStatus,
  ShipmentSummary
} from '../../models/driver.model';
import { DriverService } from '../../services/driver.service';

type ActiveTab = 'drivers' | 'assignments' | 'missions';

@Component({
  selector: 'app-drivers-page',
  standalone: true,
  imports: [ReactiveFormsModule, DatePipe],
  templateUrl: './drivers-page.component.html'
})
export class DriversPageComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly driverService = inject(DriverService);
  private readonly authService = inject(AuthService);

  readonly userRole = computed(() => this.authService.userRole());
  readonly currentUser = computed(() => this.authService.currentUser());
  readonly isAdmin = computed(() => this.authService.userRole() === 'ADMIN');
  readonly isDriver = computed(() => this.authService.userRole() === 'DRIVER');

  readonly activeTab = signal<ActiveTab>('drivers');
  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  readonly drivers = signal<Driver[]>([]);
  readonly assignments = signal<Assignment[]>([]);
  readonly myMissions = signal<Assignment[]>([]);
  readonly myDriverProfile = signal<Driver | null>(null);
  readonly availableVehicles = signal<AvailableVehicle[]>([]);
  readonly shipments = signal<ShipmentSummary[]>([]);

  readonly searchTerm = signal('');
  readonly statusFilter = signal<DriverStatus | 'ALL'>('ALL');
  readonly showDriverForm = signal(false);
  readonly editingDriverId = signal<number | null>(null);

  readonly driverStatuses: DriverStatus[] = ['AVAILABLE', 'ON_DELIVERY', 'OFF_DUTY'];

  readonly driverForm = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.maxLength(150)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(180)]],
    phone: ['', [Validators.required, Validators.maxLength(40)]],
    licenseNumber: ['', [Validators.required, Validators.maxLength(60)]],
    licenseCategory: ['C', [Validators.required, Validators.maxLength(20)]],
    status: ['AVAILABLE' as DriverStatus, Validators.required]
  });

  readonly assignmentForm = this.fb.nonNullable.group({
    driverId: ['', [Validators.required, Validators.min(1)]],
    vehicleId: ['', [Validators.required, Validators.min(1)]],
    shipmentId: ['', [Validators.required, Validators.min(1)]],
    notes: ['', [Validators.maxLength(500)]]
  });

  readonly availableDrivers = computed(() =>
    this.drivers().filter((d) => d.status === 'AVAILABLE')
  );

  readonly filteredDrivers = computed(() => {
    const query = this.searchTerm().trim().toLowerCase();
    const status = this.statusFilter();
    return this.drivers().filter((d) => {
      const matchesStatus = status === 'ALL' || d.status === status;
      const matchesQuery =
        !query ||
        d.fullName.toLowerCase().includes(query) ||
        d.email.toLowerCase().includes(query) ||
        d.licenseNumber.toLowerCase().includes(query) ||
        d.licenseCategory.toLowerCase().includes(query);
      return matchesStatus && matchesQuery;
    });
  });

  readonly stats = computed(() => {
    const list = this.drivers();
    return {
      total: list.length,
      available: list.filter((d) => d.status === 'AVAILABLE').length,
      onDelivery: list.filter((d) => d.status === 'ON_DELIVERY').length,
      activeAssignments: this.assignments().filter((a) => a.status === 'ACTIVE').length
    };
  });

  readonly driverNameById = computed(() => {
    const map = new Map<number, string>();
    for (const d of this.drivers()) {
      map.set(d.id, d.fullName);
    }
    return map;
  });

  readonly activeMissions = computed(() =>
    this.myMissions().filter((m) => m.status === 'ACTIVE')
  );

  readonly completedMissions = computed(() =>
    this.myMissions().filter((m) => m.status !== 'ACTIVE')
  );

  ngOnInit(): void {
    if (this.isDriver()) {
      this.activeTab.set('missions');
      this.loadDriverMissions();
    } else {
      this.activeTab.set('drivers');
      this.loadAdminData();
    }
  }

  switchTab(tab: ActiveTab): void {
    this.clearMessages();
    this.activeTab.set(tab);
    if (tab === 'assignments' && this.isAdmin()) {
      this.loadAssignmentReferences();
    }
    if (tab === 'missions') {
      this.loadDriverMissions();
    }
  }

  loadAdminData(): void {
    this.loading.set(true);
    this.clearMessages();
    this.driverService.getAllDrivers().subscribe({
      next: (data) => {
        this.drivers.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(
          this.extractErrorMessage(err, 'Impossible de charger la liste des chauffeurs.')
        );
      }
    });
    this.driverService.getAllAssignments().subscribe({
      next: (data) => this.assignments.set(data),
      error: () => this.assignments.set([])
    });
    this.loadAssignmentReferences();
  }

  loadAssignmentReferences(): void {
    this.driverService.getAvailableVehicles().subscribe({
      next: (vehicles) => this.availableVehicles.set(vehicles)
    });
    this.driverService.getShipments().subscribe({
      next: (shipments) => this.shipments.set(shipments)
    });
  }

  loadDriverMissions(): void {
    this.loading.set(true);
    this.clearMessages();
    const email = this.currentUser()?.email;
    if (!email) {
      this.loading.set(false);
      this.errorMessage.set('Aucun email utilisateur détecté dans la session.');
      return;
    }

    if (this.isAdmin()) {
      this.driverService.getAllAssignments().subscribe({
        next: (data) => {
          this.myMissions.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(
            this.extractErrorMessage(err, 'Impossible de charger les missions.')
          );
        }
      });
      return;
    }

    this.driverService.getDriverByEmail(email).subscribe({
      next: (driver) => {
        this.myDriverProfile.set(driver);
        this.driverService.getAssignmentsByDriver(driver.id).subscribe({
          next: (missions) => {
            this.myMissions.set(missions);
            this.loading.set(false);
          },
          error: (err) => {
            this.loading.set(false);
            this.errorMessage.set(
              this.extractErrorMessage(err, 'Impossible de charger vos missions.')
            );
          }
        });
      },
      error: (err) => {
        this.loading.set(false);
        this.myDriverProfile.set(null);
        this.myMissions.set([]);
        this.errorMessage.set(
          this.extractErrorMessage(
            err,
            `Aucun profil chauffeur associé à ${email}. Demandez à un administrateur de créer votre fiche.`
          )
        );
      }
    });
  }

  openCreateDriver(): void {
    this.clearMessages();
    this.editingDriverId.set(null);
    this.driverForm.reset({
      fullName: '',
      email: '',
      phone: '',
      licenseNumber: '',
      licenseCategory: 'C',
      status: 'AVAILABLE'
    });
    this.showDriverForm.set(true);
  }

  openEditDriver(driver: Driver): void {
    this.clearMessages();
    this.editingDriverId.set(driver.id);
    this.driverForm.reset({
      fullName: driver.fullName,
      email: driver.email,
      phone: driver.phone,
      licenseNumber: driver.licenseNumber,
      licenseCategory: driver.licenseCategory,
      status: driver.status
    });
    this.showDriverForm.set(true);
  }

  closeDriverForm(): void {
    this.showDriverForm.set(false);
    this.editingDriverId.set(null);
  }

  submitDriver(): void {
    if (this.driverForm.invalid) {
      this.driverForm.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const payload = this.driverForm.getRawValue();
    const editingId = this.editingDriverId();

    const request$ = editingId
      ? this.driverService.updateDriver(editingId, payload)
      : this.driverService.createDriver(payload);

    request$.subscribe({
      next: () => {
        this.submitting.set(false);
        this.showDriverForm.set(false);
        this.editingDriverId.set(null);
        this.successMessage.set(
          editingId ? 'Chauffeur mis à jour avec succès.' : 'Chauffeur créé avec succès.'
        );
        this.loadAdminData();
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMessage.set(
          this.extractErrorMessage(err, "Erreur lors de l'enregistrement du chauffeur.")
        );
      }
    });
  }

  changeDriverStatus(driver: Driver, event: Event): void {
    const newStatus = (event.target as HTMLSelectElement).value as DriverStatus;
    if (newStatus === driver.status) {
      return;
    }
    this.clearMessages();
    this.driverService.updateDriverStatus(driver.id, newStatus).subscribe({
      next: (updated) => {
        this.drivers.update((list) => list.map((d) => (d.id === updated.id ? updated : d)));
        this.successMessage.set(`Statut de ${updated.fullName} passé à ${updated.status}.`);
      },
      error: (err) => {
        this.errorMessage.set(
          this.extractErrorMessage(err, 'Impossible de modifier le statut du chauffeur.')
        );
      }
    });
  }

  submitAssignment(): void {
    if (this.assignmentForm.invalid) {
      this.assignmentForm.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const raw = this.assignmentForm.getRawValue();

    this.driverService
      .createAssignment({
        driverId: Number(raw.driverId),
        vehicleId: Number(raw.vehicleId),
        shipmentId: Number(raw.shipmentId),
        notes: raw.notes?.trim() || undefined
      })
      .subscribe({
        next: (created) => {
          this.submitting.set(false);
          this.assignmentForm.reset({ driverId: '', vehicleId: '', shipmentId: '', notes: '' });
          this.successMessage.set(
            `Affectation #${created.id} créée avec succès ! Statuts synchronisés (chauffeur ON_DELIVERY, véhicule IN_USE, expédition ASSIGNED).`
          );
          this.loadAdminData();
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(
            this.extractErrorMessage(
              err,
              "Échec de l'affectation. Vérifiez la disponibilité du chauffeur et des services distants."
            )
          );
        }
      });
  }

  completeAssignment(assignment: Assignment): void {
    if (!confirm(`Clôturer la mission #${assignment.id} et libérer le chauffeur et le véhicule ?`)) {
      return;
    }
    this.clearMessages();
    this.driverService.completeAssignment(assignment.id).subscribe({
      next: () => {
        this.successMessage.set(
          `Mission #${assignment.id} clôturée. Chauffeur et véhicule automatiquement libérés (AVAILABLE).`
        );
        if (this.activeTab() === 'missions') {
          this.loadDriverMissions();
        }
        if (this.isAdmin()) {
          this.loadAdminData();
        }
      },
      error: (err) => {
        this.errorMessage.set(
          this.extractErrorMessage(err, 'Impossible de clôturer cette affectation.')
        );
      }
    });
  }

  onSearch(event: Event): void {
    this.searchTerm.set((event.target as HTMLInputElement).value);
  }

  onStatusFilter(event: Event): void {
    this.statusFilter.set((event.target as HTMLSelectElement).value as DriverStatus | 'ALL');
  }

  driverLabel(driverId: number): string {
    return this.driverNameById().get(driverId) ?? `Chauffeur #${driverId}`;
  }

  vehicleLabel(vehicle: AvailableVehicle): string {
    const plate = vehicle.plateNumber ?? vehicle.registrationNumber ?? `#${vehicle.id}`;
    const desc = [vehicle.brand, vehicle.model, vehicle.type].filter(Boolean).join(' ');
    return desc ? `${plate} — ${desc}` : plate;
  }

  driverStatusBadgeClass(status: DriverStatus): string {
    switch (status) {
      case 'AVAILABLE':
        return 'bg-emerald-50 text-emerald-700 border-emerald-200';
      case 'ON_DELIVERY':
        return 'bg-amber-50 text-amber-700 border-amber-200';
      case 'OFF_DUTY':
        return 'bg-slate-100 text-slate-600 border-slate-200';
    }
  }

  assignmentStatusBadgeClass(status: AssignmentStatus): string {
    switch (status) {
      case 'ACTIVE':
        return 'bg-sky-50 text-sky-700 border-sky-200';
      case 'COMPLETED':
        return 'bg-emerald-50 text-emerald-700 border-emerald-200';
      case 'CANCELLED':
        return 'bg-rose-50 text-rose-700 border-rose-200';
    }
  }

  private clearMessages(): void {
    this.errorMessage.set(null);
    this.successMessage.set(null);
  }

  private extractErrorMessage(err: any, fallback: string): string {
    return err?.error?.message ?? fallback;
  }
}
