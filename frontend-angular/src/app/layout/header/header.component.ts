import { Component, inject, output } from '@angular/core';
import { ThemeService } from '../theme.service';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-header',
  standalone: true,
  templateUrl: './header.component.html'
})
export class HeaderComponent {
  private readonly authService = inject(AuthService);
  readonly theme = inject(ThemeService);
  readonly toggleNavigation = output<void>();
  readonly currentUser = this.authService.currentUser;

  logout(): void {
    this.authService.logout();
  }
}
