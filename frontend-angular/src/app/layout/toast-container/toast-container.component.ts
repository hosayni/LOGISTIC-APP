import { Component, inject } from '@angular/core';
import { ToastMessage, ToastService } from '../../core/services/toast.service';

@Component({
  selector: 'app-toast-container',
  standalone: true,
  template: `
    @if (toastService.toasts().length > 0) {
      <div
        class="fixed bottom-4 right-4 z-[100] flex w-full max-w-sm flex-col gap-2.5 px-4 sm:px-0 pointer-events-none"
        role="status"
        aria-live="polite"
      >
        @for (toast of toastService.toasts(); track toast.id) {
          <div
            class="pointer-events-auto flex items-start gap-3 rounded-xl border bg-white p-4 shadow-lg ring-1 ring-slate-900/5 transition-all"
            [class]="containerClass(toast)"
          >
            <span
              class="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-sm font-bold"
              [class]="iconWrapClass(toast)"
              aria-hidden="true"
            >
              @switch (toast.type) {
                @case ('success') {
                  <svg class="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2.4">
                    <path stroke-linecap="round" stroke-linejoin="round" d="M5 13l4 4L19 7" />
                  </svg>
                }
                @case ('error') {
                  <svg class="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2.4">
                    <path stroke-linecap="round" stroke-linejoin="round" d="M6 18L18 6M6 6l12 12" />
                  </svg>
                }
                @case ('warning') {
                  <svg class="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2.2">
                    <path stroke-linecap="round" stroke-linejoin="round" d="M12 9v4m0 4h.01M10.29 3.86l-7.4 12.82A1 1 0 003.75 18h16.5a1 1 0 00.86-1.32l-7.4-12.82a1 1 0 00-1.72 0z" />
                  </svg>
                }
                @default {
                  <svg class="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2.2">
                    <path stroke-linecap="round" stroke-linejoin="round" d="M13 16h-1v-4h-1m1-4h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z" />
                  </svg>
                }
              }
            </span>
            <div class="min-w-0 flex-1">
              @if (toast.title) {
                <p class="text-xs font-bold uppercase tracking-wide text-slate-900">{{ toast.title }}</p>
              }
              <p class="mt-0.5 text-sm text-slate-600 leading-snug">{{ toast.message }}</p>
            </div>
            <button
              type="button"
              (click)="toastService.dismiss(toast.id)"
              class="shrink-0 rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600 transition-colors cursor-pointer"
              aria-label="Fermer la notification"
            >
              <svg class="h-4 w-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
                <path stroke-linecap="round" stroke-linejoin="round" d="M6 18L18 6M6 6l12 12" />
              </svg>
            </button>
          </div>
        }
      </div>
    }
  `
})
export class ToastContainerComponent {
  readonly toastService = inject(ToastService);

  containerClass(toast: ToastMessage): string {
    switch (toast.type) {
      case 'success':
        return 'border-emerald-200';
      case 'error':
        return 'border-rose-200';
      case 'warning':
        return 'border-amber-200';
      default:
        return 'border-slate-200';
    }
  }

  iconWrapClass(toast: ToastMessage): string {
    switch (toast.type) {
      case 'success':
        return 'bg-emsi-soft text-emsi';
      case 'error':
        return 'bg-rose-50 text-rose-700';
      case 'warning':
        return 'bg-amber-50 text-amber-700';
      default:
        return 'bg-slate-100 text-slate-700';
    }
  }
}
