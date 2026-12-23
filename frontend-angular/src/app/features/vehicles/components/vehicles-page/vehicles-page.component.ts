import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthService } from '../../../../core/services/auth.service';
import {
  MaintenanceLog,
  Vehicle,
  VehicleStatus,
  VehicleType
} from '../../models/vehicle.model';
import { VehicleService } from '../../services/vehicle.service';

@Component({
  selector: 'app-vehicles-page',
  standalone: true,
  imports: [ReactiveFormsModule, DatePipe, DecimalPipe],
  templateUrl: './vehicles-page.component.html'
})
export class VehiclesPageComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly vehicleService = inject(VehicleService);
  private readonly authService = inject(AuthService);

  readonly isAdmin = computed(() => this.authService.userRole() === 'ADMIN');

  readonly vehicleTypes: VehicleType[] = ['TRUCK', 'VAN', 'MOTORCYCLE'];
  readonly vehicleStatuses: VehicleStatus[] = ['AVAILABLE', 'IN_USE', 'MAINTENANCE'];

  readonly vehicles = signal<Vehicle[]>([]);
  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  readonly capacityFilterActive = signal(false);
  readonly showVehicleForm = signal(false);
  readonly editingVehicleId = signal<number | null>(null);

  readonly selectedVehicle = signal<Vehicle | null>(null);
  readonly maintenanceLogs = signal<MaintenanceLog[]>([]);
  readonly loadingMaintenance = signal(false);

  readonly vehicleForm = this.fb.nonNullable.group({
    licensePlate: ['', [Validators.required, Validators.maxLength(40)]],
    type: ['TRUCK' as VehicleType, Validators.required],
    maxWeightKg: [3500, [Validators.required, Validators.min(1)]],
    maxVolumeM3: [12, [Validators.required, Validators.min(0.1)]],
    status: ['AVAILABLE' as VehicleStatus, Validators.required]
  });

  readonly capacityForm = this.fb.group({
    minWeight: [null as number | null],
    minVolume: [null as number | null]
  });

  readonly maintenanceForm = this.fb.nonNullable.group({
    date: [new Date().toISOString().slice(0, 10), Validators.required],
    description: ['', [Validators.required, Validators.maxLength(500)]],
    cost: [0, [Validators.required, Validators.min(0)]]
  });

  readonly stats = computed(() => {
    const list = this.vehicles();
    return {
      total: list.length,
      available: list.filter((v) => v.status === 'AVAILABLE').length,
      inUse: list.filter((v) => v.status === 'IN_USE').length,
      maintenance: list.filter((v) => v.status === 'MAINTENANCE').length
    };
  });

  readonly totalMaintenanceCost = computed(() =>
    this.maintenanceLogs().reduce((sum, item) => sum + Number(item.cost || 0), 0)
  );

  ngOnInit(): void {
    this.loadVehicles();
  }

  loadVehicles(): void {
    this.loading.set(true);
    this.capacityFilterActive.set(false);
    this.clearMessages();
    this.vehicleService.getAll().subscribe({
      next: (data) => {
        this.vehicles.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(
          err?.error?.message ?? 'Impossible de charger la flotte de véhicules.'
        );
      }
    });
  }

  searchByCapacity(): void {
    const { minWeight, minVolume } = this.capacityForm.getRawValue();
    this.loading.set(true);
    this.clearMessages();
    this.vehicleService.getAvailable(minWeight, minVolume).subscribe({
      next: (data) => {
        this.vehicles.set(data);
        this.capacityFilterActive.set(true);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(
          err?.error?.message ?? 'Impossible de filtrer les véhicules disponibles.'
        );
      }
    });
  }

  resetCapacityFilter(): void {
    this.capacityForm.reset({ minWeight: null, minVolume: null });
    this.loadVehicles();
  }

  openCreateVehicle(): void {
    this.clearMessages();
    this.editingVehicleId.set(null);
    this.vehicleForm.reset({
      licensePlate: '',
      type: 'TRUCK',
      maxWeightKg: 3500,
      maxVolumeM3: 12,
      status: 'AVAILABLE'
    });
    this.showVehicleForm.set(true);
  }

  openEditVehicle(vehicle: Vehicle): void {
    this.clearMessages();
    this.editingVehicleId.set(vehicle.id);
    this.vehicleForm.reset({
      licensePlate: vehicle.licensePlate,
      type: vehicle.type,
      maxWeightKg: vehicle.maxWeightKg,
      maxVolumeM3: vehicle.maxVolumeM3,
      status: vehicle.status
    });
    this.showVehicleForm.set(true);
  }

  closeVehicleForm(): void {
    this.showVehicleForm.set(false);
    this.editingVehicleId.set(null);
  }

  submitVehicle(): void {
    if (this.vehicleForm.invalid) {
      this.vehicleForm.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const raw = this.vehicleForm.getRawValue();
    const payload = {
      ...raw,
      maxWeightKg: Number(raw.maxWeightKg),
      maxVolumeM3: Number(raw.maxVolumeM3)
    };
    const editingId = this.editingVehicleId();
    const req$ = editingId
      ? this.vehicleService.update(editingId, payload)
      : this.vehicleService.create(payload);

    req$.subscribe({
      next: () => {
        this.submitting.set(false);
        this.showVehicleForm.set(false);
        this.editingVehicleId.set(null);
        this.successMessage.set(
          editingId ? 'Véhicule mis à jour avec succès.' : 'Véhicule ajouté à la flotte.'
        );
        this.loadVehicles();
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMessage.set(
          err?.error?.message ?? "Erreur lors de l'enregistrement du véhicule."
        );
      }
    });
  }

  changeStatus(vehicle: Vehicle, event: Event): void {
    const newStatus = (event.target as HTMLSelectElement).value as VehicleStatus;
    if (newStatus === vehicle.status) {
      return;
    }
    this.clearMessages();
    this.vehicleService.updateStatus(vehicle.id, newStatus).subscribe({
      next: (updated) => {
        this.vehicles.update((list) => list.map((v) => (v.id === updated.id ? updated : v)));
        if (this.selectedVehicle()?.id === updated.id) {
          this.selectedVehicle.set(updated);
        }
        this.successMessage.set(
          `Statut de ${updated.licensePlate} mis à jour : ${updated.status}.`
        );
      },
      error: (err) => {
        // Réinitialiser la sélection en cas de règle métier violée (ex: MAINTENANCE -> IN_USE)
        (event.target as HTMLSelectElement).value = vehicle.status;
        this.errorMessage.set(
          err?.error?.message ?? 'Transition de statut refusée.'
        );
      }
    });
  }

  openMaintenance(vehicle: Vehicle): void {
    this.selectedVehicle.set(vehicle);
    this.loadingMaintenance.set(true);
    this.maintenanceLogs.set([]);
    this.maintenanceForm.reset({
      date: new Date().toISOString().slice(0, 10),
      description: '',
      cost: 0
    });
    this.vehicleService.getMaintenanceLogs(vehicle.id).subscribe({
      next: (logs) => {
        this.maintenanceLogs.set(logs);
        this.loadingMaintenance.set(false);
      },
      error: (err) => {
        this.loadingMaintenance.set(false);
        this.errorMessage.set(
          err?.error?.message ?? "Impossible de charger le carnet d'entretien."
        );
      }
    });
  }

  closeMaintenance(): void {
    this.selectedVehicle.set(null);
    this.maintenanceLogs.set([]);
  }

  submitMaintenance(): void {
    const vehicle = this.selectedVehicle();
    if (!vehicle || this.maintenanceForm.invalid) {
      this.maintenanceForm.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const raw = this.maintenanceForm.getRawValue();
    this.vehicleService
      .addMaintenanceLog(vehicle.id, {
        date: raw.date,
        description: raw.description,
        cost: Number(raw.cost)
      })
      .subscribe({
        next: (created) => {
          this.submitting.set(false);
          this.maintenanceLogs.update((logs) => [created, ...logs]);
          this.maintenanceForm.reset({
            date: new Date().toISOString().slice(0, 10),
            description: '',
            cost: 0
          });
          // Mettre à jour localement le statut en MAINTENANCE
          const updatedVehicle: Vehicle = { ...vehicle, status: 'MAINTENANCE' };
          this.selectedVehicle.set(updatedVehicle);
          this.vehicles.update((list) =>
            list.map((v) => (v.id === vehicle.id ? updatedVehicle : v))
          );
          this.successMessage.set(
            `Intervention enregistrée. ${vehicle.licensePlate} est passé en MAINTENANCE et ne peut plus être affecté.`
          );
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(
            err?.error?.message ?? "Impossible d'ajouter cette intervention."
          );
        }
      });
  }

  statusBadgeClass(status: VehicleStatus): string {
    switch (status) {
      case 'AVAILABLE':
        return 'bg-emerald-50 text-emerald-700 border-emerald-200';
      case 'IN_USE':
        return 'bg-sky-50 text-sky-700 border-sky-200';
      case 'MAINTENANCE':
        return 'bg-amber-50 text-amber-800 border-amber-200';
    }
  }

  typeLabel(type: VehicleType): string {
    switch (type) {
      case 'TRUCK':
        return 'Camion';
      case 'VAN':
        return 'Fourgon';
      case 'MOTORCYCLE':
        return 'Moto';
    }
  }

  private clearMessages(): void {
    this.errorMessage.set(null);
    this.successMessage.set(null);
  }
}
