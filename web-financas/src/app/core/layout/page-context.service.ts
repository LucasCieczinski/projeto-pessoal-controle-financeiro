import { Injectable, signal } from '@angular/core';

/**
 * Compartilha o contexto curto exibido no cabeçalho compacto mobile (ex.: mês ativo)
 * entre a rota autenticada ativa e o `PrivateLayoutComponent`.
 */
@Injectable({ providedIn: 'root' })
export class PageContextService {
  private readonly state = signal('');

  readonly context = this.state.asReadonly();

  set(value: string): void {
    this.state.set(value);
  }

  clear(): void {
    this.state.set('');
  }
}
