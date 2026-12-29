import { Component, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { SidebarComponent } from '../sidebar/sidebar.component';
import { HeaderComponent } from '../header/header.component';
import { ToastContainerComponent } from '../toast-container/toast-container.component';
import { ConfirmModalComponent } from '../confirm-modal/confirm-modal.component';

@Component({
  selector: 'app-main-layout',
  standalone: true,
  imports: [
    RouterOutlet,
    SidebarComponent,
    HeaderComponent,
    ToastContainerComponent,
    ConfirmModalComponent
  ],
  templateUrl: './main-layout.component.html'
})
export class MainLayoutComponent {
  readonly collapsed = signal(false);
  readonly mobileOpen = signal(false);

  toggleNavigation(): void {
    if (window.matchMedia('(max-width: 960px)').matches) {
      this.mobileOpen.update(value => !value);
    } else {
      this.collapsed.update(value => !value);
    }
  }
}
