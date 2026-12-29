import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { Role } from '../../core/models/auth.model';

interface NavItem {
  label: string;
  icon: string;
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
  readonly collapsed = input(false);
  readonly navigate = output<void>();
  private readonly authService = inject(AuthService);

  private readonly allItems: NavItem[] = [
    { label: 'Tableau de bord', icon: '▦', route: '/dashboard', roles: ['ADMIN', 'CLIENT', 'DRIVER'] },
    { label: 'Clients', icon: '♙', route: '/clients', roles: ['ADMIN', 'CLIENT'] },
    { label: 'Expéditions', icon: '◇', route: '/shipments', badge: 'M2', roles: ['ADMIN', 'CLIENT', 'DRIVER'] },
    { label: 'Véhicules', icon: '▱', route: '/vehicles', badge: 'M3', roles: ['ADMIN', 'DRIVER'] },
    { label: 'Chauffeurs', icon: '♧', route: '/drivers', badge: 'M4', roles: ['ADMIN', 'DRIVER'] },
    { label: 'Suivi Temps Réel', icon: '◎', route: '/tracking', badge: 'M5', roles: ['ADMIN', 'CLIENT', 'DRIVER'] },
    { label: 'Facturation', icon: '▤', route: '/billing', badge: 'M6', roles: ['ADMIN', 'CLIENT'] }
  ];

  readonly visibleItems = computed(() => {
    const role = this.authService.userRole();
    if (!role) {
      return [];
    }
    return this.allItems.filter((item) => item.roles.includes(role));
  });
}
