import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { ThemeService } from '../../core/theme/theme.service';

@Component({
  selector: 'app-theme-toggle',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button
      type="button"
      class="theme-toggle"
      [class.theme-toggle--rail]="variant() === 'rail'"
      [class.theme-toggle--compact]="compact()"
      [attr.aria-pressed]="themeService.isDark()"
      [attr.aria-label]="ariaLabel()"
      [attr.title]="ariaLabel()"
      (click)="themeService.toggle()"
    >
      @if (themeService.isDark()) {
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <circle cx="12" cy="12" r="4" />
          <path
            d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"
          />
        </svg>
      } @else {
        <svg viewBox="0 0 24 24" aria-hidden="true">
          <path d="M21 12.79A9 9 0 1 1 11.21 3a7 7 0 0 0 9.79 9.79Z" />
        </svg>
      }
      @if (!compact()) {
        <span class="theme-toggle__label">{{ visibleLabel() }}</span>
      }
    </button>
  `,
  styles: `
    :host {
      display: inline-flex;
    }

    .theme-toggle {
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 8px;
      min-width: 40px;
      min-height: 40px;
      padding: 0 12px;
      border: 1px solid var(--border);
      border-radius: var(--radius-sm, 6px);
      color: var(--fg);
      background: var(--surface);
      font-family: var(--font-sans);
      font-size: 12px;
      font-weight: 600;
      line-height: 1;
      cursor: pointer;
      transition:
        background var(--dur-fast, 120ms) var(--ease-out, ease),
        color var(--dur-fast, 120ms) var(--ease-out, ease),
        border-color var(--dur-fast, 120ms) var(--ease-out, ease);
    }

    .theme-toggle--compact {
      width: 40px;
      padding: 0;
    }

    .theme-toggle:hover {
      background: var(--surface-muted);
      border-color: var(--border-strong);
    }

    .theme-toggle--rail {
      width: 100%;
      color: var(--rail-fg-muted);
      background: transparent;
      border-color: var(--rail-border);
    }

    .theme-toggle--rail.theme-toggle--compact {
      width: 40px;
    }

    .theme-toggle--rail:hover {
      color: var(--rail-fg);
      background: var(--rail-hover);
      border-color: var(--rail-fg-muted);
    }

    .theme-toggle:focus-visible {
      outline: 2px solid var(--focus-ring);
      outline-offset: 2px;
    }

    svg {
      width: 18px;
      height: 18px;
      flex: none;
      fill: none;
      stroke: currentColor;
      stroke-width: 1.8;
      stroke-linecap: round;
      stroke-linejoin: round;
    }

    .theme-toggle__label {
      white-space: nowrap;
    }

    @media (max-width: 620px) {
      .theme-toggle {
        min-width: 44px;
        min-height: 44px;
      }

      .theme-toggle--compact {
        width: 44px;
      }
    }
  `,
})
export class ThemeToggleComponent {
  readonly themeService = inject(ThemeService);
  readonly variant = input<'surface' | 'rail'>('surface');
  readonly compact = input<boolean>(false);

  readonly ariaLabel = computed(() =>
    this.themeService.isDark() ? 'Ativar tema claro' : 'Ativar tema escuro',
  );

  readonly visibleLabel = computed(() =>
    this.themeService.isDark() ? 'Tema claro' : 'Tema escuro',
  );
}
