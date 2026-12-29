import { Injectable, signal } from '@angular/core';

export interface ConfirmDialogOptions {
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  variant?: 'danger' | 'primary';
}

export interface ConfirmDialogState {
  title: string;
  message: string;
  confirmLabel: string;
  cancelLabel: string;
  variant: 'danger' | 'primary';
}

@Injectable({
  providedIn: 'root'
})
export class ConfirmDialogService {
  private resolver: ((result: boolean) => void) | null = null;
  private readonly stateSignal = signal<ConfirmDialogState | null>(null);
  readonly state = this.stateSignal.asReadonly();

  confirm(options: ConfirmDialogOptions): Promise<boolean> {
    if (this.resolver) {
      this.resolver(false);
    }
    this.stateSignal.set({
      title: options.title,
      message: options.message,
      confirmLabel: options.confirmLabel ?? 'Confirmer',
      cancelLabel: options.cancelLabel ?? 'Annuler',
      variant: options.variant ?? 'primary'
    });
    return new Promise<boolean>((resolve) => {
      this.resolver = resolve;
    });
  }

  accept(): void {
    this.close(true);
  }

  cancel(): void {
    this.close(false);
  }

  private close(result: boolean): void {
    const resolve = this.resolver;
    this.resolver = null;
    this.stateSignal.set(null);
    if (resolve) {
      resolve(result);
    }
  }
}
