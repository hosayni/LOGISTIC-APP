import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { AuthService } from '../../../../core/services/auth.service';
import {
  ComplianceStatus,
  DefectSeverity,
  FuelLog,
  InspectionReport,
  InspectionType,
  MaintenanceLog,
  SafetyStatus,
  Vehicle,
  VehicleDocument,
  VehicleDocumentType,
  VehicleStatus,
  VehicleTco,
  VehicleType
} from '../../models/vehicle.model';
import { VehicleService } from '../../services/vehicle.service';

export type VehicleDetailTab = 'maintenance' | 'documents' | 'dvir' | 'tco';

@Component({
  selector: 'app-vehicles-page',
  standalone: true,
  imports: [ReactiveFormsModule, DatePipe, DecimalPipe],
  templateUrl: './vehicles-page.component.html'
})
export class VehiclesPageComponent implements OnInit, OnDestroy {
  private readonly fb = inject(FormBuilder);
  private readonly vehicleService = inject(VehicleService);
  private readonly authService = inject(AuthService);
  private readonly sanitizer = inject(DomSanitizer);

  readonly isAdmin = computed(() => this.authService.userRole() === 'ADMIN');

  readonly vehicleTypes: VehicleType[] = ['TRUCK', 'VAN', 'MOTORCYCLE'];
  readonly vehicleStatuses: VehicleStatus[] = ['AVAILABLE', 'IN_USE', 'MAINTENANCE'];
  readonly documentTypes: VehicleDocumentType[] = ['INSURANCE', 'REGISTRATION', 'TECHNICAL_INSPECTION'];
  readonly inspectionTypes: InspectionType[] = ['PRE_TRIP', 'POST_TRIP'];
  readonly defectSeverities: DefectSeverity[] = ['MINOR', 'CRITICAL'];
  readonly defectCategories = [
    { value: 'BRAKES', label: 'Freins' },
    { value: 'TIRES', label: 'Pneus' },
    { value: 'LIGHTS', label: 'Phares / Éclairage' },
    { value: 'ENGINE', label: 'Moteur' },
    { value: 'MIRRORS', label: 'Rétroviseurs' },
    { value: 'OTHER', label: 'Autre' }
  ];

  readonly vehicles = signal<Vehicle[]>([]);
  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  readonly capacityFilterActive = signal(false);
  readonly showVehicleForm = signal(false);
  readonly editingVehicleId = signal<number | null>(null);
  readonly vehicleToDelete = signal<Vehicle | null>(null);
  readonly deletingVehicle = signal(false);

  readonly selectedVehicle = signal<Vehicle | null>(null);
  readonly activeTab = signal<VehicleDetailTab>('maintenance');

  // Maintenance
  readonly maintenanceLogs = signal<MaintenanceLog[]>([]);
  readonly loadingMaintenance = signal(false);

  // Documents & Compliance
  readonly documents = signal<VehicleDocument[]>([]);
  readonly complianceStatus = signal<ComplianceStatus | null>(null);
  readonly loadingDocuments = signal(false);
  readonly selectedDocumentFile = signal<File | null>(null);
  readonly selectedDocument = signal<VehicleDocument | null>(null);
  readonly loadingDocumentPreview = signal(false);
  readonly documentPreviewError = signal<string | null>(null);
  readonly documentPreviewUrl = signal<SafeResourceUrl | null>(null);
  readonly documentPreviewRawUrl = signal<string | null>(null);
  readonly documentPreviewContentType = signal<string>('');
  readonly documentPreviewFileName = signal<string>('document');

  // DVIR Inspections
  readonly inspections = signal<InspectionReport[]>([]);
  readonly loadingInspections = signal(false);

  // Fuel & TCO
  readonly fuelLogs = signal<FuelLog[]>([]);
  readonly tco = signal<VehicleTco | null>(null);
  readonly loadingTco = signal(false);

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

  readonly documentForm = this.fb.nonNullable.group({
    docType: ['INSURANCE' as VehicleDocumentType, Validators.required],
    referenceNumber: ['', [Validators.required, Validators.maxLength(100)]],
    issueDate: [new Date().toISOString().slice(0, 10), Validators.required],
    expiryDate: [new Date(Date.now() + 365 * 86400000).toISOString().slice(0, 10), Validators.required]
  });

  readonly dvirForm = this.fb.nonNullable.group({
    inspectionType: ['PRE_TRIP' as InspectionType, Validators.required],
    driverId: [1, [Validators.required, Validators.min(1)]],
    safetyStatus: ['SAFE' as SafetyStatus, Validators.required],
    hasDefect: [false],
    defectCategory: ['BRAKES'],
    defectSeverity: ['MINOR' as DefectSeverity],
    defectDescription: ['']
  });

  readonly fuelForm = this.fb.nonNullable.group({
    filledAt: [new Date().toISOString().slice(0, 10), Validators.required],
    odometerKm: [0, [Validators.required, Validators.min(0)]],
    liters: [50, [Validators.required, Validators.min(0.01)]],
    totalCost: [600, [Validators.required, Validators.min(0)]],
    fullTankFlag: [true]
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

  ngOnDestroy(): void {
    this.revokePreviewUrl();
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
    const selectEl = event.target as HTMLSelectElement;
    const newStatus = selectEl.value as VehicleStatus;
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
        selectEl.value = vehicle.status;
        this.errorMessage.set(
          err?.error?.message ?? 'Transition de statut refusée.'
        );
      }
    });
  }

  deleteVehicle(vehicle: Vehicle): void {
    this.clearMessages();
    this.vehicleToDelete.set(vehicle);
  }

  cancelDeleteVehicle(): void {
    if (this.deletingVehicle()) {
      return;
    }
    this.vehicleToDelete.set(null);
  }

  confirmDeleteVehicle(): void {
    const vehicle = this.vehicleToDelete();
    if (!vehicle || this.deletingVehicle()) {
      return;
    }
    this.deletingVehicle.set(true);
    this.clearMessages();
    this.vehicleService.delete(vehicle.id).subscribe({
      next: () => {
        this.deletingVehicle.set(false);
        this.vehicleToDelete.set(null);
        this.vehicles.update((list) => list.filter((v) => v.id !== vehicle.id));
        if (this.selectedVehicle()?.id === vehicle.id) {
          this.closeMaintenance();
        }
        this.successMessage.set(`Véhicule ${vehicle.licensePlate} supprimé de la flotte.`);
      },
      error: (err) => {
        this.deletingVehicle.set(false);
        this.vehicleToDelete.set(null);
        this.errorMessage.set(
          err?.error?.message ?? 'Impossible de supprimer ce véhicule.'
        );
      }
    });
  }

  openMaintenance(vehicle: Vehicle): void {
    this.selectedVehicle.set(vehicle);
    this.selectTab('maintenance');
  }

  selectTab(tab: VehicleDetailTab): void {
    this.activeTab.set(tab);
    const vehicle = this.selectedVehicle();
    if (!vehicle) {
      return;
    }
    switch (tab) {
      case 'maintenance':
        this.loadMaintenanceLogs(vehicle.id);
        break;
      case 'documents':
        this.loadDocumentsAndCompliance(vehicle.id);
        break;
      case 'dvir':
        this.loadInspections(vehicle.id);
        break;
      case 'tco':
        this.loadFuelAndTco(vehicle.id);
        break;
    }
  }

  closeMaintenance(): void {
    this.selectedVehicle.set(null);
    this.maintenanceLogs.set([]);
    this.documents.set([]);
    this.complianceStatus.set(null);
    this.inspections.set([]);
    this.fuelLogs.set([]);
    this.tco.set(null);
  }

  private loadMaintenanceLogs(vehicleId: number): void {
    this.loadingMaintenance.set(true);
    this.maintenanceLogs.set([]);
    this.maintenanceForm.reset({
      date: new Date().toISOString().slice(0, 10),
      description: '',
      cost: 0
    });
    this.vehicleService.getMaintenanceLogs(vehicleId).subscribe({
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
          this.markVehicleMaintenanceLocally(vehicle);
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

  // --- Documents & Conformité ---
  private loadDocumentsAndCompliance(vehicleId: number): void {
    this.loadingDocuments.set(true);
    this.vehicleService.getDocuments(vehicleId).subscribe({
      next: (docs) => {
        this.documents.set(docs);
        this.loadingDocuments.set(false);
      },
      error: (err) => {
        this.loadingDocuments.set(false);
        this.errorMessage.set(err?.error?.message ?? 'Impossible de charger les documents.');
      }
    });
    this.vehicleService.getComplianceStatus(vehicleId).subscribe({
      next: (status) => this.complianceStatus.set(status),
      error: () => this.complianceStatus.set(null)
    });
  }

  onDocumentFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.selectedDocumentFile.set(input.files?.[0] ?? null);
  }

  submitDocument(): void {
    const vehicle = this.selectedVehicle();
    const file = this.selectedDocumentFile();
    if (!vehicle || this.documentForm.invalid || !file) {
      this.documentForm.markAllAsTouched();
      if (!file) {
        this.errorMessage.set('Veuillez sélectionner un fichier à téléverser.');
      }
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const raw = this.documentForm.getRawValue();
    this.vehicleService
      .uploadDocument(vehicle.id, raw.docType, raw.referenceNumber, raw.issueDate, raw.expiryDate, file)
      .subscribe({
        next: (doc) => {
          this.submitting.set(false);
          this.selectedDocumentFile.set(null);
          this.documentForm.patchValue({ referenceNumber: '' });
          if (doc.expired) {
            this.markVehicleMaintenanceLocally(vehicle);
          }
          this.successMessage.set(`Document « ${this.documentTypeLabel(doc.docType)} » enregistré avec succès.`);
          this.loadDocumentsAndCompliance(vehicle.id);
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(err?.error?.message ?? "Erreur lors de l'enregistrement du document.");
        }
      });
  }

  documentTypeLabel(type: VehicleDocumentType): string {
    switch (type) {
      case 'INSURANCE':
        return 'Assurance';
      case 'REGISTRATION':
        return 'Carte grise';
      case 'TECHNICAL_INSPECTION':
        return 'Visite technique';
    }
  }

  openDocumentDetail(doc: VehicleDocument): void {
    this.revokePreviewUrl();
    this.selectedDocument.set(doc);
    this.loadingDocumentPreview.set(true);
    this.documentPreviewError.set(null);
    this.documentPreviewContentType.set('');
    this.documentPreviewFileName.set(this.extractFileNameFromKey(doc.storageKey));

    this.vehicleService.downloadDocument(doc.vehicleId, doc.id).subscribe({
      next: (response) => {
        const blob = response.body;
        if (!blob) {
          this.documentPreviewError.set('Fichier vide ou introuvable.');
          this.loadingDocumentPreview.set(false);
          return;
        }
        const contentType = response.headers.get('Content-Type') || blob.type || 'application/octet-stream';
        const objectUrl = URL.createObjectURL(blob);
        this.documentPreviewRawUrl.set(objectUrl);
        this.documentPreviewContentType.set(contentType);
        this.documentPreviewUrl.set(this.sanitizer.bypassSecurityTrustResourceUrl(objectUrl));
        this.loadingDocumentPreview.set(false);
      },
      error: () => {
        this.loadingDocumentPreview.set(false);
        this.documentPreviewError.set("Impossible de charger l'aperçu du fichier.");
      }
    });
  }

  closeDocumentDetail(): void {
    this.revokePreviewUrl();
    this.selectedDocument.set(null);
    this.documentPreviewError.set(null);
  }

  isPreviewPdf(): boolean {
    return this.documentPreviewContentType().toLowerCase().includes('pdf');
  }

  isPreviewImage(): boolean {
    return this.documentPreviewContentType().toLowerCase().startsWith('image/');
  }

  triggerDocumentDownload(): void {
    const rawUrl = this.documentPreviewRawUrl();
    if (!rawUrl) {
      return;
    }
    const anchor = document.createElement('a');
    anchor.href = rawUrl;
    anchor.download = this.documentPreviewFileName();
    anchor.click();
  }

  private revokePreviewUrl(): void {
    const rawUrl = this.documentPreviewRawUrl();
    if (rawUrl) {
      URL.revokeObjectURL(rawUrl);
    }
    this.documentPreviewRawUrl.set(null);
    this.documentPreviewUrl.set(null);
  }

  private extractFileNameFromKey(storageKey: string): string {
    const lastSlash = storageKey.lastIndexOf('/');
    const raw = lastSlash >= 0 ? storageKey.substring(lastSlash + 1) : storageKey;
    return raw.length > 37 && raw.charAt(36) === '-' ? raw.substring(37) : raw;
  }

  documentBadgeClass(doc: VehicleDocument): string {
    if (doc.expired) {
      return 'bg-rose-50 text-rose-700 border-rose-200';
    }
    const daysLeft = Math.ceil((new Date(doc.expiryDate).getTime() - Date.now()) / 86400000);
    if (daysLeft <= 30) {
      return 'bg-amber-50 text-amber-800 border-amber-200';
    }
    return 'bg-emerald-50 text-emerald-700 border-emerald-200';
  }

  documentBadgeLabel(doc: VehicleDocument): string {
    if (doc.expired) {
      return 'Expiré';
    }
    const daysLeft = Math.ceil((new Date(doc.expiryDate).getTime() - Date.now()) / 86400000);
    if (daysLeft <= 30) {
      return `Expire dans ${daysLeft}j`;
    }
    return 'Conforme';
  }

  // --- Inspection DVIR ---
  private loadInspections(vehicleId: number): void {
    this.loadingInspections.set(true);
    this.vehicleService.getInspections(vehicleId).subscribe({
      next: (reports) => {
        this.inspections.set(reports);
        this.loadingInspections.set(false);
      },
      error: (err) => {
        this.loadingInspections.set(false);
        this.errorMessage.set(err?.error?.message ?? 'Impossible de charger les inspections DVIR.');
      }
    });
  }

  submitInspection(): void {
    const vehicle = this.selectedVehicle();
    if (!vehicle || this.dvirForm.invalid) {
      this.dvirForm.markAllAsTouched();
      return;
    }
    const raw = this.dvirForm.getRawValue();
    const defects =
      raw.hasDefect && raw.defectDescription.trim()
        ? [
            {
              category: raw.defectCategory,
              severity: raw.defectSeverity,
              description: raw.defectDescription.trim(),
              resolved: false
            }
          ]
        : [];

    this.submitting.set(true);
    this.clearMessages();
    this.vehicleService
      .submitInspection(vehicle.id, {
        inspectionType: raw.inspectionType,
        driverId: Number(raw.driverId),
        safetyStatus: raw.safetyStatus,
        defects
      })
      .subscribe({
        next: (created) => {
          this.submitting.set(false);
          this.inspections.update((list) => [created, ...list]);
          this.dvirForm.patchValue({ hasDefect: false, defectDescription: '', safetyStatus: 'SAFE' });
          if (created.safetyStatus === 'UNSAFE') {
            this.markVehicleMaintenanceLocally(vehicle);
            this.successMessage.set(
              `Contrôle enregistré (Dangereux). ${vehicle.licensePlate} est passé automatiquement en MAINTENANCE.`
            );
          } else {
            this.successMessage.set('Contrôle sécurité enregistré (Sûr).');
          }
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(err?.error?.message ?? "Erreur lors de l'enregistrement du contrôle.");
        }
      });
  }

  inspectionTypeLabel(type: InspectionType): string {
    return type === 'PRE_TRIP' ? 'Avant départ' : 'Après retour';
  }

  defectSeverityLabel(severity: DefectSeverity): string {
    return severity === 'CRITICAL' ? 'Critique (bloque le véhicule)' : 'Mineur (non bloquant)';
  }

  defectSeverityShortLabel(severity: DefectSeverity): string {
    return severity === 'CRITICAL' ? 'Critique' : 'Mineur';
  }

  defectCategoryLabel(category: string): string {
    const match = this.defectCategories.find((c) => c.value === category?.toUpperCase());
    return match ? match.label : category;
  }

  safetyStatusLabel(status: SafetyStatus): string {
    return status === 'SAFE' ? 'Sûr (OK)' : 'Dangereux (Bloqué)';
  }

  resolveDefect(defectId: number | undefined): void {
    const vehicle = this.selectedVehicle();
    if (!vehicle || !defectId) {
      return;
    }
    this.clearMessages();
    this.vehicleService.resolveDefect(vehicle.id, defectId).subscribe({
      next: () => {
        this.inspections.update((reports) =>
          reports.map((rep) => ({
            ...rep,
            defects: rep.defects.map((d) => (d.id === defectId ? { ...d, resolved: true } : d))
          }))
        );
        this.successMessage.set(
          'Défaut marqué comme résolu. Vous pouvez repasser le véhicule en AVAILABLE si tous les documents sont valides.'
        );
      },
      error: (err) => {
        this.errorMessage.set(err?.error?.message ?? 'Impossible de marquer ce défaut comme résolu.');
      }
    });
  }

  // --- Carburant & TCO ---
  private loadFuelAndTco(vehicleId: number): void {
    this.loadingTco.set(true);
    this.vehicleService.getFuelLogs(vehicleId).subscribe({
      next: (logs) => {
        this.fuelLogs.set(logs);
        this.loadingTco.set(false);
      },
      error: (err) => {
        this.loadingTco.set(false);
        this.errorMessage.set(err?.error?.message ?? 'Impossible de charger les pleins de carburant.');
      }
    });
    this.vehicleService.getTco(vehicleId).subscribe({
      next: (data) => this.tco.set(data),
      error: () => this.tco.set(null)
    });
  }

  submitFuelLog(): void {
    const vehicle = this.selectedVehicle();
    if (!vehicle || this.fuelForm.invalid) {
      this.fuelForm.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const raw = this.fuelForm.getRawValue();
    this.vehicleService
      .addFuelLog(vehicle.id, {
        filledAt: raw.filledAt,
        odometerKm: Number(raw.odometerKm),
        liters: Number(raw.liters),
        totalCost: Number(raw.totalCost),
        fullTankFlag: raw.fullTankFlag
      })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.successMessage.set('Plein de carburant enregistré et TCO recalculé.');
          this.loadFuelAndTco(vehicle.id);
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(err?.error?.message ?? "Impossible d'enregistrer le plein.");
        }
      });
  }

  private markVehicleMaintenanceLocally(vehicle: Vehicle): void {
    const updatedVehicle: Vehicle = { ...vehicle, status: 'MAINTENANCE' };
    this.selectedVehicle.set(updatedVehicle);
    this.vehicles.update((list) => list.map((v) => (v.id === vehicle.id ? updatedVehicle : v)));
  }

  statusLabel(status: VehicleStatus): string {
    switch (status) {
      case 'AVAILABLE':
        return 'Disponible';
      case 'IN_USE':
        return 'En mission';
      case 'MAINTENANCE':
        return 'En maintenance';
    }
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
