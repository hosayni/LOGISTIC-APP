import { driverSections } from '../../features/drivers/driver-navigation';
import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { Role } from '../../core/models/auth.model';

interface NavItem {
  label: string;
  route: string;
  badge?: string;
  roles: Role[];
}

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './sidebar.component.html'
})
export class SidebarComponent {
  private readonly authService = inject(AuthService);

  private readonly allItems: NavItem[] = [
    { label: 'Tableau de bord', route: '/dashboard', roles: ['ADMIN', 'CLIENT'] },
    { label: 'Utilisateurs', route: '/users', roles: ['ADMIN'] },
    { label: 'Clients', route: '/clients', roles: ['ADMIN'] },
    { label: 'Expéditions', route: '/shipments', roles: ['ADMIN', 'CLIENT'] },
    { label: 'Véhicules', route: '/vehicles', roles: ['ADMIN'] },
    { label: 'Tourn\u00e9es', route: '/dispatch', roles: ['ADMIN'] },
    { label: 'Scan des colis', route: '/scan', roles: ['ADMIN'] },
    { label: 'Chauffeurs', route: '/drivers', roles: ['ADMIN'] },
    { label: 'Suivi Temps Réel', route: '/tracking', roles: ['ADMIN', 'CLIENT'] },
    { label: 'Facturation', route: '/billing', roles: ['ADMIN', 'CLIENT'] }
  ];

  readonly isDriver = computed(() => this.authService.userRole() === 'DRIVER');
  readonly visibleItems = computed<Pick<NavItem, 'label' | 'route' | 'badge'>[]>(() => {
    const role = this.authService.userRole();
    if (!role) {
      return [];
    }
    if (role === 'DRIVER') {
      return [
        { label: 'Accueil', route: '/dashboard' },
        { label: 'Scan des colis', route: '/scan' },
        ...driverSections.flatMap(section => section.links)
      ];
    }
    return this.allItems.filter(item => item.roles.includes(role));
  });
}
