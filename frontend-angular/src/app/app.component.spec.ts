import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AppComponent } from './app.component';
import { ThemeService } from './layout/theme.service';

describe('AppComponent', () => {
  beforeEach(async () => {
    localStorage.removeItem('smartlogistics_theme');
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [provideRouter([])]
    }).compileComponents();
  });

  afterEach(() => {
    localStorage.removeItem('smartlogistics_theme');
    delete document.documentElement.dataset['theme'];
  });

  it('creates the application with a router outlet', () => {
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('router-outlet')).toBeTruthy();
  });

  it('applies and persists the selected theme', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const theme = TestBed.inject(ThemeService);
    expect(fixture.componentInstance.theme).toBe(theme);
    theme.toggle();
    expect(document.documentElement.dataset['theme']).toBe('dark');
    expect(localStorage.getItem('smartlogistics_theme')).toBe('dark');
    theme.toggle();
    expect(document.documentElement.dataset['theme']).toBe('light');
  });
});
