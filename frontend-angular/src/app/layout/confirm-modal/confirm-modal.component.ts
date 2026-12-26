import { Component, HostListener, inject } from '@angular/core';
import { ConfirmDialogService } from '../../core/services/confirm-dialog.service';

@Component({
  selector: 'app-confirm-modal',
  standalone: true,
  template: `
    @if (dialog.state(); as s) {
      <div
        class="fixed inset-0 z-[110] flex items-center justify-center bg-slate-900/45 backdrop-blur-[2px] p-4"
        role="dialog"
        aria-modal="true"
        [attr.aria-label]="s.title"
        (click)="dialog.cancel()"
      >
        <div
          class="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-6 shadow-2xl space-y-5"
          (click)="$event.stopPropagation()"
        >
          <div class="flex items-start gap-3.5">
            <div
              class="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl"
              [class]="s.variant === 'danger' ? 'bg-rose-50 text-rose-700' : 'bg-emsi-soft text-emsi'"
              aria-hidden="true"
            >
              <svg class="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
                <path
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  d="M12 9v4m0 4h.01M10.29 3.86l-7.4 12.82A1 1 0 003.75 18h16.5a1 1 0 00.86-1.32l-7.4-12.82a1 1 0 00-1.72 0z"
                />
              </svg>
            </div>
            <div class="min-w-0 flex-1">
              <h3 class="text-base font-bold text-slate-900">{{ s.title }}</h3>
              <p class="mt-1.5 text-sm text-slate-600 leading-relaxed">{{ s.message }}</p>
            </div>
          </div>

          <div class="flex items-center justify-end gap-2.5 border-t border-slate-100 pt-4">
            <button
              type="button"
              (click)="dialog.cancel()"
              class="rounded-xl border border-slate-300 bg-white px-4 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-50 transition-colors cursor-pointer"
            >
              {{ s.cancelLabel }}
            </button>
            <button
              type="button"
              (click)="dialog.accept()"
              class="rounded-xl px-4 py-2 text-sm font-semibold text-white transition-colors cursor-pointer"
              [class]="
                s.variant === 'danger'
                  ? 'bg-rose-600 hover:bg-rose-700'
                  : 'bg-emsi hover:bg-emsi-dark'
              "
            >
              {{ s.confirmLabel }}
            </button>
          </div>
        </div>
      </div>
    }
  `
})
export class ConfirmModalComponent {
  readonly dialog = inject(ConfirmDialogService);

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.dialog.state()) {
      this.dialog.cancel();
    }
  }
}
