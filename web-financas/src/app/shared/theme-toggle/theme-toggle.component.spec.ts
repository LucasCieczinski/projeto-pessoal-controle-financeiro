import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { THEME_STORAGE_KEY, ThemeService } from '../../core/theme/theme.service';
import { ThemeToggleComponent } from './theme-toggle.component';

@Component({
  imports: [ThemeToggleComponent],
  template: `<app-theme-toggle [variant]="variant" [compact]="compact" />`,
})
class HostComponent {
  variant: 'surface' | 'rail' = 'surface';
  compact = false;
}

describe('ThemeToggleComponent', () => {
  beforeEach(async () => {
    TestBed.resetTestingModule();
    localStorage.clear();
    delete document.documentElement.dataset['theme'];

    await TestBed.configureTestingModule({
      imports: [HostComponent],
    }).compileComponents();
  });

  afterEach(() => {
    localStorage.clear();
    delete document.documentElement.dataset['theme'];
  });

  it('renderiza estado inicial acessível e alterna o tema ao clicar', () => {
    const fixture = TestBed.createComponent(HostComponent);
    fixture.detectChanges();

    const button = (fixture.nativeElement as HTMLElement).querySelector(
      'button',
    ) as HTMLButtonElement;
    expect(button.getAttribute('aria-pressed')).toBe('false');
    expect(button.getAttribute('aria-label')).toBe('Ativar tema escuro');
    expect(button.textContent).toContain('Tema escuro');

    button.click();
    fixture.detectChanges();

    expect(button.getAttribute('aria-pressed')).toBe('true');
    expect(button.getAttribute('aria-label')).toBe('Ativar tema claro');
    expect(button.textContent).toContain('Tema claro');
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
  });

  it('suporta variante rail e modo compacto sem texto visível', () => {
    const themeService = TestBed.inject(ThemeService);
    themeService.setTheme('dark');

    const fixture = TestBed.createComponent(HostComponent);
    fixture.componentInstance.variant = 'rail';
    fixture.componentInstance.compact = true;
    fixture.detectChanges();

    const button = (fixture.nativeElement as HTMLElement).querySelector(
      'button',
    ) as HTMLButtonElement;
    expect(button.classList.contains('theme-toggle--rail')).toBe(true);
    expect(button.classList.contains('theme-toggle--compact')).toBe(true);
    expect(button.querySelector('.theme-toggle__label')).toBeNull();
    expect(button.getAttribute('aria-pressed')).toBe('true');
    expect(button.getAttribute('aria-label')).toBe('Ativar tema claro');
  });
});
