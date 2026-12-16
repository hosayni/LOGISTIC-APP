import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { Role } from '../../core/models/auth.model';

interface ModuleCard {
  title: string;
  description: string;
  route: string;
  owner: string;
  status: 'Actif' | 'Placeholder';
  roles: Role[];
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './dashboard.component.html'
})
export class DashboardComponent {
  private readonly authService = inject(AuthService);
  readonly currentUser = this.authService.currentUser;

  private readonly cards: ModuleCard[] = [
    {
      title: 'Gestion Clients',
      description: 'CRUD Clients complet et carnet d’adresses (livraison / facturation).',
      route: '/clients',
      owner: 'Membre 1 • port 8081',
      status: 'Actif',
      roles: ['ADMIN', 'CLIENT']
    },
    {
      title: 'Expéditions',
      description: 'Création, suivi des colis et statuts de livraison.',
      route: '/shipments',
      owner: 'Membre 2 • port 8082',
      status: 'Placeholder',
      roles: ['ADMIN', 'CLIENT', 'DRIVER']
    },
    {
      title: 'Véhicules',
      description: 'Flotte de véhicules, capacités et maintenance.',
      route: '/vehicles',
      owner: 'Membre 3 • port 8083',
      status: 'Placeholder',
      roles: ['ADMIN', 'DRIVER']
    },
    {
      title: 'Chauffeurs & Affectations',
      description: 'Gestion des conducteurs et affectation aux tournées.',
      route: '/drivers',
      owner: 'Membre 4 • port 8084',
      status: 'Placeholder',
      roles: ['ADMIN', 'DRIVER']
    },
    {
      title: 'Suivi Temps Réel',
      description: 'Géolocalisation et événements de parcours en direct.',
      route: '/tracking',
      owner: 'Membre 5 • port 8085',
      status: 'Placeholder',
      roles: ['ADMIN', 'CLIENT', 'DRIVER']
    },
    {
      title: 'Facturation & Rapports',
      description: 'Devis, factures clients et tableaux analytiques.',
      route: '/billing',
      owner: 'Membre 6 • port 8086',
      status: 'Placeholder',
      roles: ['ADMIN', 'CLIENT']
    }
  ];

  readonly visibleCards = computed(() => {
    const role = this.authService.userRole();
    if (!role) {
      return [];
    }
    return this.cards.filter((card) => card.roles.includes(role));
  });
}
