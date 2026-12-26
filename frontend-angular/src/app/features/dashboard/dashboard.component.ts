import { driverSections } from '../drivers/driver-navigation';
import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { Role } from '../../core/models/auth.model';

interface QuickAction {
  title: string;
  subtitle: string;
  route: string;
  cta: string;
  accent: string;
  iconBg: string;
  iconPath: string;
  primary?: boolean;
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
  readonly role = computed(() => this.authService.userRole());

  readonly driverSections = driverSections;
  readonly isDriver = computed(() => this.role() === 'DRIVER');
  readonly isAdmin = computed(() => this.role() === 'ADMIN');
  readonly isClient = computed(() => this.role() === 'CLIENT');

  readonly roleLabel = computed(() => {
    switch (this.role()) {
      case 'ADMIN':
        return 'Espace Administrateur';
      case 'DRIVER':
        return 'Espace Chauffeur';
      case 'CLIENT':
        return 'Espace Client';
      default:
        return 'SmartLogistics';
    }
  });

  readonly subtitle = computed(() => {
    switch (this.role()) {
      case 'ADMIN':
        return 'Pilotez vos clients, expéditions, flotte et affectations en un seul endroit.';

      case 'CLIENT':
        return 'Suivez vos colis, gérez vos adresses et consultez vos factures facilement.';
      default:
        return 'Bienvenue sur votre espace logistique.';
    }
  });

  private readonly allActions: QuickAction[] = [
    {
      title: 'Gestion Utilisateurs',
      subtitle: 'Création, édition, rôles (ADMIN/CLIENT/DRIVER) et activation des comptes.',
      route: '/users',
      cta: 'Gérer les utilisateurs',
      accent: 'text-emerald-700',
      iconBg: 'bg-emerald-100 text-emerald-700',
      iconPath: 'M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197',
      roles: ['ADMIN']
    },
    {
      title: 'Clients',
      subtitle: 'Consulter les comptes clients et leurs carnets d’adresses.',
      route: '/clients',
      cta: 'Gérer les clients',
      accent: 'text-emerald-700',
      iconBg: 'bg-emerald-100 text-emerald-700',
      iconPath: 'M17 20h5v-2a3 3 0 00-5.356-1.857M17 20H7m10 0v-2c0-.656-.126-1.283-.356-1.857M7 20H2v-2a3 3 0 015.356-1.857M7 20v-2c0-.656.126-1.283.356-1.857m0 0a5.002 5.002 0 019.288 0M15 7a3 3 0 11-6 0 3 3 0 016 0z',
      roles: ['ADMIN']
    },
    {
      title: 'Expéditions',
      subtitle: 'Créer, rechercher et suivre l’état de chaque colis.',
      route: '/shipments',
      cta: 'Voir les expéditions',
      accent: 'text-sky-700',
      iconBg: 'bg-sky-100 text-sky-700',
      iconPath: 'M20 7l-8-4-8 4m16 0l-8 4m8-4v10l-8 4m0-10L4 7m8 4v10M4 7v10l8 4',
      roles: ['ADMIN', 'CLIENT']
    },
    {
      title: 'Flotte de Véhicules',
      subtitle: 'Disponibilité, capacité de charge et carnet de maintenance.',
      route: '/vehicles',
      cta: 'Gérer la flotte',
      accent: 'text-amber-700',
      iconBg: 'bg-amber-100 text-amber-700',
      iconPath: 'M8 17a2 2 0 100 4 2 2 0 000-4zm10 0a2 2 0 100 4 2 2 0 000-4zM3 6h11v9H3V6zm11 3h4l3 3v3h-7V9z',
      roles: ['ADMIN']
    },
    {
      title: 'Chauffeurs & Missions',
      subtitle: 'Profils, permis, temps de conduite et affectation aux colis.',
      route: '/drivers',
      cta: 'Gérer les missions',
      accent: 'text-indigo-700',
      iconBg: 'bg-indigo-100 text-indigo-700',
      iconPath: 'M12 4.354a4 4 0 110 5.292M15 21H3v-1a6 6 0 0112 0v1zm0 0h6v-1a6 6 0 00-9-5.197',
      roles: ['ADMIN']
    },
    {
      title: 'Suivi des Colis',
      subtitle: 'Timeline des étapes de livraison et alertes de retard.',
      route: '/tracking',
      cta: 'Suivre un colis',
      accent: 'text-teal-700',
      iconBg: 'bg-teal-100 text-teal-700',
      iconPath: 'M17.657 16.657L13.414 20.9a2 2 0 01-2.828 0l-4.243-4.243a8 8 0 1111.314 0z M15 11a3 3 0 11-6 0 3 3 0 016 0z',
      roles: ['ADMIN', 'CLIENT']
    },
    {
      title: 'Facturation',
      subtitle: 'Factures, paiements et rapports journaliers.',
      route: '/billing',
      cta: 'Voir les factures',
      accent: 'text-rose-700',
      iconBg: 'bg-rose-100 text-rose-700',
      iconPath: 'M9 14l6-6m-5.5.5h.01m4.99 5h.01M19 21V5a2 2 0 00-2-2H7a2 2 0 00-2 2v16l3.5-2 3.5 2 3.5-2 3.5 2z',
      roles: ['ADMIN', 'CLIENT']
    }
  ];

  readonly visibleActions = computed(() => {
    const role = this.role();
    if (!role) {
      return [];
    }
    return this.allActions.filter((action) => action.roles.includes(role));
  });
}
