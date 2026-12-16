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
    { label: 'Tableau de bord', route: '/dashboard', roles: ['ADMIN', 'CLIENT', 'DRIVER'] },
    { label: 'Clients', route: '/clients', roles: ['ADMIN', 'CLIENT'] },
    { label: 'Expéditions', route: '/shipments', badge: 'M2', roles: ['ADMIN', 'CLIENT', 'DRIVER'] },
    { label: 'Véhicules', route: '/vehicles', badge: 'M3', roles: ['ADMIN', 'DRIVER'] },
    { label: 'Chauffeurs', route: '/drivers', badge: 'M4', roles: ['ADMIN', 'DRIVER'] },
    { label: 'Suivi Temps Réel', route: '/tracking', badge: 'M5', roles: ['ADMIN', 'CLIENT', 'DRIVER'] },
    { label: 'Facturation', route: '/billing', badge: 'M6', roles: ['ADMIN', 'CLIENT'] }
  ];

  readonly visibleItems = computed(() => {
    const role = this.authService.userRole();
    if (!role) {
      return [];
    }
    return this.allItems.filter((item) => item.roles.includes(role));
  });
}
