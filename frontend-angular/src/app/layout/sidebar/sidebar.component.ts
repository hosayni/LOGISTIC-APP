import { driverSections } from '../../features/drivers/driver-navigation';
import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { Role } from '../../core/models/auth.model';

interface NavItem {
  label: string;
  route: string;
  icon: string;
  badge?: string;
  roles: Role[];
}

const ICONS = {
  dashboard: 'M3 3h7v7H3zM14 3h7v5h-7zM14 12h7v9h-7zM3 14h7v7H3z',
  users: 'M16 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2M10 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM20 8v6M23 11h-6',
  clients: 'M3 21h18M5 21V7l7-4 7 4v14M9 10h.01M15 10h.01M9 14h.01M15 14h.01M10 21v-4h4v4',
  shipments: 'm12 3 9 5-9 5-9-5 9-5zM3 8v9l9 5 9-5V8M12 13v9',
  vehicles: 'M3 7h11v10H3zM14 10h4l3 3v4h-7M7 20a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM17 20a2 2 0 1 0 0-4 2 2 0 0 0 0 4z',
  route: 'M4 19V5h10M4 19l6-6 4 4 6-6M14 5h6v6',
  scan: 'M4 4h5v5H4zM15 4h5v5h-5zM4 15h5v5H4zM15 15h2M19 15h1M15 19h5M11 4v2M11 11h3M4 11v3M11 15v5',
  drivers: 'M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z',
  tracking: 'M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0zM12 10a2 2 0 1 0 0-4 2 2 0 0 0 0 4z',
  billing: 'M6 3h12v18l-6-4-6 4V3zM9 8h6M9 12h6',
  fallback: 'M4 12h16M12 4v16M5 5l14 14M19 5 5 19'
};

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './sidebar.component.html'
})
export class SidebarComponent {
  private readonly authService = inject(AuthService);

  private readonly allItems: NavItem[] = [
    { label: 'Tableau de bord', route: '/dashboard', icon: ICONS.dashboard, roles: ['ADMIN', 'CLIENT'] },
    { label: 'Utilisateurs', route: '/users', icon: ICONS.users, roles: ['ADMIN'] },
    { label: 'Clients', route: '/clients', icon: ICONS.clients, roles: ['ADMIN'] },
    { label: 'Expéditions', route: '/shipments', icon: ICONS.shipments, roles: ['ADMIN', 'CLIENT'] },
    { label: 'Véhicules', route: '/vehicles', icon: ICONS.vehicles, roles: ['ADMIN'] },
    { label: 'Tourn\u00e9es', route: '/dispatch', icon: ICONS.route, roles: ['ADMIN'] },
    { label: 'Scan des colis', route: '/scan', icon: ICONS.scan, roles: ['ADMIN'] },
    { label: 'Chauffeurs', route: '/drivers', icon: ICONS.drivers, roles: ['ADMIN'] },
    { label: 'Suivi Temps Réel', route: '/tracking', icon: ICONS.tracking, roles: ['ADMIN', 'CLIENT'] },
    { label: 'Facturation', route: '/billing', icon: ICONS.billing, roles: ['ADMIN', 'CLIENT'] },
    { label: 'Mon profil', route: '/profile', icon: ICONS.users, roles: ['CLIENT'] }
  ];

  readonly isDriver = computed(() => this.authService.userRole() === 'DRIVER');
  readonly visibleItems = computed<Pick<NavItem, 'label' | 'route' | 'badge' | 'icon'>[]>(() => {
    const role = this.authService.userRole();
    if (!role) {
      return [];
    }
    if (role === 'DRIVER') {
      return [
        { label: 'Accueil', route: '/dashboard' },
        { label: 'Scan des colis', route: '/scan' },
        ...driverSections.flatMap(section => section.links)
      ].map(item => ({ ...item, icon: this.iconFor(item.route) }));
    }
    return this.allItems.filter(item => item.roles.includes(role));
  });

  readonly groups = computed(() => {
    const items = this.visibleItems();
    const sections = this.isDriver()
      ? [
          { title: 'Espace de travail', routes: ['/dashboard', '/scan'] },
          ...driverSections.map(section => ({ title: section.title, routes: section.links.map(link => link.route) }))
        ]
      : [
          { title: 'Vue générale', routes: ['/dashboard'] },
          { title: 'Opérations', routes: ['/shipments', '/tracking', '/dispatch', '/scan'] },
          { title: 'Flotte', routes: ['/vehicles', '/drivers'] },
          { title: 'Gestion', routes: ['/clients', '/users', '/billing', '/profile'] }
        ];
    return sections.map(section => ({
      title: section.title,
      items: section.routes.flatMap(route => items.filter(item => item.route === route))
    })).filter(section => section.items.length);
  });

  private iconFor(route: string): string {
    if (route.startsWith('/drivers')) return ICONS.drivers;
    if (route.startsWith('/shipments')) return ICONS.shipments;
    if (route.startsWith('/tracking')) return ICONS.tracking;
    if (route.startsWith('/scan')) return ICONS.scan;
    if (route === '/dashboard') return ICONS.dashboard;
    if (route === '/billing') return ICONS.billing;
    if (route === '/users') return ICONS.users;
    if (route === '/clients') return ICONS.clients;
    if (route === '/vehicles') return ICONS.vehicles;
    if (route === '/dispatch') return ICONS.route;
    return ICONS.fallback;
  }
}
