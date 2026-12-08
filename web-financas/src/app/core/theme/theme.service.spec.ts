import { DOCUMENT } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { THEME_STORAGE_KEY, ThemeService } from './theme.service';

describe('ThemeService', () => {
  let doc: Document;
  let originalMatchMedia: typeof window.matchMedia | undefined;

  beforeEach(() => {
    TestBed.resetTestingModule();
    doc = document;
    delete doc.documentElement.dataset['theme'];
    localStorage.clear();
    doc.querySelectorAll('meta[name="theme-color"]').forEach((node) => node.remove());

    const meta = doc.createElement('meta');
    meta.name = 'theme-color';
    meta.content = '#f8f4ec';
    doc.head.appendChild(meta);

    originalMatchMedia = window.matchMedia;
    window.matchMedia = vi.fn().mockImplementation((query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      addListener: vi.fn(),
      removeListener: vi.fn(),
      dispatchEvent: vi.fn(),
    }));
  });

  afterEach(() => {
    if (originalMatchMedia) {
      window.matchMedia = originalMatchMedia;
    }
    delete doc.documentElement.dataset['theme'];
    localStorage.clear();
  });

  it('inicia no tema claro por padrão e aplica no documento', () => {
    const service = TestBed.inject(ThemeService);

    expect(service.theme()).toBe('light');
    expect(service.isDark()).toBe(false);
    expect(doc.documentElement.dataset['theme']).toBe('light');
    expect(doc.querySelector<HTMLMetaElement>('meta[name="theme-color"]')?.content).toBe('#f8f4ec');
  });

  it('usa prefers-color-scheme: dark quando não há preferência salva', () => {
    window.matchMedia = vi.fn().mockImplementation((query: string) => ({
      matches: query === '(prefers-color-scheme: dark)',
      media: query,
      onchange: null,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      addListener: vi.fn(),
      removeListener: vi.fn(),
      dispatchEvent: vi.fn(),
    }));

    const service = TestBed.inject(ThemeService);

    expect(service.theme()).toBe('dark');
    expect(service.isDark()).toBe(true);
    expect(doc.documentElement.dataset['theme']).toBe('dark');
  });

  it('prioriza o valor persistido em localStorage sobre prefers-color-scheme', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'dark');

    const service = TestBed.inject(ThemeService);

    expect(service.theme()).toBe('dark');
    expect(service.isDark()).toBe(true);
    expect(doc.documentElement.dataset['theme']).toBe('dark');
  });

  it('alterna tema com toggle(), persiste no localStorage e atualiza theme-color', () => {
    const service = TestBed.inject(ThemeService);

    service.toggle();
    expect(service.theme()).toBe('dark');
    expect(service.isDark()).toBe(true);
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
    expect(doc.documentElement.dataset['theme']).toBe('dark');
    expect(doc.querySelector<HTMLMetaElement>('meta[name="theme-color"]')?.content).toBe('#1b1823');

    service.toggle();
    expect(service.theme()).toBe('light');
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
    expect(doc.documentElement.dataset['theme']).toBe('light');
    expect(doc.querySelector<HTMLMetaElement>('meta[name="theme-color"]')?.content).toBe('#f8f4ec');
  });

  it('atualiza quando o sistema muda de esquema e não há preferência salva', () => {
    let changeHandler: ((event: MediaQueryListEvent) => void) | undefined;
    window.matchMedia = vi.fn().mockImplementation((query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addEventListener: (_event: string, listener: (e: MediaQueryListEvent) => void) => {
        changeHandler = listener;
      },
      removeEventListener: vi.fn(),
      addListener: vi.fn(),
      removeListener: vi.fn(),
      dispatchEvent: vi.fn(),
    }));

    const injectedDoc = TestBed.inject(DOCUMENT);
    const service = TestBed.inject(ThemeService);
    expect(service.theme()).toBe('light');

    changeHandler?.({ matches: true } as MediaQueryListEvent);
    expect(service.theme()).toBe('dark');
    expect(injectedDoc.documentElement.dataset['theme']).toBe('dark');

    service.setTheme('light');
    changeHandler?.({ matches: true } as MediaQueryListEvent);
    expect(service.theme()).toBe('light');
  });
});
