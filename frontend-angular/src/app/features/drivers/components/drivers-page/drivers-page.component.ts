import { BatchPlanningComponent } from './batch-planning.component';
import { toSignal } from '@angular/core/rxjs-interop';
import { preferredDepot, saveDepot } from '../../models/depot-preference';
import { available, compatible, licensed, suggest } from '../../models/dispatch';
import { UserAccount } from '../../../users/models/user.model';
import type { DriverIncident, DriverShift } from '../../services/driver.service';
import { forkJoin, catchError, of } from 'rxjs';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { MissionShipmentComponent } from './mission-shipment.component';
import { DatePipe } from '@angular/common';
import { Component, ElementRef, OnDestroy, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthService } from '../../../../core/services/auth.service';
import { ConfirmDialogService } from '../../../../core/services/confirm-dialog.service';
import {
  Assignment,
  AssignmentStatus,
  AvailableVehicle,
  DeliveryAttempt,
  DeliveryProof,
  Driver,
  DriverStatus,
  DispatchHub,
  FailureReason,
  RoutePlanResponse,
  RoutePlanStatus,
  RouteStopInput,
  ShipmentSummary
} from '../../models/driver.model';
import { DriverService } from '../../services/driver.service';

type ActiveTab = 'drivers' | 'assignments' | 'missions' | 'routes';

@Component({
  selector: 'app-drivers-page',
  standalone: true,
  imports: [BatchPlanningComponent, ReactiveFormsModule, DatePipe, RouterLink, MissionShipmentComponent],
  templateUrl: './drivers-page.component.html'
})
export class DriversPageComponent implements OnInit, OnDestroy {
  @ViewChild('cameraVideo') cameraVideo?: ElementRef<HTMLVideoElement>;

  private readonly fb = inject(FormBuilder);
  private readonly driverService = inject(DriverService);
  private readonly authService = inject(AuthService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private cameraRequest = 0;
  readonly openingCamera = signal(false);
  private mediaStream: MediaStream | null = null;

  readonly userRole = computed(() => this.authService.userRole());
  readonly currentUser = computed(() => this.authService.currentUser());
  readonly isAdmin = computed(() => this.authService.userRole() === 'ADMIN');
  readonly isDriver = computed(() => this.authService.userRole() === 'DRIVER');
  readonly isSecureContext = typeof window !== 'undefined' ? window.isSecureContext : true;

  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  readonly profileOnly = this.route.snapshot.data['view'] === 'profile';
  readonly showHistory = signal(this.route.snapshot.data['view'] === 'history');

  selectHistory(history: boolean): void {
    if (this.isDriver()) {
      void this.router.navigateByUrl(history ? '/drivers/history' : '/drivers');
      return;
    }
    this.parcelQuery.set('');
    this.showHistory.set(history);
  }

  readonly activeTab = signal<ActiveTab>('drivers');
  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  readonly drivers = signal<Driver[]>([]);
  readonly driverUsers = signal<{ id: number; fullName: string; email: string; role: string; active: boolean }[]>([]);
  readonly assignments = signal<Assignment[]>([]);
  readonly myMissions = signal<Assignment[]>([]);
  readonly myDriverProfile = signal<Driver | null>(null);
  readonly availableVehicles = signal<AvailableVehicle[]>([]);
  readonly shipments = signal<ShipmentSummary[]>([]);

  readonly searchTerm = signal('');
  readonly statusFilter = signal<DriverStatus | 'ALL'>('ALL');
  readonly showDriverForm = signal(false);
  readonly editingDriverId = signal<number | null>(null);

  readonly failingAssignment = signal<Assignment | null>(null);
  readonly reassigningAssignment = signal<Assignment | null>(null);
  readonly inspectingAssignment = signal<Assignment | null>(null);
  readonly inspectedProofs = signal<DeliveryProof[]>([]);
  readonly inspectedAttempts = signal<DeliveryAttempt[]>([]);
  readonly loadingInspection = signal(false);
  readonly podAssignment = signal<Assignment | null>(null);
  readonly podProofs = signal<DeliveryProof[]>([]);
  readonly proofBlobUrls = signal<Record<number, string>>({});
  private readonly loadingProofIds = new Set<number>();
  private destroyed = false;
  readonly selectedPodFile = signal<File | null>(null);
  readonly podPreviewUrl = signal<string | null>(null);
  readonly podRecipientName = signal('');
  readonly loadingProofs = signal(false);
  readonly cameraActive = signal(false);
  readonly cameraError = signal<string | null>(null);
  readonly otpCode = signal('');
  readonly otpMessage = signal<string | null>(null);
  readonly otpVerified = signal(false);
  readonly hasSignature = signal(false);
  readonly failPhotoFile = signal<File | null>(null);
  private isSigning = false;
  @ViewChild('signatureCanvas') signatureCanvas?: ElementRef<HTMLCanvasElement>;

  readonly driverStatuses: DriverStatus[] = ['AVAILABLE', 'ON_DELIVERY', 'OFF_DUTY'];
  readonly dispatchMode = signal<'DELIVERY' | 'TRANSFER'>('DELIVERY');
  readonly hubs = signal<DispatchHub[]>([]);
  readonly preferredHub = signal('');

  rememberHub(checked: boolean): void {
    const userId = this.currentUser()?.userId;
    if (!userId) return;
    const code = checked ? this.assignmentForm.controls.originHub.value : '';
    try {
      saveDepot(userId, code);
      this.preferredHub.set(code);
    } catch {
      this.errorMessage.set('Ce navigateur ne permet pas de mémoriser le dépôt.');
    }
  }
  readonly accounts = signal<UserAccount[]>([]);
  readonly planningBusy = signal(false);
  readonly planningError = signal(false);
  readonly searchAddress = signal('');
  readonly reviewTarget = signal<ShipmentSummary | null>(null);
  readonly reviewForm = this.fb.nonNullable.group({address: '', retryOn: '', inspected: false});
  readonly hubForm = this.fb.group({
    code: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9_-]{1,50}$/)]],
    label: ['', [Validators.required, Validators.maxLength(100)]],
    lat: [null as number | null, [Validators.required, Validators.min(-90), Validators.max(90)]],
    lng: [null as number | null, [Validators.required, Validators.min(-180), Validators.max(180)]]
  });
  readonly failureReasons: { value: FailureReason; label: string }[] = [
    { value: 'CUSTOMER_ABSENT', label: 'Client absent' },
    { value: 'REFUSED', label: 'Colis refusé (retour à l’expéditeur)' },
    { value: 'INVALID_ADDRESS', label: 'Adresse invalide / introuvable' },
    { value: 'COD_UNAVAILABLE', label: 'Paiement à la livraison indisponible' },
    { value: 'DAMAGED', label: 'Colis endommagé' }
  ];

  readonly driverForm = this.fb.nonNullable.group({
    userId: [''],
    fullName: ['', [Validators.required, Validators.maxLength(150)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(180)]],
    phone: ['', [Validators.required, Validators.maxLength(40)]],
    licenseNumber: ['', [Validators.required, Validators.maxLength(60)]],
    licenseCategory: ['C', [Validators.required, Validators.maxLength(20)]],
    licenseClasses: ['B,C', [Validators.maxLength(60)]],
    licenseExpiryDate: [''],
    maxDailyDrivingMinutes: [540, [Validators.min(60), Validators.max(720)]],
    usedDrivingMinutesToday: [0, [Validators.min(0), Validators.max(720)]],
    status: ['AVAILABLE' as DriverStatus, Validators.required]
  });

  readonly assignmentForm = this.fb.nonNullable.group({
    driverId: ['', [Validators.required, Validators.min(1)]],
    vehicleId: ['', [Validators.required, Validators.min(1)]],
    shipmentIds: this.fb.nonNullable.control<number[]>([], Validators.required),
    originHub: ['', Validators.required],
    destinationHub: [''],
    notes: ['', [Validators.maxLength(500)]]
  });

  readonly failForm = this.fb.nonNullable.group({
    failureReason: ['CUSTOMER_ABSENT' as FailureReason, Validators.required],
    failureNotes: ['', [Validators.maxLength(500)]],
    rescheduledDate: ['']
  });

  readonly reassignForm = this.fb.nonNullable.group({
    newDriverId: ['', [Validators.required, Validators.min(1)]],
    newVehicleId: ['', [Validators.required, Validators.min(1)]],
    reason: ['', [Validators.maxLength(300)]]
  });

  readonly routeForm = this.fb.nonNullable.group({
    planDate: [new Date().toISOString().slice(0, 10)],
    driverId: [''],
    vehicleId: [''],
    maxPayloadKg: [null as number | null],
    originHub: [''],
    depotLat: [null as number | null],
    depotLng: [null as number | null]
  });

  readonly stopForm = this.fb.nonNullable.group({
    shipmentId: ['', Validators.required],
    lat: [null as number | null, [Validators.required, Validators.min(-90), Validators.max(90)]],
    lng: [null as number | null, [Validators.required, Validators.min(-180), Validators.max(180)]]
  });

  readonly routeStopsInput = signal<RouteStopInput[]>([]);
  readonly routePlan = signal<RoutePlanResponse | null>(null);
  readonly routeLoading = signal(false);
  readonly lookupPlanId = signal('');

  private readonly selection = toSignal(this.assignmentForm.valueChanges, {initialValue: this.assignmentForm.value});
  readonly availableDrivers = computed(() => this.drivers().filter(available));
  readonly destinationHubOptions = computed(() => this.hubs().filter(h => h.code !== this.selection().originHub));
  readonly blocked = computed(() => this.shipments().filter(s => s.blocked));
  readonly eligible = computed(() => {
    const origin = this.selection().originHub;
    return this.shipments().filter(s => !s.blocked && (!origin || !s.hub || origin === s.hub));
  });
  readonly visibleShipments = computed(() => {
    const term = this.searchAddress().trim().toLowerCase();
    return this.eligible().filter(s => [s.trackingCode, s.destinationAddress, s.hub]
      .some(value => value?.toLowerCase().includes(term)) || !term);
  });
  readonly selectedIds = computed(() => new Set(this.selection().shipmentIds));
  readonly selectedRows = computed(() => this.eligible().filter(s => this.selectedIds().has(s.id)));
  readonly fittingVehicles = computed(() => compatible(this.availableVehicles(),
    this.dispatchMode() === 'TRANSFER', this.selectedRows()));
  readonly dispatchDrivers = computed(() => this.availableDrivers().filter(d =>
    this.fittingVehicles().some(v => licensed(d, v))));
  readonly filteredDispatchVehicles = computed(() => {
    const id = this.selection().driverId;
    const driver = this.dispatchDrivers().find(d => d.id === Number(id));
    return this.fittingVehicles().filter(v => !id || (driver && licensed(driver, v)));
  });

  linkAccount(id: string): void {
    const account = this.accounts().find(a => a.id === Number(id));
    if (account) this.driverForm.patchValue({email: account.email, fullName: account.fullName});
  }

  saveHub(): void {
    const {code, label, lat, lng} = this.hubForm.getRawValue();
    if (this.hubForm.invalid || !code || !label?.trim() || lat == null || lng == null) return;
    this.submitting.set(true);
    this.driverService.saveHub({code: code.toUpperCase(), label: label.trim(), lat, lng}).subscribe({
      next: hub => {
        this.submitting.set(false);
        this.hubs.update(list => [...list.filter(h => h.code !== hub.code), hub]);
        this.assignmentForm.controls.originHub.setValue(hub.code);
        this.onOriginHubChange();
        this.successMessage.set('Dépôt enregistré et sélectionné.');
      },
      error: err => this.actionError(err)
    });
  }

  private actionError(err: unknown): void {
    this.submitting.set(false);
    this.errorMessage.set(this.extractErrorMessage(err, 'Enregistrement impossible. Vérifiez les données.'));
  }

  startReview(s: ShipmentSummary): void {
    this.reviewTarget.set(s);
    this.reviewForm.reset({address: s.destinationAddress, retryOn: s.retryOn ?? '', inspected: false});
  }

  review(returnToSender: boolean): void {
    const s = this.reviewTarget();
    if (!s) return;
    const raw = this.reviewForm.getRawValue();
    this.submitting.set(true);
    this.driverService.review(s.id, {...raw, retryOn: returnToSender ? null : raw.retryOn, returnToSender}).subscribe({
      next: () => {
        this.submitting.set(false);
        this.reviewTarget.set(null);
        this.successMessage.set(returnToSender ? 'Retour à l’expéditeur engagé.' : 'Reprise enregistrée.');
        this.loadAssignmentReferences();
      },
      error: err => this.actionError(err)
    });
  }

  setDispatchMode(mode: 'DELIVERY' | 'TRANSFER'): void {
    if (this.dispatchMode() === mode) return;
    this.dispatchMode.set(mode);
    this.assignmentForm.patchValue({destinationHub: '', driverId: '', vehicleId: ''});
  }

  onOriginHubChange(): void {
    const {originHub, destinationHub} = this.assignmentForm.getRawValue();
    if (destinationHub === originHub) this.assignmentForm.controls.destinationHub.setValue('');
    this.reconcileSelection();
  }

  reconcileSelection(): void {
    const raw = this.assignmentForm.getRawValue();
    const eligible = new Set(this.eligible().map(s => s.id));
    const ids = raw.shipmentIds.filter(id => eligible.has(id));
    if (ids.length !== raw.shipmentIds.length) {
      this.assignmentForm.controls.shipmentIds.setValue(ids);
      this.errorMessage.set('Certaines expéditions ne sont plus disponibles dans ce dépôt. Vérifiez la sélection.');
    }
    if (raw.driverId && !this.dispatchDrivers().some(d => d.id === Number(raw.driverId)))
      this.assignmentForm.controls.driverId.setValue('');
    if (raw.vehicleId && !this.filteredDispatchVehicles().some(v => v.id === Number(raw.vehicleId)))
      this.assignmentForm.controls.vehicleId.setValue('');
  }

  selectVisible(): void {
    this.assignmentForm.controls.shipmentIds.setValue([...new Set([
      ...this.selectedIds(), ...this.visibleShipments().map(s => s.id)
    ])]);
    this.reconcileSelection();
  }

  finishBatch(processed: number[]): void {
    const removed = new Set(processed);
    this.assignmentForm.patchValue({driverId: '', vehicleId: '',
      shipmentIds: [...this.selectedIds()].filter(id => !removed.has(id))});
    this.routeStopsInput.set([]);
    this.pendingStops.set([]);
    this.routePlan.set(null);
    this.clearMessages();
    this.loadAdminData();
  }

  suggestPair(): void {
    this.clearMessages();
    const pair = suggest(this.availableDrivers(), this.fittingVehicles());
    if (pair) {
      this.assignmentForm.patchValue(pair);
      this.successMessage.set('Proposition modifiable selon la capacité, le permis et le temps de conduite restant.');
    } else this.errorMessage.set('Aucun binôme compatible. Réduisez la charge ou vérifiez les comptes et permis.');
  }

  isShipmentSelected(id: number): boolean {
    return this.selectedIds().has(id);
  }

  toggleShipmentSelection(id: number): void {
    const current = this.assignmentForm.controls.shipmentIds.value;
    const next = current.includes(id) ? current.filter((x) => x !== id) : [...current, id];
    this.assignmentForm.controls.shipmentIds.setValue(next);
    this.reconcileSelection();
    this.assignmentForm.controls.shipmentIds.markAsTouched();
  }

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
    this.myMissions().filter((m) => m.status === 'ACTIVE').sort((a,b) => (a.stopNumber ?? 0) - (b.stopNumber ?? 0))
  );

  readonly completedMissions = computed(() =>
    this.myMissions().filter((m) => m.status !== 'ACTIVE')
  );

  readonly historyDetail = signal<{
    id: number;
    proofs?: DeliveryProof[] | null;
    attempts?: DeliveryAttempt[] | null;
  } | null>(null);

  toggleHistoryDetail(id: number): void {
    if (this.historyDetail()?.id === id) {
      this.historyDetail.set(null);
      return;
    }
    const request = { id };
    this.historyDetail.set(request);
    forkJoin({
      proofs: this.driverService.getDeliveryProofs(id).pipe(catchError(() => of(null))),
      attempts: this.driverService.getDeliveryAttempts(id).pipe(catchError(() => of(null)))
    }).subscribe(result => {
      if (this.historyDetail() === request) {
        this.historyDetail.set({ id, ...result });
        this.preloadProofImages(result.proofs);
      }
    });
  }

  reasonLabel(reason: FailureReason): string {
    return this.failureReasons.find(item => item.value === reason)?.label ?? reason;
  }

  readonly parcelQuery = signal('');
  readonly visibleMissions = computed(() => {
    const missions = this.showHistory() ? this.completedMissions() : this.activeMissions();
    const query = this.parcelQuery().trim().replace(/^#/, '');
    return query && this.isDriver()
      ? missions.filter(m => String(m.shipmentId).includes(query))
      : missions;
  });

  ngOnInit(): void {
    if (this.isDriver()) {
      this.activeTab.set('missions');
      this.loadDriverMissions();
    } else {
      this.activeTab.set(this.router.url.startsWith('/dispatch') ? 'assignments' : 'drivers');
      this.loadAdminData();
    }
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.stopCamera();
    const preview = this.podPreviewUrl();
    if (preview) {
      URL.revokeObjectURL(preview);
    }
    for (const url of Object.values(this.proofBlobUrls())) {
      URL.revokeObjectURL(url);
    }
  }

  switchTab(tab: ActiveTab): void {
    this.clearMessages();
    this.failingAssignment.set(null);
    this.reassigningAssignment.set(null);
    this.closePodModal();
    this.activeTab.set(tab);
    if (tab === 'assignments' && this.isAdmin()) {
      this.driverService.getAllAssignments().pipe(catchError(() => of([]))).subscribe((data) => this.assignments.set(data));
      this.loadAssignmentReferences();
    if (typeof this.driverService.getDriverUsers === 'function') {
      this.driverService.getDriverUsers().pipe(catchError(() => of([]))).subscribe((users) => this.driverUsers.set(users));
    }
    }
    if (tab === 'missions') {
      this.loadDriverMissions();
    }
  }

  readonly incidents = signal<DriverIncident[]>([]);
  readonly incidentError = signal(false);
  readonly activeShift = signal<DriverShift | null>(null);
  readonly shiftBusy = signal(false);
  readonly currentDutyStatus = computed(() => {
    const shift = this.activeShift();
    if (!shift?.logs?.length) return null;
    const open = shift.logs.find((l) => !l.endedAt);
    return open?.dutyStatus ?? shift.logs[shift.logs.length - 1]?.dutyStatus ?? null;
  });

  loadDriverShifts(driverId: number): void {
    if (typeof this.driverService.getShifts !== 'function') return;
    this.driverService.getShifts(driverId).subscribe({
      next: (shifts) => this.activeShift.set(shifts.find((s) => s.status === 'ACTIVE') ?? null),
      error: () => this.activeShift.set(null)
    });
  }

  clockInShift(): void {
    const driver = this.myDriverProfile();
    if (!driver || this.shiftBusy() || typeof this.driverService.clockIn !== 'function') return;
    this.shiftBusy.set(true);
    this.clearMessages();
    this.driverService.clockIn(driver.id).subscribe({
      next: (shift) => {
        this.shiftBusy.set(false);
        this.activeShift.set(shift);
        this.successMessage.set('Prise de service enregistrée.');
      },
      error: (err) => {
        this.shiftBusy.set(false);
        this.errorMessage.set(this.extractErrorMessage(err, 'Impossible de démarrer le service.'));
      }
    });
  }

  setDutyStatus(status: 'DRIVING' | 'BREAK' | 'ON_DUTY' | 'OFF_DUTY'): void {
    const driver = this.myDriverProfile();
    if (!driver || this.shiftBusy() || typeof this.driverService.updateDutyStatus !== 'function') return;
    this.shiftBusy.set(true);
    this.clearMessages();
    this.driverService.updateDutyStatus(driver.id, status).subscribe({
      next: (shift) => {
        this.shiftBusy.set(false);
        this.activeShift.set(shift);
        this.successMessage.set(status === 'BREAK' ? 'Pause enregistrée.' : 'Statut de conduite mis à jour.');
      },
      error: (err) => {
        this.shiftBusy.set(false);
        this.errorMessage.set(this.extractErrorMessage(err, 'Impossible de modifier le statut HOS.'));
      }
    });
  }

  clockOutShift(): void {
    const driver = this.myDriverProfile();
    if (!driver || this.shiftBusy() || typeof this.driverService.clockOut !== 'function') return;
    this.shiftBusy.set(true);
    this.clearMessages();
    this.driverService.clockOut(driver.id).subscribe({
      next: () => {
        this.shiftBusy.set(false);
        this.activeShift.set(null);
        this.successMessage.set('Fin de service enregistrée.');
      },
      error: (err) => {
        this.shiftBusy.set(false);
        this.errorMessage.set(this.extractErrorMessage(err, 'Impossible de clôturer le service.'));
      }
    });
  }
  readonly selectedIncident = signal('');
  readonly reporting = signal<number | null>(null);
  readonly incidentTypes = [
    { code: 'MECHANICAL', label: 'Panne m\u00e9canique' },
    { code: 'FLAT_TIRE', label: 'Crevaison' },
    { code: 'ACCIDENT', label: 'Accident' },
    { code: 'NO_FUEL', label: 'Panne de carburant' },
    { code: 'DAMAGED_PARCEL', label: 'Colis endommag\u00e9' },
    { code: 'OTHER', label: 'Autre incident' }
  ];

  incidentLabel(code: string) {
    return this.incidentTypes.find(item => item.code === code)?.label ?? code;
  }

  reportIncident(id: number, type: string) {
    if (!type || this.submitting()) return;
    this.clearMessages();
    this.submitting.set(true);
    this.driverService.reportIncident(id, type).subscribe({
      next: () => {
        this.submitting.set(false);
        this.reporting.set(null);
        this.successMessage.set('Incident transmis : ' + this.incidentLabel(type));
      },
      error: () => {
        this.submitting.set(false);
        this.errorMessage.set("Impossible de transmettre l'incident.");
      }
    });
  }

  loadAdminData(): void {
    this.driverService.driverAccounts().subscribe({
      next: users => this.accounts.set(users),
      error: () => this.errorMessage.set('Comptes chauffeurs indisponibles.')
    });
    this.driverService.recentIncidents().subscribe({
      next: rows => { this.incidents.set(rows); this.incidentError.set(false); },
      error: () => this.incidentError.set(true)
    });
    this.loading.set(true);
    this.clearMessages();
    forkJoin({
      drivers: this.driverService.getAllDrivers().pipe(catchError((err) => {
        this.errorMessage.set(
          this.extractErrorMessage(err, 'Impossible de charger la liste des chauffeurs.')
        );
        return of([] as Driver[]);
      })),
      assignments: this.driverService.getAllAssignments().pipe(catchError(() => of([] as Assignment[])))
    }).subscribe(({ drivers, assignments }) => {
      this.drivers.set(drivers);
      this.assignments.set(assignments);
      this.loading.set(false);
    });
    this.loadAssignmentReferences();
    if (typeof this.driverService.getDriverUsers === 'function') {
      this.driverService.getDriverUsers().pipe(catchError(() => of([]))).subscribe((users) => this.driverUsers.set(users));
    }
  }

  loadAssignmentReferences(): void {
    if (this.planningBusy()) return;
    this.planningBusy.set(true);
    this.planningError.set(false);
    forkJoin({
      vehicles: this.driverService.getAvailableVehicles(),
      shipments: this.driverService.getShipments(),
      hubs: this.driverService.getHubs()
    }).subscribe({
      next: ({vehicles, shipments, hubs}) => {
        this.planningBusy.set(false);
        this.availableVehicles.set(vehicles);
        this.shipments.set(shipments.sort((a,b) => Number(b.priority === 'EXPRESS') - Number(a.priority === 'EXPRESS')));
        this.hubs.set(hubs);
        const depot = preferredDepot(this.currentUser()?.userId, hubs);
        this.preferredHub.set(depot);
        if (depot && !this.assignmentForm.controls.originHub.value) {
          this.assignmentForm.controls.originHub.setValue(depot);
          this.onOriginHubChange();
        }
        if (depot && !this.routeForm.controls.originHub.value) this.chooseDepot(depot);
        this.reconcileSelection();
      },
      error: () => {
        this.planningBusy.set(false);
        this.planningError.set(true);
        this.errorMessage.set('Impossible de charger les dépôts, véhicules ou expéditions. Actualisez la liste.');
      }
    });
  }

  loadDriverMissions(): void {
    this.loading.set(true);
    this.errorMessage.set(null);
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
        this.loadDriverShifts(driver.id);
        if (this.profileOnly) {
          this.loading.set(false);
          return;
        }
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
    this.driverForm.controls.userId.setValidators([Validators.required]);
    this.driverForm.controls.userId.updateValueAndValidity();
    this.driverForm.reset({
      fullName: '',
      email: '',
      phone: '',
      licenseNumber: '',
      userId: '',
      licenseCategory: 'C',
      licenseClasses: 'B,C',
      licenseExpiryDate: '',
      maxDailyDrivingMinutes: 540,
      usedDrivingMinutesToday: 0,
      status: 'AVAILABLE'
    });
    this.showDriverForm.set(true);
  }

  openEditDriver(driver: Driver): void {
    this.clearMessages();
    this.editingDriverId.set(driver.id);
    this.driverForm.controls.userId.clearValidators();
    this.driverForm.controls.userId.updateValueAndValidity();
    this.driverForm.reset({
      userId: driver.userId != null ? String(driver.userId) : '',
      fullName: driver.fullName,
      email: driver.email,
      phone: driver.phone,
      licenseNumber: driver.licenseNumber,
      licenseCategory: driver.licenseCategory,
      licenseClasses: driver.licenseClasses ?? driver.licenseCategory,
      licenseExpiryDate: driver.licenseExpiryDate ?? '',
      maxDailyDrivingMinutes: driver.maxDailyDrivingMinutes ?? 540,
      usedDrivingMinutesToday: driver.usedDrivingMinutesToday ?? 0,
      status: driver.status
    });
    this.showDriverForm.set(true);
  }

  closeDriverForm(): void {
    this.showDriverForm.set(false);
    this.editingDriverId.set(null);
  }

  onDriverUserSelect(event: Event): void {
    const val = (event.target as HTMLSelectElement).value;
    const picked = this.driverUsers().find((u) => String(u.id) === val);
    if (picked) {
      if (!this.driverForm.controls.fullName.value.trim()) {
        this.driverForm.controls.fullName.setValue(picked.fullName);
      }
      if (!this.driverForm.controls.email.value.trim()) {
        this.driverForm.controls.email.setValue(picked.email);
      }
    }
  }

  submitDriver(): void {
    if (this.driverForm.invalid) {
      this.driverForm.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const raw = this.driverForm.getRawValue();
    const payload = {
      ...raw,
      userId: raw.userId ? Number(raw.userId) : null,
      licenseExpiryDate: raw.licenseExpiryDate || null,
      maxDailyDrivingMinutes: Number(raw.maxDailyDrivingMinutes),
      usedDrivingMinutesToday: Number(raw.usedDrivingMinutesToday)
    };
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

  async deleteDriver(driver: Driver): Promise<void> {
    const confirmed = await this.confirmDialog.confirm({
      title: `Supprimer ${driver.fullName}`,
      message: `Voulez-vous supprimer définitivement le chauffeur ${driver.fullName} (${driver.licenseNumber}) ?`,
      confirmLabel: 'Supprimer',
      cancelLabel: 'Annuler',
      variant: 'danger'
    });
    if (!confirmed) {
      return;
    }
    this.clearMessages();
    this.submitting.set(true);
    this.driverService.deleteDriver(driver.id).subscribe({
      next: () => {
        this.submitting.set(false);
        this.drivers.update((list) => list.filter((d) => d.id !== driver.id));
        if (this.editingDriverId() === driver.id) {
          this.closeDriverForm();
        }
        if (this.assignmentForm.controls.driverId.value === String(driver.id)) {
          this.assignmentForm.controls.driverId.setValue('');
        }
        this.successMessage.set(`Chauffeur ${driver.fullName} supprimé avec succès.`);
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMessage.set(
          this.extractErrorMessage(err, 'Impossible de supprimer ce chauffeur.')
        );
      }
    });
  }

  get loadSummary() {
    const raw = this.assignmentForm.getRawValue();
    const selected = this.selectedRows();
    const vehicle = this.availableVehicles().find(v => v.id === Number(raw.vehicleId));
    const weight = +selected.reduce((sum, s) => sum + (s.totalWeightKg ?? 0), 0).toFixed(2);
    const volume = +selected.reduce((sum, s) => sum + (s.totalVolumeM3 ?? 0), 0).toFixed(4);
    const maxWeight = vehicle?.maxWeightKg ?? null;
    const maxVolume = vehicle?.maxVolumeM3 ?? null;
    const weightPercent = maxWeight && maxWeight > 0 ? Math.min(100, Math.round((weight / maxWeight) * 100)) : 0;
    const volumePercent = maxVolume && maxVolume > 0 ? Math.min(100, Math.round((volume / maxVolume) * 100)) : 0;
    const weightExceeded = maxWeight !== null && weight > maxWeight;
    const volumeExceeded = maxVolume !== null && volume > maxVolume;
    return {
      count: selected.length,
      weight,
      volume,
      vehicle,
      weightPercent,
      volumePercent,
      weightExceeded,
      volumeExceeded,
      overloaded: weightExceeded || volumeExceeded
    };
  }

  get canSubmitAssignment(): boolean {
    if (this.submitting() || this.assignmentForm.invalid) {
      return false;
    }
    const raw = this.assignmentForm.getRawValue();
    if (!raw.shipmentIds || raw.shipmentIds.length === 0) {
      return false;
    }
    if (this.dispatchMode() === 'TRANSFER') {
      if (!raw.destinationHub || raw.destinationHub === raw.originHub) {
        return false;
      }
    }
    return !this.planningBusy() && !this.planningError() && !this.loadSummary.overloaded
      && this.selectedRows().length === raw.shipmentIds.length
      && this.dispatchDrivers().some(d => d.id === Number(raw.driverId))
      && this.filteredDispatchVehicles().some(v => v.id === Number(raw.vehicleId));
  }

  submitAssignment(): void {
    if (!this.canSubmitAssignment) {
      this.assignmentForm.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const raw = this.assignmentForm.getRawValue();
    const destinationHub = this.dispatchMode() === 'TRANSFER' ? raw.destinationHub.trim() : '';

    this.driverService
      .dispatch({
        driverId: Number(raw.driverId),
        vehicleId: Number(raw.vehicleId),
        shipmentIds: raw.shipmentIds,
        originHub: raw.originHub.trim(),
        destinationHub,
        notes: raw.notes?.trim() || undefined
      })
      .subscribe({
        next: (created) => {
          this.submitting.set(false);
          this.routeStopsInput.set([]);
          this.pendingStops.set([]);
          this.routePlan.set(null);
          this.assignmentForm.reset({
            driverId: '',
            vehicleId: '',
            shipmentIds: [],
            originHub: raw.originHub,
            destinationHub: '',
            notes: ''
          });
          this.successMessage.set(created.pending
            ? 'Tournée #' + created.id + ' en attente de synchronisation. Ne relancez pas l’affectation.'
            : 'Tournée #' + created.id + ' · ' + raw.shipmentIds.length + ' expédition(s) affectée(s).');
          this.loadAdminData();
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(
            this.extractErrorMessage(
              err,
              "Échec de l'affectation. Vérifiez la disponibilité, le permis, la capacité et les services distants."
            )
          );
        }
      });
  }

  completeAssignment(assignment: Assignment): void {
    if (assignment.destinationHub) this.finalizeCompletion(assignment);
    else this.openPodModal(assignment);
  }

  openPodModal(assignment: Assignment): void {
    this.clearMessages();
    this.failingAssignment.set(null);
    this.reassigningAssignment.set(null);
    this.otpCode.set('');
    this.otpVerified.set(false);
    this.otpMessage.set(null);
    this.payment.set(null);
    this.received.set('');
    this.podAssignment.set(assignment);
    this.driverService.payment(assignment.shipmentId).subscribe({
      next: p => { if (this.podAssignment()?.id === assignment.id) this.payment.set(p); },
      error: () => this.errorMessage.set('Impossible de vérifier le paiement, rouvrez la mission.')
    });
    this.selectedPodFile.set(null);
    this.podPreviewUrl.set(null);
    this.podRecipientName.set('');
    this.podProofs.set([]);
    this.loadingProofs.set(true);
    this.driverService.getDeliveryProofs(assignment.id).subscribe({
      next: (proofs) => {
        if (this.podAssignment() !== assignment) return;
        this.podProofs.set(proofs);
        this.preloadProofImages(proofs);
        this.loadingProofs.set(false);
      },
      error: () => {
        this.podProofs.set([]);
        this.loadingProofs.set(false);
      }
    });
  }

  closePodModal(): void {
    this.stopCamera();
    this.cameraError.set(null);
    const preview = this.podPreviewUrl();
    if (preview) {
      URL.revokeObjectURL(preview);
    }
    this.podAssignment.set(null);
    this.selectedPodFile.set(null);
    this.podPreviewUrl.set(null);
    this.podRecipientName.set('');
    this.podProofs.set([]);
  }

  async startCamera(): Promise<void> {
    this.cameraError.set(null);
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      this.cameraError.set(
        "La caméra n'est pas accessible dans ce navigateur (utilisez HTTPS ou localhost)."
      );
      return;
    }
    try {
      this.stopCamera();
      const request = this.cameraRequest;
      this.openingCamera.set(true);
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } },
        audio: false
      });
      if (request !== this.cameraRequest) {
        stream.getTracks().forEach(track => track.stop());
        return;
      }
      this.openingCamera.set(false);
      this.mediaStream = stream;
      this.cameraActive.set(true);
      setTimeout(() => {
        const video = this.cameraVideo?.nativeElement;
        if (video && this.mediaStream) {
          video.srcObject = this.mediaStream;
          video.play().catch(() => {});
        }
      }, 0);
    } catch {
      this.openingCamera.set(false);
      this.cameraActive.set(false);
      this.cameraError.set(
        "Impossible d'ouvrir la caméra. Vérifiez l'autorisation caméra dans le navigateur."
      );
    }
  }

  stopCamera(): void {
    this.cameraRequest++;
    this.openingCamera.set(false);
    if (this.mediaStream) {
      for (const track of this.mediaStream.getTracks()) {
        track.stop();
      }
      this.mediaStream = null;
    }
    this.cameraActive.set(false);
  }

  capturePhoto(): void {
    const video = this.cameraVideo?.nativeElement;
    if (!video || !video.videoWidth) {
      this.cameraError.set('Caméra en cours de chargement, réessayez dans 1 seconde.');
      return;
    }
    const canvas = document.createElement('canvas');
    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const ctx = canvas.getContext('2d');
    if (!ctx) {
      return;
    }
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);

    // Horodatage anti-fraude incrusté sur la photo en temps réel
    const stamp = `SmartLogistics ePOD • ${new Date().toLocaleString()}`;
    ctx.fillStyle = 'rgba(0, 0, 0, 0.55)';
    ctx.fillRect(0, canvas.height - 36, canvas.width, 36);
    ctx.fillStyle = '#ffffff';
    ctx.font = 'bold 16px sans-serif';
    ctx.fillText(stamp, 12, canvas.height - 12);

    canvas.toBlob(
      (blob) => {
        if (!blob) {
          this.cameraError.set('Erreur lors de la capture de la photo.');
          return;
        }
        const file = new File([blob], `colis-live-${Date.now()}.jpg`, { type: 'image/jpeg' });
        const prev = this.podPreviewUrl();
        if (prev) {
          URL.revokeObjectURL(prev);
        }
        this.selectedPodFile.set(file);
        this.podPreviewUrl.set(URL.createObjectURL(file));
        this.stopCamera();
      },
      'image/jpeg',
      0.88
    );
  }

  retakePhoto(): void {
    const prev = this.podPreviewUrl();
    if (prev) {
      URL.revokeObjectURL(prev);
    }
    this.selectedPodFile.set(null);
    this.podPreviewUrl.set(null);
    this.startCamera();
  }

  onPodRecipientInput(event: Event): void {
    this.podRecipientName.set((event.target as HTMLInputElement).value);
  }

  onOtpCodeInput(event: Event): void {
    this.otpCode.set((event.target as HTMLInputElement).value);
  }

  sendOtp(): void {
    const target = this.podAssignment();
    if (!target) return;
    this.submitting.set(true);
    this.otpMessage.set(null);
    this.clearMessages();
    this.driverService.sendDeliveryOtp(target.id).subscribe({
      next: (res) => {
        this.submitting.set(false);
        this.otpMessage.set(res.message);
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMessage.set(this.extractErrorMessage(err, "Impossible d'envoyer le code OTP."));
      }
    });
  }

  verifyOtp(): void {
    const target = this.podAssignment();
    const code = this.otpCode().trim();
    if (!target || !/^\d{6}$/.test(code)) {
      this.errorMessage.set('Le code OTP doit contenir exactement 6 chiffres.');
      return;
    }
    this.submitting.set(true);
    this.otpMessage.set(null);
    this.clearMessages();
    this.driverService.verifyDeliveryOtp(target.id, code, this.podRecipientName()).subscribe({
      next: (res) => {
        this.submitting.set(false);
        this.otpMessage.set(res.message);
        this.otpVerified.set(res.verified);
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMessage.set(this.extractErrorMessage(err, 'Échec de vérification du code OTP.'));
      }
    });
  }

  startSignature(event: PointerEvent): void {
    const canvas = this.signatureCanvas?.nativeElement;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    const pos = this.getCanvasCoords(canvas, event);
    ctx.strokeStyle = '#0f172a';
    ctx.lineWidth = 2.2;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(pos.x, pos.y);
    this.isSigning = true;
    this.hasSignature.set(true);
  }

  drawSignature(event: PointerEvent): void {
    if (!this.isSigning) return;
    const canvas = this.signatureCanvas?.nativeElement;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    const pos = this.getCanvasCoords(canvas, event);
    ctx.lineTo(pos.x, pos.y);
    ctx.stroke();
  }

  private getCanvasCoords(canvas: HTMLCanvasElement, event: PointerEvent): { x: number; y: number } {
    const rect = canvas.getBoundingClientRect();
    const scaleX = rect.width ? canvas.width / rect.width : 1;
    const scaleY = rect.height ? canvas.height / rect.height : 1;
    return {
      x: (event.clientX - rect.left) * scaleX,
      y: (event.clientY - rect.top) * scaleY
    };
  }

  endSignature(): void {
    this.isSigning = false;
  }

  clearSignature(): void {
    const canvas = this.signatureCanvas?.nativeElement;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    this.hasSignature.set(false);
  }

  uploadSignature(): void {
    const target = this.podAssignment();
    const canvas = this.signatureCanvas?.nativeElement;
    if (!target || !canvas || !this.hasSignature()) {
      this.errorMessage.set('Veuillez d’abord signer dans le cadre.');
      return;
    }
    canvas.toBlob((blob) => {
      if (!blob) return;
      const file = new File([blob], `signature-${Date.now()}.png`, { type: 'image/png' });
      this.submitting.set(true);
      this.driverService.uploadDeliveryProof(target.id, file, this.podRecipientName(), 'SIGNATURE').subscribe({
        next: (proof) => {
          this.submitting.set(false);
          this.podProofs.update((list) => [proof, ...list]);
          this.preloadProofImages([proof]);
          this.successMessage.set('Signature enregistrée comme preuve ePOD.');
          this.clearSignature();
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(this.extractErrorMessage(err, "Échec de l'enregistrement de la signature."));
        }
      });
    }, 'image/png');
  }

  onPodFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      this.cameraError.set('L’image ne doit pas dépasser 5 Mo.');
      return;
    }
    this.cameraError.set(null);
    const prev = this.podPreviewUrl();
    if (prev) URL.revokeObjectURL(prev);
    this.selectedPodFile.set(file);
    this.podPreviewUrl.set(URL.createObjectURL(file));
    this.stopCamera();
  }

  onFailPhotoSelected(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0] ?? null;
    this.failPhotoFile.set(file);
  }

  uploadPodPhoto(completeAfter = false): void {
    const target = this.podAssignment();
    const file = this.selectedPodFile();
    if (!target || !file) {
      this.errorMessage.set('Veuillez choisir ou prendre une photo du colis.');
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    this.driverService.uploadDeliveryProof(target.id, file, this.podRecipientName()).subscribe({
      next: (proof) => {
        this.podProofs.update((list) => [proof, ...list]);
        this.preloadProofImages([proof]);
        this.selectedPodFile.set(null);
        const prev = this.podPreviewUrl();
        if (prev) {
          URL.revokeObjectURL(prev);
        }
        this.podPreviewUrl.set(null);
        if (completeAfter) {
          this.finalizeCompletion(target);
        } else {
          this.submitting.set(false);
          this.successMessage.set('Photo du colis enregistrée avec succès.');
        }
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMessage.set(
          this.extractErrorMessage(err, "Échec de l'upload de la photo du colis (JPG/PNG/WEBP, max 5 Mo).")
        );
      }
    });
  }

  readonly payment = signal<{paymentMode: string; codAmount?: number; paymentStatus?: string; shippingFeeStatus?: string; codStatus?: string} | null>(null);
  readonly hasDeliveryProof = computed(() => this.otpVerified() ||
    this.podProofs().some(p => p.proofType !== 'FAILURE_EVIDENCE'));

  readonly received = signal('');

  isCodPaidOnline(info: {paymentMode: string; paymentStatus?: string; codStatus?: string} | null): boolean {
    if (!info || info.paymentMode !== 'COD') return false;
    return info.codStatus ? info.codStatus === 'PAID' : info.paymentStatus === 'PAID';
  }

  finalizeCompletion(target: Assignment): void {
    const due = this.payment();
    const codAlreadyPaidOnline = this.isCodPaidOnline(due);
    if (!target.destinationHub && (!due || (due.paymentMode === 'COD' && !codAlreadyPaidOnline && Number(this.received()) !== due.codAmount))) {
      this.submitting.set(false);
      this.errorMessage.set('Vérifiez le paiement et saisissez le montant encaissé.');
      return;
    }
    this.submitting.set(true);
    this.driverService.completeAssignment(
      target.id,
      !target.destinationHub && due?.paymentMode === 'COD' && !codAlreadyPaidOnline ? Number(this.received()) : undefined
    ).subscribe({
      next: () => {
        this.submitting.set(false);
        this.closePodModal();
        this.successMessage.set(
          target.destinationHub ? 'Transfert confirme au hub ' + target.destinationHub : 'Livraison confirmee.'
        );
        this.refreshCurrentView();
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMessage.set(
          this.extractErrorMessage(err, 'Veuillez d’abord uploader une photo du colis avant de clôturer.')
        );
      }
    });
  }

  proofFileUrl(proof: DeliveryProof): string {
    return this.driverService.getProofFileUrl(proof.downloadUrl);
  }

  private preloadProofImages(proofs: DeliveryProof[] | null | undefined): void {
    if (!proofs?.length || typeof this.driverService.getProofFileBlob !== 'function') {
      return;
    }
    const existing = this.proofBlobUrls();
    for (const proof of proofs) {
      if (!proof.contentType?.startsWith('image/') || !proof.downloadUrl) continue;
      if (existing[proof.id] || this.loadingProofIds.has(proof.id)) continue;
      this.loadingProofIds.add(proof.id);
      this.driverService.getProofFileBlob(proof.downloadUrl).subscribe({
        next: (blob) => {
          this.loadingProofIds.delete(proof.id);
          const objectUrl = URL.createObjectURL(blob);
          if (this.destroyed) {
            URL.revokeObjectURL(objectUrl);
            return;
          }
          this.proofBlobUrls.update((map) => ({ ...map, [proof.id]: objectUrl }));
        },
        error: () => {
          this.loadingProofIds.delete(proof.id);
        }
      });
    }
  }

  openProofFile(proof: DeliveryProof, event?: Event): void {
    event?.preventDefault();
    const existing = this.proofBlobUrls()[proof.id];
    if (existing) {
      window.open(existing, '_blank', 'noopener,noreferrer');
      return;
    }
    if (typeof this.driverService.getProofFileBlob !== 'function') {
      return;
    }
    this.driverService.getProofFileBlob(proof.downloadUrl).subscribe({
      next: (blob) => {
        const objectUrl = URL.createObjectURL(blob);
        if (this.destroyed) {
          URL.revokeObjectURL(objectUrl);
          return;
        }
        this.proofBlobUrls.update((map) => ({ ...map, [proof.id]: objectUrl }));
        window.open(objectUrl, '_blank', 'noopener,noreferrer');
      },
      error: () => {
        this.errorMessage.set("Impossible d'ouvrir la preuve de livraison.");
      }
    });
  }

  openProofsModal(assignment: Assignment): void {
    this.clearMessages();
    this.failingAssignment.set(null);
    this.reassigningAssignment.set(null);
    this.closePodModal();
    this.inspectingAssignment.set(assignment);
    this.inspectedProofs.set([]);
    this.inspectedAttempts.set([]);
    this.loadingInspection.set(true);
    forkJoin({
      proofs: this.driverService.getDeliveryProofs(assignment.id).pipe(catchError(() => of([]))),
      attempts: this.driverService.getDeliveryAttempts(assignment.id).pipe(catchError(() => of([])))
    }).subscribe(({ proofs, attempts }) => {
      if (this.inspectingAssignment()?.id !== assignment.id) return;
      this.inspectedProofs.set(proofs);
      this.preloadProofImages(proofs);
      this.inspectedAttempts.set(attempts);
      this.loadingInspection.set(false);
    });
  }

  closeProofsModal(): void {
    this.inspectingAssignment.set(null);
    this.inspectedProofs.set([]);
    this.inspectedAttempts.set([]);
  }

  openFailModal(assignment: Assignment): void {
    this.clearMessages();
    this.reassigningAssignment.set(null);
    this.failPhotoFile.set(null);
    this.failingAssignment.set(assignment);
    this.failForm.reset({
      failureReason: 'CUSTOMER_ABSENT',
      failureNotes: '',
      rescheduledDate: ''
    });
  }

  submitFail(): void {
    const target = this.failingAssignment();
    if (!target || this.failForm.invalid) {
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const photo = this.failPhotoFile();
    const finishFail = (evidencePhotoKey?: string) => {
      const raw = this.failForm.getRawValue();
      this.driverService
        .failAssignment(target.id, {
          failureReason: raw.failureReason,
          failureNotes: raw.failureNotes?.trim() || undefined,
          rescheduledDate: raw.rescheduledDate || null,
          evidencePhotoKey: evidencePhotoKey ?? null
        })
        .subscribe({
          next: (attempt) => {
            this.submitting.set(false);
            this.failPhotoFile.set(null);
            this.failingAssignment.set(null);
            this.successMessage.set(
              `Tentative ${attempt.attemptNumber}/${attempt.maxAttempts} · ` +
              (attempt.nextAction === 'RETURN_TO_SENDER' ? 'Retour à l’expéditeur'
                : attempt.nextAction === 'ADDRESS_REVIEW' ? 'Adresse à corriger'
                : attempt.nextAction === 'DAMAGE_REVIEW' ? 'Contrôle du colis requis'
                : 'Reprise le ' + attempt.rescheduledDate)
            );
            this.refreshCurrentView();
          },
          error: (err) => {
            this.submitting.set(false);
            this.errorMessage.set(
              this.extractErrorMessage(err, "Impossible d'enregistrer l'échec de livraison.")
            );
          }
        });
    };

    if (photo) {
      this.driverService.uploadDeliveryProof(target.id, photo, undefined, 'FAILURE_EVIDENCE').subscribe({
        next: (proof) => finishFail(proof.storageKey ?? proof.originalFilename),
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(
            this.extractErrorMessage(err, "Échec de l'upload de la photo justificative. Veuillez réessayer.")
          );
        }
      });
    } else {
      finishFail(undefined);
    }
  }

  openReassignModal(assignment: Assignment): void {
    this.clearMessages();
    this.failingAssignment.set(null);
    this.reassigningAssignment.set(assignment);
    this.reassignForm.reset({
      newDriverId: String(assignment.driverId),
      newVehicleId: String(assignment.vehicleId),
      reason: ''
    });
    this.loadAssignmentReferences();
    if (typeof this.driverService.getDriverUsers === 'function') {
      this.driverService.getDriverUsers().pipe(catchError(() => of([]))).subscribe((users) => this.driverUsers.set(users));
    }
  }

  submitReassign(): void {
    const target = this.reassigningAssignment();
    if (!target || this.reassignForm.invalid) {
      return;
    }
    this.submitting.set(true);
    this.clearMessages();
    const raw = this.reassignForm.getRawValue();
    this.driverService
      .reassignAssignment(target.id, {
        newDriverId: Number(raw.newDriverId),
        newVehicleId: Number(raw.newVehicleId),
        reason: raw.reason?.trim() || undefined
      })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.reassigningAssignment.set(null);
          this.successMessage.set(
            `Mission #${target.id} réaffectée en urgence avec succès. Ancien binôme libéré.`
          );
          this.refreshCurrentView();
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(
            this.extractErrorMessage(err, 'Impossible de réaffecter cette mission.')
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
    const plate = vehicle.licensePlate ?? vehicle.plateNumber ?? vehicle.registrationNumber ?? `#${vehicle.id}`;
    const typeFr = vehicle.type === 'VAN' ? 'Fourgon'
      : vehicle.type === 'TRUCK' ? 'Camion'
        : vehicle.type === 'MOTORCYCLE' ? 'Moto'
          : vehicle.type;
    const desc = [vehicle.brand, vehicle.model, typeFr].filter(Boolean).join(' ');
    return desc ? `${plate} — ${desc}` : plate;
  }

  formatMinutes(minutes?: number): string {
    const m = minutes ?? 540;
    const h = Math.floor(m / 60);
    const rem = m % 60;
    return `${h}h${rem.toString().padStart(2, '0')}`;
  }

  driverInitials(name?: string): string {
    if (!name) return 'DR';
    return name
      .trim()
      .split(/\s+/)
      .slice(0, 2)
      .map((part) => part[0]?.toUpperCase() ?? '')
      .join('');
  }

  hosPercent(driver: Driver): number {
    const max = driver.maxDailyDrivingMinutes ?? 540;
    const rem = driver.remainingDrivingMinutes ?? max;
    if (max <= 0) return 0;
    return Math.min(100, Math.max(0, Math.round((rem / max) * 100)));
  }

  driverStatusLabel(status: DriverStatus): string {
    switch (status) {
      case 'AVAILABLE':
        return 'Disponible';
      case 'ON_DELIVERY':
        return 'En livraison';
      case 'OFF_DUTY':
        return 'Hors service';
    }
  }

  assignmentStatusLabel(status: AssignmentStatus): string {
    switch (status) {
      case 'ACTIVE':
        return 'En cours';
      case 'COMPLETED':
        return 'Livrée';
      case 'FAILED':
        return 'Échouée';
      case 'RETURN_TO_SENDER':
        return 'Retour expéditeur';
      case 'CANCELLED':
        return 'Annulée';
    }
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
      case 'FAILED':
        return 'bg-amber-50 text-amber-800 border-amber-200';
      case 'RETURN_TO_SENDER':
        return 'bg-purple-50 text-purple-800 border-purple-200';
      case 'CANCELLED':
        return 'bg-rose-50 text-rose-700 border-rose-200';
    }
  }

  readonly pendingStops = signal<ShipmentSummary[]>([]);

  chooseStop(id: string): void {
    const item = this.eligible().find(s => s.id === Number(id));
    this.stopForm.reset({shipmentId: id, lat: item?.deliveryLat ?? null, lng: item?.deliveryLng ?? null});
  }

  chooseDepot(code: string): void {
    const hub = this.hubs().find(h => h.code === code);
    this.routeForm.patchValue({originHub: code, depotLat: hub?.lat ?? null, depotLng: hub?.lng ?? null});
  }

  chooseVehicle(id: string): void {
    const vehicle = this.availableVehicles().find(v => v.id === Number(id));
    this.routeForm.patchValue({vehicleId: id, maxPayloadKg: vehicle?.maxWeightKg ?? null});
  }

  prepareRoute(): void {
    const raw = this.assignmentForm.getRawValue();
    this.switchTab('routes');
    this.routePlan.set(null);
    this.chooseDepot(raw.originHub);
    this.chooseVehicle(raw.vehicleId);
    this.routeForm.patchValue({driverId: raw.driverId});
    const pending: ShipmentSummary[] = [];
    const stops: RouteStopInput[] = [];
    for (const s of this.selectedRows()) {
      if (s.deliveryLat == null || s.deliveryLng == null) pending.push(s);
      else stops.push({shipmentId: s.id, weightKg: s.totalWeightKg, lat: s.deliveryLat, lng: s.deliveryLng});
    }
    this.routeStopsInput.set(stops);
    this.pendingStops.set(pending);
    this.chooseStop(pending.length ? String(pending[0].id) : '');
  }

  addRouteStop(): void {
    const {shipmentId, lat, lng} = this.stopForm.getRawValue();
    const item = this.eligible().find(s => s.id === Number(shipmentId));
    if (!item?.destinationAddress || this.stopForm.invalid || lat == null || lng == null) return;
    if (this.routeStopsInput().some(s => s.shipmentId === item.id)) {
      this.errorMessage.set('Arrêt déjà ajouté.');
      return;
    }
    this.submitting.set(true);
    this.driverService.savePosition(item.id, item.destinationAddress, lat, lng).subscribe({
      next: () => {
        this.submitting.set(false);
        this.clearMessages();
        this.routePlan.set(null);
        this.shipments.update(rows => rows.map(s => s.id === item.id ? {...s, deliveryLat: lat, deliveryLng: lng} : s));
        this.routeStopsInput.update(stops => [...stops, {shipmentId: item.id, lat, lng, weightKg: item.totalWeightKg}]);
        this.pendingStops.update(list => list.filter(s => s.id !== item.id));
        this.chooseStop(this.pendingStops().length ? String(this.pendingStops()[0].id) : '');
      },
      error: err => this.actionError(err)
    });
  }

  useOrder(plan: RoutePlanResponse): void {
    const ids = [...plan.stops].sort((a,b) => a.sequenceOrder - b.sequenceOrder).map(s => s.shipmentId);
    if (!ids.length || new Set(ids).size !== ids.length || ids.some(id => !this.selectedIds().has(id)) ||
        ids.length !== this.selectedIds().size || this.dispatchMode() !== 'DELIVERY') {
      this.errorMessage.set('Le plan doit contenir exactement les expéditions sélectionnées en livraison finale.');
      return;
    }
    this.assignmentForm.controls.shipmentIds.setValue(ids);
    this.switchTab('assignments');
    this.successMessage.set('Ordre appliqué. Vérifiez la tournée puis confirmez l’affectation.');
  }

  removeRouteStop(index: number): void {
    this.routePlan.set(null);
    this.routeStopsInput.update((stops) => stops.filter((_, i) => i !== index));
  }

  optimizeRoute(): void {
    const stops = this.routeStopsInput();
    if (this.pendingStops().length || !this.routeForm.controls.originHub.value ||
        this.routeForm.controls.depotLat.value == null || this.routeForm.controls.depotLng.value == null) {
      this.errorMessage.set('Renseignez les positions manquantes et les coordonnées du dépôt.');
      return;
    }
    if (stops.length === 0) {
      this.errorMessage.set('Ajoutez au moins un arrêt avant de lancer l’optimisation VRP.');
      return;
    }
    this.routeLoading.set(true);
    this.clearMessages();
    const raw = this.routeForm.getRawValue();
    this.driverService
      .optimizeRoutePlan({
        planDate: raw.planDate || null,
        driverId: raw.driverId ? Number(raw.driverId) : null,
        vehicleId: raw.vehicleId ? Number(raw.vehicleId) : null,
        maxPayloadKg: raw.maxPayloadKg ? Number(raw.maxPayloadKg) : null,
        depotLat: raw.depotLat !== null ? Number(raw.depotLat) : null,
        depotLng: raw.depotLng !== null ? Number(raw.depotLng) : null,
        stops
      })
      .subscribe({
        next: (plan) => {
          this.routeLoading.set(false);
          this.routePlan.set(plan);
          this.lookupPlanId.set(String(plan.planId));
          this.successMessage.set(
            `Tournée #${plan.planId} optimisée (${plan.totalDistanceKm.toFixed(1)} km · ${plan.totalDurationMinutes} min via ${plan.distanceSource}).`
          );
        },
        error: (err) => {
          this.routeLoading.set(false);
          this.errorMessage.set(
            this.extractErrorMessage(err, "Impossible d'optimiser la tournée VRP.")
          );
        }
      });
  }

  fetchRoutePlanById(): void {
    const id = Number(this.lookupPlanId());
    if (!id || id < 1) {
      return;
    }
    this.routeLoading.set(true);
    this.clearMessages();
    this.driverService.getRoutePlan(id).subscribe({
      next: (plan) => {
        this.routeLoading.set(false);
        this.routePlan.set(plan);
      },
      error: (err) => {
        this.routeLoading.set(false);
        this.routePlan.set(null);
        this.errorMessage.set(
          this.extractErrorMessage(err, `Plan de tournée #${id} introuvable.`)
        );
      }
    });
  }

  onLookupPlanInput(event: Event): void {
    this.lookupPlanId.set((event.target as HTMLInputElement).value);
  }

  routePlanStatusLabel(status: RoutePlanStatus): string {
    switch (status) {
      case 'PENDING':
        return 'En attente';
      case 'SOLVING':
        return 'Calcul en cours';
      case 'OPTIMIZED':
        return 'Optimisée';
      case 'DISPATCHED':
        return 'Affectée';
    }
  }

  routePlanStatusBadgeClass(status: RoutePlanStatus): string {
    switch (status) {
      case 'OPTIMIZED':
        return 'bg-emerald-50 text-emerald-700 border-emerald-200';
      case 'DISPATCHED':
        return 'bg-sky-50 text-sky-700 border-sky-200';
      case 'SOLVING':
        return 'bg-amber-50 text-amber-800 border-amber-200';
      case 'PENDING':
        return 'bg-slate-100 text-slate-600 border-slate-200';
    }
  }

  async cancelMission(assignment: Assignment): Promise<void> {
    const confirmed = await this.confirmDialog.confirm({
      title: `Annuler la mission #${assignment.id}`,
      message: `Le chauffeur et le véhicule seront libérés et l'expédition #${assignment.shipmentId} reviendra en file d'attente (Créée ou Au dépôt selon son état de scan).`,
      confirmLabel: 'Annuler la mission',
      cancelLabel: 'Conserver',
      variant: 'danger'
    });
    if (!confirmed) return;
    this.submitting.set(true);
    this.clearMessages();
    this.driverService.cancelAssignment(assignment.id, 'Annulation par l’exploitation').subscribe({
      next: () => {
        this.submitting.set(false);
        this.successMessage.set(`Mission #${assignment.id} annulée. Chauffeur et véhicule libérés.`);
        this.refreshCurrentView();
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMessage.set(
          this.extractErrorMessage(err, "Impossible d'annuler cette mission.")
        );
      }
    });
  }

  rescue(planId: number, driver: string, vehicle: string) {
    if (!driver || !vehicle || this.submitting()) return;
    this.submitting.set(true);
    this.clearMessages();
    this.driverService.rescue(planId, Number(driver), Number(vehicle)).subscribe({
      next: () => {
        this.submitting.set(false);
        this.successMessage.set('Missions restantes transférées. Véhicule initial réservé pour maintenance.');
        this.refreshCurrentView();
      },
      error: err => {
        this.submitting.set(false);
        this.errorMessage.set(this.extractErrorMessage(err, 'Transfert impossible. Vérifiez les scans et la disponibilité.'));
      }
    });
  }

  private refreshCurrentView(): void {
    if (this.activeTab() === 'missions') {
      this.loadDriverMissions();
    }
    if (this.isAdmin()) {
      this.loadAdminData();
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
