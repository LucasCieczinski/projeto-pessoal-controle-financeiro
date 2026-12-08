import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DOCUMENT,
  ElementRef,
  inject,
  input,
  OnDestroy,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { ThemeToggleComponent } from '../theme-toggle/theme-toggle.component';
import { SidebarStateService } from './sidebar-state.service';

/**
 * Navegação principal da área autenticada.
 *
 * - Desktop (>= 901px): sidebar fixa colapsável com marca, links com dica visual,
 *   atalho rápido de "Nova movimentação", alternador de tema e logout acessível.
 * - Mobile (<= 620px): cabeçalho compacto (marca + contexto + tema + avatar),
 *   barra inferior de 5 posições e bottom-sheet acessível "Mais".
 */
@Component({
  selector: 'app-private-header',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, RouterLinkActive, ThemeToggleComponent],
  templateUrl: './private-header.component.html',
  styleUrl: './private-header.component.scss',
  host: {
    '(document:keydown.escape)': 'onEscape()',
  },
})
export class PrivateHeaderComponent implements OnDestroy {
  /** Contexto exibido no cabeçalho compacto do mobile (ex.: mês ativo). */
  readonly context = input('');
  readonly userName = input('');
  readonly logoutRequested = output<void>();
  readonly sidebar = inject(SidebarStateService);

  /** Controla o bottom-sheet / menu de ações da conta no mobile. */
  readonly accountMenuOpen = signal(false);

  private readonly mobileAvatarButton =
    viewChild<ElementRef<HTMLButtonElement>>('mobileAvatarButton');
  private readonly bottomMoreButton = viewChild<ElementRef<HTMLButtonElement>>('bottomMoreButton');
  private lastOpener: HTMLButtonElement | null = null;

  private readonly document = inject(DOCUMENT);

  readonly displayName = computed(() => this.userName().trim() || 'Sua conta');
  readonly userInitial = computed(() => {
    const clean = this.userName().trim();
    return clean ? clean.charAt(0).toUpperCase() : 'A';
  });

  constructor() {
    // Reserva espaço no rodapé da página para a bottom navigation (CSS no body).
    this.document.body.classList.add('has-bottom-nav');
  }

  toggleAccountMenu(source: 'avatar' | 'more'): void {
    if (this.accountMenuOpen()) {
      this.closeAccountMenu(true);
      return;
    }

    this.lastOpener =
      source === 'avatar'
        ? (this.mobileAvatarButton()?.nativeElement ?? null)
        : (this.bottomMoreButton()?.nativeElement ?? null);
    this.accountMenuOpen.set(true);
  }

  closeAccountMenu(restoreFocus = false): void {
    if (!this.accountMenuOpen()) return;
    this.accountMenuOpen.set(false);
    if (restoreFocus && this.lastOpener) {
      queueMicrotask(() => {
        this.lastOpener?.focus();
        this.lastOpener = null;
      });
    } else if (!restoreFocus) {
      this.lastOpener = null;
    }
  }

  onEscape(): void {
    if (this.accountMenuOpen()) {
      this.closeAccountMenu(true);
    }
  }

  requestLogout(): void {
    this.closeAccountMenu(false);
    this.logoutRequested.emit();
  }

  ngOnDestroy(): void {
    this.document.body.classList.remove('has-bottom-nav');
  }
}
