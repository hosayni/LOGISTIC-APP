import { Injectable, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class ThemeService {
  readonly dark = signal(localStorage.getItem('smartlogistics_theme') === 'dark');

  constructor() { this.apply(); }

  toggle(): void {
    this.dark.update(value => !value);
    this.apply();
  }

  private apply(): void {
    const theme = this.dark() ? 'dark' : 'light';
    document.documentElement.dataset['theme'] = theme;
    localStorage.setItem('smartlogistics_theme', theme);
  }
}
