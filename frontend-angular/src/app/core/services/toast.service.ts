import { Injectable, signal } from '@angular/core';

export type ToastType = 'success' | 'error' | 'info' | 'warning';

export interface ToastMessage {
  id: number;
  type: ToastType;
  title?: string;
  message: string;
  durationMs: number;
}

@Injectable({
  providedIn: 'root'
})
export class ToastService {
  private nextId = 1;
  private readonly timers = new Map<number, ReturnType<typeof setTimeout>>();

  private readonly toastsSignal = signal<ToastMessage[]>([]);
  readonly toasts = this.toastsSignal.asReadonly();

  show(type: ToastType, message: string, title?: string, durationMs = 4500): number {
    const id = this.nextId++;
    const toast: ToastMessage = { id, type, title, message, durationMs };
    this.toastsSignal.update((list) => [...list.slice(-4), toast]);

    if (durationMs > 0) {
      const timer = setTimeout(() => this.dismiss(id), durationMs);
      this.timers.set(id, timer);
    }
    return id;
  }

  success(message: string, title = 'Succès'): number {
    return this.show('success', message, title, 4000);
  }

  error(message: string, title = 'Erreur'): number {
    return this.show('error', message, title, 6000);
  }

  info(message: string, title = 'Information'): number {
    return this.show('info', message, title, 4000);
  }

  warning(message: string, title = 'Attention'): number {
    return this.show('warning', message, title, 5000);
  }

  dismiss(id: number): void {
    const timer = this.timers.get(id);
    if (timer) {
      clearTimeout(timer);
      this.timers.delete(id);
    }
    this.toastsSignal.update((list) => list.filter((t) => t.id !== id));
  }
}
