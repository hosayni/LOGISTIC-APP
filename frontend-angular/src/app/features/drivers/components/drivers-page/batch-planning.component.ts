import { DecimalPipe } from '@angular/common';
import { Component, ElementRef, computed, inject, input, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { DriverService } from '../../services/driver.service';
import { AvailableVehicle, DispatchPreview, Driver, RouteProposal, ShipmentSummary } from '../../models/driver.model';
import { available, compatible, licensed } from '../../models/dispatch';

interface Draft extends RouteProposal {
  enabled: boolean;
  result?: string;
  state?: 'saved' | 'pending' | 'failed' | 'unknown';
}

@Component({
  selector: 'app-batch-planning',
  standalone: true,
  imports: [FormsModule, DecimalPipe],
  templateUrl: './batch-planning.component.html'
})
export class BatchPlanningComponent {
  private readonly api = inject(DriverService);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  readonly drivers = input.required<Driver[]>();
  readonly vehicles = input.required<AvailableVehicle[]>();
  readonly finished = output<number[]>();
  readonly busy = signal(false);
  readonly message = signal('');
  readonly preview = signal<DispatchPreview | null>(null);
  readonly routes = signal<Draft[]>([]);
  readonly submitted = signal(false);
  readonly chosen = computed(() => this.routes().filter(r => r.enabled));
  readonly selectedCount = computed(() => this.chosen().reduce((n,r) => n + r.shipmentIds.length, 0));
  readonly staff = computed(() => this.drivers().filter(d => available(d) && this.preview()?.driverIds.includes(d.id)));
  readonly fleet = computed(() => this.vehicles().filter(v => this.preview()?.vehicleIds.includes(v.id)));
  readonly valid = computed(() => this.chosen().length > 0 && this.chosen().every(r => !this.problem(r)));

  rows = new Map<number, ShipmentSummary>();
  origin = '';
  destination = '';
  notes = '';
  maxStops = 25;

  open(rows: ShipmentSummary[], origin: string, destination: string, notes: string): void {
    this.rows = new Map(rows.map(s => [s.id, s]));
    this.origin = origin;
    this.destination = destination;
    this.notes = notes;
    this.preview.set(null);
    this.routes.set([]);
    this.submitted.set(false);
    this.dialog().nativeElement.showModal();
    void this.generate();
  }

  async generate(): Promise<void> {
    if (this.busy() || this.submitted()) return;
    this.message.set('');
    this.preview.set(null);
    this.routes.set([]);
    if (!Number.isInteger(this.maxStops) || this.maxStops < 1 || this.maxStops > 500) {
      this.message.set('Indiquez une limite de 1 à 500 expéditions par tournée.');
      return;
    }
    this.busy.set(true);
    try {
      const plan = await firstValueFrom(this.api.preview({
        originHub: this.origin, destinationHub: this.destination,
        shipmentIds: [...this.rows.keys()], maxStops: this.maxStops
      }));
      this.preview.set(plan);
      this.routes.set(plan.routes.map(r => ({...r, enabled: true})));
    } catch {
      this.message.set('Planification indisponible. Aucune réservation effectuée.');
    } finally {
      this.busy.set(false);
    }
  }

  update(route: Draft, change: Partial<Draft>): void {
    if (!this.submitted()) this.routes.update(list => list.map(r => r === route ? {...r, ...change} : r));
  }

  vehiclesFor(route: Draft): AvailableVehicle[] {
    const shipments = route.shipmentIds.map(id => this.rows.get(id)!);
    return compatible(this.fleet(), !!this.destination, shipments);
  }

  problem(r: Draft): string {
    if (!r.enabled) return '';
    const driver = this.staff().find(d => d.id === r.driverId);
    const vehicle = this.vehiclesFor(r).find(v => v.id === r.vehicleId);
    if (!driver || !vehicle) return 'Ressource modifiée. Actualisez la liste.';
    if (!licensed(driver, vehicle)) return 'Permis incompatible avec ce véhicule.';
    if (this.chosen().some(other => other !== r && other.driverId === r.driverId))
      return 'Ce chauffeur est déjà sélectionné.';
    if (this.chosen().some(other => other !== r && other.vehicleId === r.vehicleId))
      return 'Ce véhicule est déjà sélectionné.';
    return '';
  }

  async confirm(): Promise<void> {
    if (!this.valid() || this.busy() || this.submitted()) return;
    this.submitted.set(true);
    this.busy.set(true);
    // One transaction per route. A lost response must never cause an automatic replay.
    for (const route of this.chosen()) {
      try {
        const result = await firstValueFrom(this.api.dispatch({
          driverId: route.driverId, vehicleId: route.vehicleId, shipmentIds: route.shipmentIds,
          originHub: this.origin, destinationHub: this.destination, notes: this.notes
        }));
        route.state = result.pending ? 'pending' : 'saved';
        route.result = 'Tournée #' + result.id + (result.pending ? ' · synchronisation en attente' : ' confirmée');
      } catch (err: any) {
        if (err.status >= 400 && err.status < 500) {
          route.state = 'failed';
          route.result = err.error?.message || 'Affectation refusée. Vérifiez les disponibilités.';
        } else {
          route.state = 'unknown';
          route.result = 'Réponse indisponible. Vérifiez les affectations avant toute nouvelle tentative.';
          this.message.set('Envoi interrompu. Les tournées suivantes n’ont pas été envoyées.');
          break;
        }
      } finally {
        this.routes.update(list => [...list]);
      }
    }
    this.busy.set(false);
  }

  close(): void {
    if (this.busy()) return;
    this.dialog().nativeElement.close();
    if (this.submitted()) {
      this.finished.emit(this.chosen().filter(r => r.state === 'saved' || r.state === 'pending' || r.state === 'unknown')
        .flatMap(r => r.shipmentIds));
    }
  }
}
