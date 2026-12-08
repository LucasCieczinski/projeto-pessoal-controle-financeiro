import { Injectable, signal } from '@angular/core';

export type ToastTone = 'info' | 'warning' | 'error';

export interface ToastMessage {
  id: number;
  message: string;
  tone: ToastTone;
}

interface ToastTimer {
  timerId?: ReturnType<typeof setTimeout>;
  remainingMs: number;
  startedAt: number;
  paused: boolean;
}

const TOAST_DURATION_MS = 6000;
const MAX_VISIBLE_TOASTS = 3;

/**
 * Serviço centralizado de feedback de erros e avisos da aplicação.
 *
 * Mantém no máximo 3 toasts ativos e permite pausar/retomar a expiração
 * automática durante interação por mouse ou teclado.
 */
@Injectable({ providedIn: 'root' })
export class ErrorNotificationService {
  private readonly state = signal<ToastMessage[]>([]);
  private readonly timers = new Map<number, ToastTimer>();
  private nextId = 1;

  /** Lista de toasts visíveis (no máximo {@link MAX_VISIBLE_TOASTS}). */
  readonly toasts = this.state.asReadonly();

  show(message: string, tone: ToastTone = 'error'): void {
    const toast: ToastMessage = { id: this.nextId++, message, tone };
    const nextList = [...this.state(), toast];
    const dropped =
      nextList.length > MAX_VISIBLE_TOASTS ? nextList.slice(0, -MAX_VISIBLE_TOASTS) : [];
    for (const item of dropped) {
      this.clearTimer(item.id);
    }

    this.state.set(nextList.slice(-MAX_VISIBLE_TOASTS));
    this.startTimer(toast.id, TOAST_DURATION_MS);
  }

  pause(id: number): void {
    const entry = this.timers.get(id);
    if (!entry || entry.paused) return;
    if (entry.timerId !== undefined) {
      clearTimeout(entry.timerId);
    }
    const elapsed = Date.now() - entry.startedAt;
    entry.remainingMs = Math.max(0, entry.remainingMs - elapsed);
    entry.timerId = undefined;
    entry.paused = true;
  }

  resume(id: number): void {
    const entry = this.timers.get(id);
    if (!entry || !entry.paused) return;
    if (entry.remainingMs <= 0) {
      this.dismiss(id);
      return;
    }
    this.startTimer(id, entry.remainingMs);
  }

  dismiss(id: number): void {
    this.clearTimer(id);
    this.state.update((current) => current.filter((toast) => toast.id !== id));
  }

  private startTimer(id: number, durationMs: number): void {
    this.clearTimer(id);
    const timerId = setTimeout(() => this.dismiss(id), durationMs);
    this.timers.set(id, {
      timerId,
      remainingMs: durationMs,
      startedAt: Date.now(),
      paused: false,
    });
  }

  private clearTimer(id: number): void {
    const entry = this.timers.get(id);
    if (!entry) return;
    if (entry.timerId !== undefined) {
      clearTimeout(entry.timerId);
    }
    this.timers.delete(id);
  }
}
