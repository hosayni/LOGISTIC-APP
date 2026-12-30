import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ShipmentService } from '../../services/shipment.service';
import { BillingService } from '../../../billing/services/billing.service';
import { AuthService } from '../../../../core/services/auth.service';
import { ConfirmDialogService } from '../../../../core/services/confirm-dialog.service';
import { ToastService } from '../../../../core/services/toast.service';
import {
  BulkImportReport,
  ExtendedShipmentStatus,
  NotificationLogResponse,
  PaymentMode,
  ReturnRequestResponse,
  ShipmentResponse,
  StatusHistoryResponse
} from '../../models/shipment.model';

const NEXT_STATUSES: Record<ExtendedShipmentStatus, ExtendedShipmentStatus[]> = {
  CREATED: ['ASSIGNED', 'CANCELLED'],
  ASSIGNED: ['PICKED_UP', 'FAILED', 'RETURN_IN_PROGRESS', 'CANCELLED'],
  PICKED_UP: ['IN_TRANSIT', 'DELAYED', 'FAILED', 'RETURN_IN_PROGRESS'],
  IN_TRANSIT: ['AT_HUB', 'OUT_FOR_DELIVERY', 'DELAYED', 'FAILED', 'RETURN_IN_PROGRESS'],
  AT_HUB: ['ASSIGNED', 'IN_TRANSIT', 'OUT_FOR_DELIVERY', 'DELAYED', 'FAILED', 'RETURN_IN_PROGRESS'],
  OUT_FOR_DELIVERY: ['DELAYED', 'FAILED', 'RETURN_IN_PROGRESS'],
  DELAYED: ['IN_TRANSIT', 'AT_HUB', 'OUT_FOR_DELIVERY', 'FAILED', 'RETURN_IN_PROGRESS'],
  FAILED: ['ASSIGNED', 'OUT_FOR_DELIVERY', 'RETURN_IN_PROGRESS'],
  RETURN_IN_PROGRESS: [],
  RETURNED: [],
  DELIVERED: [],
  CANCELLED: [],
  LOST: []
};

@Component({
  selector: 'app-shipment-list',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './shipment-list.component.html'
})
export class ShipmentListComponent implements OnInit {
  private readonly shipmentService = inject(ShipmentService);
  private readonly billingService = inject(BillingService);
  private readonly router = inject(Router);
  private readonly authService = inject(AuthService);
  private readonly confirmDialog = inject(ConfirmDialogService);
  private readonly toast = inject(ToastService);

  readonly isAdmin = computed(() => this.authService.userRole() === 'ADMIN');
  readonly canCreateShipment = computed(() => {
    const role = this.authService.userRole();
    return role === 'ADMIN' || role === 'CLIENT';
  });

  // Préférences d'impression universelle (sauvegardées par poste)
  readonly printSettingsOpen = signal(false);
  readonly printFormat = signal<'PDF_4X6' | 'ZPL_203DPI'>(this.loadPrintFormat());
  readonly printMode = signal<'PRINT' | 'DOWNLOAD'>(this.loadPrintMode());

  readonly activeTab = signal<'shipments' | 'notifications'>('shipments');

  readonly shipments = signal<ShipmentResponse[]>([]);
  readonly notifications = signal<NotificationLogResponse[]>([]);
  readonly loading = signal(true);
  readonly loadingNotifications = signal(false);
  readonly errorMessage = signal<string | null>(null);

  // Filtres rapides
  readonly trackingCodeFilter = signal('');
  readonly statusFilter = signal<ExtendedShipmentStatus | ''>('');
  readonly paymentModeFilter = signal<PaymentMode | ''>('');
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly totalElements = signal(0);
  readonly pageSize = 10;

  readonly filteredShipments = computed(() => {
    const mode = this.paymentModeFilter();
    const list = this.shipments();
    if (!mode) {
      return list;
    }
    return list.filter((s) => (s.paymentMode ?? 'PREPAID') === mode);
  });

  // Cartes KPI temps réel
  readonly inProgressCount = computed(() =>
    this.shipments().filter((s) =>
      ['CREATED', 'ASSIGNED', 'PICKED_UP', 'IN_TRANSIT', 'AT_HUB', 'OUT_FOR_DELIVERY'].includes(s.status)
    ).length
  );
  readonly deliveredCount = computed(() =>
    this.shipments().filter((s) => s.status === 'DELIVERED').length
  );
  readonly codCount = computed(() =>
    this.shipments().filter((s) => s.paymentMode === 'COD').length
  );
  readonly codTotalAmount = computed(() =>
    this.shipments()
      .filter((s) => s.paymentMode === 'COD' && s.codAmount != null)
      .reduce((sum, s) => sum + Number(s.codAmount ?? 0), 0)
  );

  // Modale Import CSV
  readonly bulkImportOpen = signal(false);
  readonly selectedCsvFile = signal<File | null>(null);
  readonly importingCsv = signal(false);
  readonly importReport = signal<BulkImportReport | null>(null);

  // Modale Retour RMA
  readonly rmaTarget = signal<ShipmentResponse | null>(null);
  readonly rmaParcels = signal<number[]>([]);
  toggleReturn(id: number, selected: boolean) {
    this.rmaParcels.update(ids => selected ? [...ids, id] : ids.filter(p => p !== id));
  }
  readonly rmaReason = signal('');
  readonly existingReturns = signal<ReturnRequestResponse[]>([]);
  readonly loadingReturns = signal(false);
  readonly submittingRma = signal(false);

  // Modale Modification COD
  readonly codTarget = signal<ShipmentResponse | null>(null);
  readonly codNewAmount = signal<number>(0);
  readonly updatingCod = signal(false);

  // Modale Historique immuable
  readonly historyTarget = signal<ShipmentResponse | null>(null);
  readonly historyEntries = signal<StatusHistoryResponse[]>([]);
  readonly loadingHistory = signal(false);

  readonly allStatuses: ExtendedShipmentStatus[] = [
    'CREATED',
    'ASSIGNED',
    'PICKED_UP',
    'IN_TRANSIT',
    'AT_HUB',
    'OUT_FOR_DELIVERY',
    'DELIVERED',
    'DELAYED',
    'FAILED',
    'RETURN_IN_PROGRESS',
    'RETURNED',
    'CANCELLED'
  ];

  ngOnInit(): void {
    this.loadShipments();
    this.loadNotifications();
  }

  switchTab(tab: 'shipments' | 'notifications'): void {
    this.activeTab.set(tab);
    if (tab === 'notifications') {
      this.loadNotifications();
    }
  }

  loadShipments(): void {
    this.loading.set(true);
    this.errorMessage.set(null);

    this.shipmentService
      .getShipments({
        status: this.statusFilter(),
        trackingCode: this.trackingCodeFilter(),
        page: this.page(),
        size: this.pageSize
      })
      .subscribe({
        next: (res) => {
          this.shipments.set(res.content);
          this.totalPages.set(res.totalPages);
          this.totalElements.set(res.totalElements);
          this.loading.set(false);
        },
        error: (err) => {
          this.errorMessage.set(err.error?.message || 'Erreur lors du chargement des expéditions.');
          this.loading.set(false);
        }
      });
  }

  loadNotifications(): void {
    this.loadingNotifications.set(true);
    this.shipmentService.getNotifications().subscribe({
      next: (logs) => {
        this.notifications.set(logs);
        this.loadingNotifications.set(false);
      },
      error: () => {
        this.loadingNotifications.set(false);
      }
    });
  }

  applyFilters(): void {
    this.page.set(0);
    this.loadShipments();
  }

  resetFilters(): void {
    this.trackingCodeFilter.set('');
    this.statusFilter.set('');
    this.paymentModeFilter.set('');
    this.page.set(0);
    this.loadShipments();
  }

  previousPage(): void {
    if (this.page() > 0) {
      this.page.update((p) => p - 1);
      this.loadShipments();
    }
  }

  nextPage(): void {
    if (this.page() + 1 < this.totalPages()) {
      this.page.update((p) => p + 1);
      this.loadShipments();
    }
  }

  getAllowedNextStatuses(status: ExtendedShipmentStatus): ExtendedShipmentStatus[] {
    return NEXT_STATUSES[status] ?? [];
  }

  onStatusChange(shipment: ShipmentResponse, newStatus: string): void {
    if (!newStatus || newStatus === shipment.status) {
      return;
    }
    this.shipmentService.updateStatus(shipment.id, newStatus as ExtendedShipmentStatus).subscribe({
      next: () => {
        this.toast.success(`Statut de ${shipment.trackingCode} mis à jour : ${newStatus}`);
        this.loadShipments();
        this.loadNotifications();
      },
      error: (err) => {
        const msg = err.error?.message || 'Transition de statut impossible.';
        this.errorMessage.set(msg);
        this.toast.error(msg);
      }
    });
  }

  canCancel(shipment: ShipmentResponse): boolean {
    return shipment.status === 'CREATED' || shipment.status === 'ASSIGNED';
  }

  async cancelShipment(shipment: ShipmentResponse): Promise<void> {
    const confirmed = await this.confirmDialog.confirm({
      title: `Annuler l'expédition ${shipment.trackingCode} ?`,
      message:
        "Cette action passera l'expédition au statut Annulée et notifiera automatiquement le client.",
      confirmLabel: "Oui, annuler l'expédition",
      cancelLabel: 'Conserver',
      variant: 'danger'
    });
    if (!confirmed) {
      return;
    }

    this.shipmentService.cancelShipment(shipment.id).subscribe({
      next: () => {
        this.toast.info(`Expédition ${shipment.trackingCode} annulée.`);
        this.loadShipments();
        this.loadNotifications();
      },
      error: (err) => {
        const msg = err.error?.message || 'Annulation impossible.';
        this.errorMessage.set(msg);
        this.toast.error(msg);
      }
    });
  }

  downloadLabel(shipment: ShipmentResponse): void {
    this.shipmentService.downloadLabelPdf(shipment.id).subscribe({
      next: (blob) => {
        this.triggerBlobDownload(blob, `label-${shipment.trackingCode}.pdf`);
        this.toast.success(`Étiquette PDF 4×6 ${shipment.trackingCode} téléchargée.`);
      },
      error: () => {
        this.toast.error("Impossible de télécharger l'étiquette PDF.");
      }
    });
  }

  downloadLabelZpl(shipment: ShipmentResponse): void {
    this.shipmentService.downloadLabelZpl(shipment.id).subscribe({
      next: (blob) => {
        this.triggerBlobDownload(blob, `label-${shipment.trackingCode}.zpl`);
        this.toast.success(`Étiquette ZPL 203 dpi ${shipment.trackingCode} téléchargée.`);
      },
      error: () => {
        this.toast.error("Impossible de télécharger l'étiquette ZPL.");
      }
    });
  }

  printLabel(shipment: ShipmentResponse): void {
    if (this.printFormat() === 'ZPL_203DPI') {
      if (this.printMode() === 'PRINT') {
        this.copyLabelZpl(shipment);
      } else {
        this.downloadLabelZpl(shipment);
      }
      return;
    }

    if (this.printMode() === 'DOWNLOAD') {
      this.downloadLabel(shipment);
      return;
    }

    this.shipmentService.downloadLabelPdf(shipment.id).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const popup = window.open(url, '_blank', 'noopener,noreferrer');
        if (!popup) {
          this.triggerBlobDownload(blob, `label-${shipment.trackingCode}.pdf`);
          this.toast.info('Popup bloquée : étiquette PDF téléchargée à la place.');
        } else {
          this.toast.success(`Aperçu d'impression PDF ouvert pour ${shipment.trackingCode}.`);
          window.setTimeout(() => window.URL.revokeObjectURL(url), 60_000);
        }
      },
      error: () => {
        this.toast.error("Impossible d'ouvrir l'aperçu d'impression PDF.");
      }
    });
  }

  copyLabelZpl(shipment: ShipmentResponse): void {
    this.shipmentService.downloadLabelZpl(shipment.id).subscribe({
      next: async (blob) => {
        if (!navigator.clipboard?.writeText) {
          this.triggerBlobDownload(blob, `label-${shipment.trackingCode}.zpl`);
          this.toast.info('Presse-papiers indisponible sur HTTP : fichier ZPL téléchargé.');
          return;
        }
        try {
          const zpl = await blob.text();
          await navigator.clipboard.writeText(zpl);
          this.toast.success(`Code ZPL ${shipment.trackingCode} copié dans le presse-papiers.`);
        } catch {
          this.triggerBlobDownload(blob, `label-${shipment.trackingCode}.zpl`);
          this.toast.info('Copie impossible : fichier ZPL téléchargé à la place.');
        }
      },
      error: () => {
        this.toast.error("Impossible de récupérer le code ZPL.");
      }
    });
  }

  savePrintSettings(): void {
    try {
      localStorage.setItem(
        'smartlogistics_print_prefs',
        JSON.stringify({ format: this.printFormat(), mode: this.printMode() })
      );
    } catch {
      // Ignore storage quota errors
    }
    this.printSettingsOpen.set(false);
    this.toast.success("Préférences d'impression enregistrées pour ce poste.");
  }

  private loadPrintFormat(): 'PDF_4X6' | 'ZPL_203DPI' {
    try {
      const saved = JSON.parse(localStorage.getItem('smartlogistics_print_prefs') ?? '{}');
      return saved.format === 'ZPL_203DPI' ? 'ZPL_203DPI' : 'PDF_4X6';
    } catch {
      return 'PDF_4X6';
    }
  }

  private loadPrintMode(): 'PRINT' | 'DOWNLOAD' {
    try {
      const saved = JSON.parse(localStorage.getItem('smartlogistics_print_prefs') ?? '{}');
      return saved.mode === 'DOWNLOAD' ? 'DOWNLOAD' : 'PRINT';
    } catch {
      return 'PRINT';
    }
  }

  private triggerBlobDownload(blob: Blob, filename: string): void {
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
    window.URL.revokeObjectURL(url);
  }

  canEditCod(shipment: ShipmentResponse): boolean {
    return (
      this.isAdmin() &&
      shipment.shippingFeeStatus !== 'PAID' &&
      shipment.codStatus !== 'PAID' &&
      shipment.paymentStatus !== 'PAID' &&
      (shipment.status === 'CREATED' || shipment.status === 'ASSIGNED')
    );
  }

  effectivePaymentStatus(shipment: ShipmentResponse): string {
    if (shipment.paymentMode === 'COD') {
      return shipment.codStatus && shipment.codStatus !== 'NOT_APPLICABLE'
        ? shipment.codStatus
        : shipment.paymentStatus ?? 'UNPAID';
    }
    return shipment.shippingFeeStatus && shipment.shippingFeeStatus !== 'NOT_APPLICABLE'
      ? shipment.shippingFeeStatus
      : shipment.paymentStatus ?? 'UNPAID';
  }

  approveReturn(returnId: number): void {
    const target = this.rmaTarget();
    if (!target) return;
    this.shipmentService.approveReturnRequest(returnId).subscribe({
      next: () => {
        this.toast.success('Retour approuvé.');
        this.openRmaModal(target);
      },
      error: (err) => {
        this.toast.error(err.error?.message || "Impossible d'approuver ce retour.");
      }
    });
  }

  completeReturn(returnId: number): void {
    const target = this.rmaTarget();
    if (!target) return;
    this.shipmentService.completeReturnRequest(returnId).subscribe({
      next: () => {
        this.toast.success('Retour clôturé.');
        this.openRmaModal(target);
      },
      error: (err) => {
        this.toast.error(err.error?.message || 'Impossible de clôturer ce retour.');
      }
    });
  }

  returnStatusLabel(status: string): string {
    if (status === 'REQUESTED') return 'Demandé';
    if (status === 'APPROVED') return 'Approuvé';
    if (status === 'COMPLETED') return 'Clôturé';
    return status;
  }

  openCodModal(shipment: ShipmentResponse): void {
    this.codTarget.set(shipment);
    this.codNewAmount.set(Number(shipment.codAmount ?? 0));
  }

  submitCodUpdate(): void {
    const target = this.codTarget();
    const amount = Number(this.codNewAmount());
    if (!target || amount <= 0) {
      this.toast.warning('Veuillez saisir un montant COD strictement positif.');
      return;
    }
    this.updatingCod.set(true);
    this.shipmentService.updateCodAmount(target.id, amount).subscribe({
      next: (updated) => {
        this.updatingCod.set(false);
        this.codTarget.set(null);
        this.toast.success(`Montant COD de ${updated.trackingCode} mis à jour : ${updated.codAmount} MAD.`);
        this.loadShipments();
      },
      error: (err) => {
        this.updatingCod.set(false);
        this.toast.error(err.error?.message || 'Modification COD impossible.');
      }
    });
  }

  openHistoryModal(shipment: ShipmentResponse): void {
    this.historyTarget.set(shipment);
    this.historyEntries.set([]);
    this.loadingHistory.set(true);
    this.shipmentService.getStatusHistory(shipment.id).subscribe({
      next: (entries) => {
        this.historyEntries.set(entries);
        this.loadingHistory.set(false);
      },
      error: () => {
        this.loadingHistory.set(false);
        this.toast.error("Impossible de charger l'historique.");
      }
    });
  }

  openRmaModal(shipment: ShipmentResponse): void {
    this.rmaTarget.set(shipment);
    this.rmaParcels.set(shipment.parcels.map(p => p.id));
    this.rmaReason.set('');
    this.existingReturns.set([]);
    this.loadingReturns.set(true);
    this.shipmentService.getReturnRequests(shipment.id).subscribe({
      next: (list) => {
        this.existingReturns.set(list);
        this.loadingReturns.set(false);
      },
      error: () => {
        this.loadingReturns.set(false);
      }
    });
  }

  submitRma(): void {
    const target = this.rmaTarget();
    const reason = this.rmaReason().trim();
    if (!target || !reason) {
      this.toast.warning('Veuillez préciser le motif du retour RMA.');
      return;
    }

    this.submittingRma.set(true);
    this.shipmentService.createReturnRequest(target.id, reason, this.rmaParcels()).subscribe({
      next: (rma) => {
        this.submittingRma.set(false);
        this.rmaTarget.set(null);
        this.toast.success(`Retour RMA créé : ${rma.returnTrackingCode}`);
        this.loadShipments();
        this.loadNotifications();
      },
      error: (err) => {
        this.submittingRma.set(false);
        this.toast.error(err.error?.message || 'Impossible de créer le retour RMA.');
      }
    });
  }

  openBulkImportModal(): void {
    this.importReport.set(null);
    this.selectedCsvFile.set(null);
    this.bulkImportOpen.set(true);
  }

  downloadSampleCsv(): void {
    const csv =
      'clientId,originAddress,destinationAddress,priority,weightKg,lengthCm,widthCm,heightCm,fragile,paymentMode,codAmount\n' +
      '1,Casablanca Maarif,Rabat Agdal,EXPRESS,3.5,40,30,20,false,COD,350.00\n' +
      '1,Tanger Centre,Fes Ville Nouvelle,STANDARD,5.0,30,25,20,true,PREPAID,\n';
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'modele-expeditions-smartlogistics.csv';
    a.click();
    window.URL.revokeObjectURL(url);
  }

  onCsvSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.selectedCsvFile.set(input.files?.[0] ?? null);
  }

  submitBulkImport(): void {
    const file = this.selectedCsvFile();
    if (!file) {
      return;
    }
    this.importingCsv.set(true);
    this.shipmentService.bulkImportCsv(file).subscribe({
      next: (report) => {
        this.importReport.set(report);
        this.importingCsv.set(false);
        this.toast.success(`${report.createdCount}/${report.totalRows} expédition(s) importée(s).`);
        this.loadShipments();
        this.loadNotifications();
      },
      error: (err) => {
        this.toast.error(err.error?.message || "Erreur lors de l'import CSV.");
        this.importingCsv.set(false);
      }
    });
  }

  readonly payingShipmentId = signal<number | null>(null);
  readonly codLinkModal = signal<{ trackingCode: string; url: string } | null>(null);

  payPrepaidShipment(shipment: ShipmentResponse): void {
    this.payingShipmentId.set(shipment.id);
    this.billingService.initiatePayment({
      shipmentId: shipment.id,
      payerType: 'SENDER',
      purpose: 'SHIPPING_FEE'
    }).subscribe({
      next: (pay) => {
        this.payingShipmentId.set(null);
        void this.router.navigate(['/billing/pay', pay.id]);
      },
      error: (err) => {
        this.payingShipmentId.set(null);
        this.toast.error(err?.error?.message ?? "Impossible d'ouvrir le paiement simulé.");
      }
    });
  }

  repriceShipment(shipment: ShipmentResponse): void {
    this.payingShipmentId.set(shipment.id);
    this.shipmentService.repriceShipment(shipment.id).subscribe({
      next: (updated) => {
        this.payingShipmentId.set(null);
        this.toast.success(`Tarif recalculé : ${updated.shippingPrice?.toFixed(2) ?? ''} MAD`);
        this.loadShipments();
      },
      error: (err) => {
        this.payingShipmentId.set(null);
        this.toast.error(err?.error?.message ?? 'Recalcul tarifaire indisponible.');
      }
    });
  }

  createRecipientCodLink(shipment: ShipmentResponse): void {
    this.payingShipmentId.set(shipment.id);
    this.billingService.initiatePayment({
      shipmentId: shipment.id,
      payerType: 'RECIPIENT',
      purpose: 'COD',
      generatePublicLink: true
    }).subscribe({
      next: async (pay) => {
        this.payingShipmentId.set(null);
        if (!pay.publicToken) {
          this.toast.error('Jeton de paiement indisponible.');
          return;
        }
        const url = `${window.location.origin}/pay/${pay.publicToken}`;
        try {
          if (navigator.clipboard?.writeText) {
            await navigator.clipboard.writeText(url);
            this.toast.success('Lien de paiement COD copié (simulation).');
            return;
          }
        } catch {
          // HTTP without TLS blocks clipboard API
        }
        this.codLinkModal.set({ trackingCode: shipment.trackingCode, url });
      },
      error: (err) => {
        this.payingShipmentId.set(null);
        this.toast.error(err?.error?.message ?? 'Impossible de générer le lien COD.');
      }
    });
  }

  paymentStatusLabel(status?: string): string {
    return ({ PAID: 'Payé', REFUNDED: 'Remboursé', UNPAID: 'À payer' } as Record<string, string>)[status ?? 'UNPAID'] ?? 'À payer';
  }

  totalWeight(shipment: ShipmentResponse): number {
    if (shipment.totalBillableWeightKg !== null && shipment.totalBillableWeightKg !== undefined) {
      return shipment.totalBillableWeightKg;
    }
    return shipment.parcels.reduce((acc, p) => acc + p.weightKg, 0);
  }

  statusLabel(status: ExtendedShipmentStatus) {
    return ({
      CREATED: 'Créée', ASSIGNED: 'Affectée', PICKED_UP: 'Collectée', IN_TRANSIT: 'En transit',
      AT_HUB: 'Au hub', OUT_FOR_DELIVERY: 'En livraison', DELIVERED: 'Livrée',
      DELAYED: 'En retard', FAILED: 'Échec de livraison', RETURN_IN_PROGRESS: 'Retour en cours',
      RETURNED: 'Retournée', CANCELLED: 'Annulée', LOST: 'Perdue'
    } as const)[status] ?? status;
  }

  statusBadgeClass(status: ExtendedShipmentStatus): string {
    switch (status) {
      case 'CREATED':
        return 'bg-slate-100 text-slate-700';
      case 'ASSIGNED':
      case 'PICKED_UP':
        return 'bg-sky-100 text-sky-800';
      case 'IN_TRANSIT':
      case 'AT_HUB':
      case 'OUT_FOR_DELIVERY':
        return 'bg-amber-100 text-amber-800';
      case 'DELIVERED':
        return 'bg-emerald-100 text-emerald-800';
      case 'DELAYED':
        return 'bg-orange-100 text-orange-800';
      case 'FAILED':
        return 'bg-rose-100 text-rose-800';
      case 'RETURN_IN_PROGRESS':
      case 'RETURNED':
        return 'bg-amber-100 text-amber-900';
      case 'CANCELLED':
        return 'bg-rose-100 text-rose-700';
      case 'LOST':
        return 'bg-slate-900 text-white';
    }
  }
}
