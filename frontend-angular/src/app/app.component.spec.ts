import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AppComponent } from './app.component';
import { AuthService } from './core/services/auth.service';
import { DashboardComponent } from './features/dashboard/dashboard.component';
import { ThemeService } from './layout/theme.service';

describe('AppComponent', () => {
  beforeEach(() => {
    localStorage.removeItem('smartlogistics_theme');
  });

  afterEach(() => {
    localStorage.removeItem('smartlogistics_theme');
    delete document.documentElement.dataset['theme'];
  });

  it('should create the app', async () => {
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [provideRouter([])]
    }).compileComponents();
    const fixture = TestBed.createComponent(AppComponent);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('renders the driver dashboard and its operational links', async () => {
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [
        provideRouter([{ path: 'dashboard', component: DashboardComponent }]),
        { provide: AuthService, useValue: {
          userRole: () => 'DRIVER', currentUser: () => ({ fullName: 'Test Driver' })
        } }
      ]
    }).compileComponents();
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    await fixture.whenStable();
    const page: HTMLElement = fixture.nativeElement;
    expect(page.textContent).toContain('Test Driver');
    expect(Array.from(page.querySelectorAll('a'), a => a.getAttribute('href'))).toEqual([
      '/drivers', '/tracking', '/shipments', '/drivers/history', '/drivers/profile'
    ]);
  });

  it('toggles and persists the selected theme', async () => {
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [provideRouter([])]
    }).compileComponents();

    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const theme = TestBed.inject(ThemeService);

    theme.toggle();
    expect(theme.dark()).toBe(true);
    expect(document.documentElement.dataset['theme']).toBe('dark');
    expect(localStorage.getItem('smartlogistics_theme')).toBe('dark');

    theme.toggle();
    expect(theme.dark()).toBe(false);
    expect(document.documentElement.dataset['theme']).toBe('light');
    expect(localStorage.getItem('smartlogistics_theme')).toBe('light');
  });
});
