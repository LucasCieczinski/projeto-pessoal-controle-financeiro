import { DOCUMENT } from '@angular/common';
import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';

export type ThemeMode = 'light' | 'dark';

export const THEME_STORAGE_KEY = 'atona.theme';

const LIGHT_THEME_COLOR = '#f8f4ec';
const DARK_THEME_COLOR = '#1b1823';

/**
 * Gerencia a preferência visual de tema (Light / Dark) da aplicação,
 * sincronizando `data-theme`, `<meta name="theme-color">` e `localStorage`.
 */
@Injectable({
  providedIn: 'root',
})
export class ThemeService {
  private readonly document = inject(DOCUMENT);
  private readonly destroyRef = inject(DestroyRef);
  private readonly mode = signal<ThemeMode>(this.resolveInitialTheme());

  readonly theme = this.mode.asReadonly();
  readonly isDark = computed(() => this.mode() === 'dark');

  constructor() {
    this.applyTheme(this.mode());

    const win = this.document.defaultView;
    const mediaQuery =
      win && typeof win.matchMedia === 'function'
        ? win.matchMedia('(prefers-color-scheme: dark)')
        : null;

    if (mediaQuery && typeof mediaQuery.addEventListener === 'function') {
      const handleChange = (event: MediaQueryListEvent): void => {
        if (this.readStoredTheme() !== null) {
          return;
        }
        const next: ThemeMode = event.matches ? 'dark' : 'light';
        this.mode.set(next);
        this.applyTheme(next);
      };

      mediaQuery.addEventListener('change', handleChange);
      this.destroyRef.onDestroy(() => {
        mediaQuery.removeEventListener('change', handleChange);
      });
    }
  }

  setTheme(next: ThemeMode): void {
    this.mode.set(next);
    this.persistTheme(next);
    this.applyTheme(next);
  }

  toggle(): void {
    this.setTheme(this.isDark() ? 'light' : 'dark');
  }

  private resolveInitialTheme(): ThemeMode {
    const stored = this.readStoredTheme();
    if (stored !== null) {
      return stored;
    }

    const attr = this.document.documentElement.dataset['theme'];
    if (attr === 'light' || attr === 'dark') {
      return attr;
    }

    const win = this.document.defaultView;
    if (
      win &&
      typeof win.matchMedia === 'function' &&
      win.matchMedia('(prefers-color-scheme: dark)').matches
    ) {
      return 'dark';
    }

    return 'light';
  }

  private readStoredTheme(): ThemeMode | null {
    try {
      const stored = this.document.defaultView?.localStorage?.getItem(THEME_STORAGE_KEY);
      return stored === 'light' || stored === 'dark' ? stored : null;
    } catch {
      return null;
    }
  }

  private persistTheme(mode: ThemeMode): void {
    try {
      this.document.defaultView?.localStorage?.setItem(THEME_STORAGE_KEY, mode);
    } catch {
      // Storage indisponível (modo privado restrito ou SSR): mantém estado em memória.
    }
  }

  private applyTheme(mode: ThemeMode): void {
    this.document.documentElement.dataset['theme'] = mode;
    const themeColorMeta = this.document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
    if (themeColorMeta) {
      themeColorMeta.content = mode === 'dark' ? DARK_THEME_COLOR : LIGHT_THEME_COLOR;
    }
  }
}
