import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../../core/services/auth.service';
import { Client } from '../../models/client.model';
import { ClientService } from '../../services/client.service';

@Component({
  selector: 'app-client-list',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './client-list.component.html'
})
export class ClientListComponent implements OnInit {
  private readonly clientService = inject(ClientService);
  private readonly authService = inject(AuthService);

  readonly clients = signal<Client[]>([]);
  readonly searchTerm = signal('');
  readonly loading = signal(true);
  readonly errorMessage = signal<string | null>(null);
  readonly isAdmin = computed(() => this.authService.userRole() === 'ADMIN');

  readonly filteredClients = computed(() => {
    const query = this.searchTerm().trim().toLowerCase();
    if (!query) {
      return this.clients();
    }
    return this.clients().filter(
      (c) =>
        c.fullName.toLowerCase().includes(query) ||
        c.email.toLowerCase().includes(query) ||
        c.phone.toLowerCase().includes(query)
    );
  });

  ngOnInit(): void {
    this.loadClients();
  }

  loadClients(): void {
    this.loading.set(true);
    this.errorMessage.set(null);
    this.clientService.getAll().subscribe({
      next: (data) => {
        this.clients.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(
          err?.error?.message ?? 'Impossible de charger la liste des clients.'
        );
      }
    });
  }

  onSearch(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.searchTerm.set(input.value);
  }

  deleteClient(client: Client): void {
    if (!confirm(`Voulez-vous désactiver le client "${client.fullName}" ?`)) {
      return;
    }
    this.clientService.softDelete(client.id).subscribe({
      next: () => {
        this.clients.update((list) => list.filter((item) => item.id !== client.id));
      },
      error: (err) => {
        this.errorMessage.set(err?.error?.message ?? 'Suppression impossible.');
      }
    });
  }
}
