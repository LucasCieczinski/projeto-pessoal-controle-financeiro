import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { PrivateHeaderComponent } from './private-header.component';

@Component({ template: '' })
class DummyRouteComponent {}

describe('PrivateHeaderComponent', () => {
  async function createFixture() {
    await TestBed.configureTestingModule({
      imports: [PrivateHeaderComponent],
      providers: [
        provideRouter([
          { path: 'dividas', component: DummyRouteComponent },
          { path: 'cartoes', component: DummyRouteComponent },
          { path: 'metas', component: DummyRouteComponent },
          { path: 'desejos', component: DummyRouteComponent },
          { path: 'simulador', component: DummyRouteComponent },
        ]),
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(PrivateHeaderComponent);
    fixture.detectChanges();
    return fixture;
  }

  it('inicia recolhido e alterna a navegação pelo botão acessível', async () => {
    const fixture = await createFixture();
    const header = fixture.nativeElement.querySelector('header') as HTMLElement;
    const button = fixture.nativeElement.querySelector('.menu-toggle') as HTMLButtonElement;
    expect(header.classList.contains('sidebar--expanded')).toBe(false);
    expect(button.getAttribute('aria-expanded')).toBe('false');
    expect(document.body.classList.contains('sidebar-expanded')).toBe(false);
    button.click();
    fixture.detectChanges();
    expect(header.classList.contains('sidebar--expanded')).toBe(true);
    expect(button.getAttribute('aria-expanded')).toBe('true');
    // O deslocamento do conteúdo das páginas é dirigido por esta classe do body.
    expect(document.body.classList.contains('sidebar-expanded')).toBe(true);
  });

  it('descreve a ação do botão de recolher/expandir e expõe tooltips nos ícones', async () => {
    const fixture = await createFixture();
    const page = fixture.nativeElement as HTMLElement;
    const button = page.querySelector('.menu-toggle') as HTMLButtonElement;
    expect(button.getAttribute('aria-label')).toBe('Expandir navegação');
    expect(button.getAttribute('title')).toBe('Expandir navegação');

    const navLinks = Array.from(page.querySelectorAll<HTMLAnchorElement>('.private-nav a'));
    expect(navLinks.map((link) => link.getAttribute('title'))).toEqual([
      'Resumo',
      'Movimentações',
      'Planejamento',
      'Dívidas',
      'Cartões',
      'Metas',
      'Desejos',
      'Simulador',
    ]);
    expect(page.querySelector('.quick-action')?.getAttribute('title')).toBe('Nova movimentação');
    expect(page.querySelector('.account-area .logout')?.getAttribute('title')).toBe(
      'Sair da conta',
    );

    button.click();
    fixture.detectChanges();
    expect(button.getAttribute('aria-label')).toBe('Recolher navegação');
    expect(button.getAttribute('title')).toBe('Recolher navegação');
  });

  it('expõe os 8 destinos principais na navegação desktop e atalho rápido', async () => {
    const fixture = await createFixture();
    const page = fixture.nativeElement as HTMLElement;

    const navLinks = Array.from(page.querySelectorAll<HTMLAnchorElement>('.private-nav a'));
    expect(navLinks.map((link) => link.getAttribute('href'))).toEqual([
      '/inicio',
      '/movimentacoes',
      '/planejamento',
      '/dividas',
      '/cartoes',
      '/metas',
      '/desejos',
      '/simulador',
    ]);
    expect(navLinks[4].textContent).toContain('Cartões');
    expect(navLinks[5].textContent).toContain('Metas');
    expect(navLinks[6].textContent).toContain('Desejos');
    expect(navLinks[7].textContent).toContain('Simulador');

    const quickAction = page.querySelector<HTMLAnchorElement>('.quick-action');
    expect(quickAction?.getAttribute('href')).toBe('/movimentacoes?novo=1');
    expect(quickAction?.textContent).toContain('Nova movimentação');
  });

  it('oferece barra inferior enxuta com 5 posições e ação central de adicionar', async () => {
    const fixture = await createFixture();
    const bottomNav = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>(
      '.bottom-nav',
    );
    expect(bottomNav?.getAttribute('aria-label')).toBe('Navegação rápida');

    const links = Array.from(bottomNav?.querySelectorAll('a') ?? []);
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/inicio',
      '/movimentacoes',
      '/movimentacoes?novo=1',
      '/planejamento',
    ]);
    expect(bottomNav?.querySelectorAll('a, button')).toHaveLength(5);

    const add = bottomNav?.querySelector<HTMLAnchorElement>('.bottom-nav__add');
    expect(add?.getAttribute('aria-label')).toBe('Nova movimentação');
  });

  it('abre o bottom-sheet Mais, fecha com Escape/backdrop, exibe Dívidas e Cartões e emite logout', async () => {
    const fixture = await createFixture();
    fixture.componentRef.setInput('userName', 'Maria Clara');
    fixture.detectChanges();

    const page = fixture.nativeElement as HTMLElement;
    const avatar = page.querySelector<HTMLButtonElement>('.mobile-avatar')!;
    expect(avatar.textContent?.trim()).toBe('M');
    expect(page.querySelector('.account-mark')?.textContent?.trim()).toBe('M');
    expect(page.querySelector('.account-area strong')?.textContent?.trim()).toBe('Maria Clara');

    let logoutCount = 0;
    fixture.componentInstance.logoutRequested.subscribe(() => logoutCount++);

    avatar.click();
    fixture.detectChanges();
    const sheet = page.querySelector<HTMLElement>('.mobile-account');
    expect(sheet).toBeTruthy();
    expect(sheet?.getAttribute('role')).toBe('dialog');
    expect(sheet?.getAttribute('aria-modal')).toBe('true');

    const debtShortcut = sheet!.querySelector<HTMLAnchorElement>('a[href="/dividas"]');
    const cardsShortcut = sheet!.querySelector<HTMLAnchorElement>('a[href="/cartoes"]');
    const goalsShortcut = sheet!.querySelector<HTMLAnchorElement>('a[href="/metas"]');
    const wishlistShortcut = sheet!.querySelector<HTMLAnchorElement>('a[href="/desejos"]');
    const simulatorShortcut = sheet!.querySelector<HTMLAnchorElement>('a[href="/simulador"]');
    expect(debtShortcut).toBeTruthy();
    expect(cardsShortcut).toBeTruthy();
    expect(goalsShortcut).toBeTruthy();
    expect(wishlistShortcut).toBeTruthy();
    expect(simulatorShortcut).toBeTruthy();

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();
    expect(page.querySelector('.mobile-account')).toBeNull();

    const moreButton = page.querySelector<HTMLButtonElement>('.bottom-nav__more')!;
    moreButton.click();
    fixture.detectChanges();
    expect(page.querySelector('.mobile-account')).toBeTruthy();

    page.querySelector<HTMLElement>('.mobile-sheet-backdrop')!.click();
    fixture.detectChanges();
    expect(page.querySelector('.mobile-account')).toBeNull();

    moreButton.click();
    fixture.detectChanges();
    page.querySelector<HTMLAnchorElement>('.mobile-account a[href="/cartoes"]')!.click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(TestBed.inject(Router).url).toBe('/cartoes');
    expect(page.querySelector('.mobile-account')).toBeNull();

    moreButton.click();
    fixture.detectChanges();
    page.querySelector<HTMLButtonElement>('.mobile-account .logout')!.click();
    fixture.detectChanges();
    expect(logoutCount).toBe(1);
    expect(page.querySelector('.mobile-account')).toBeNull();
  });

  it('exibe o mês ativo no cabeçalho compacto quando informado', async () => {
    const fixture = await createFixture();
    expect((fixture.nativeElement as HTMLElement).querySelector('.header-context')).toBeNull();
    fixture.componentRef.setInput('context', 'Outubro de 2026');
    fixture.detectChanges();
    expect(
      (fixture.nativeElement as HTMLElement).querySelector('.header-context')?.textContent,
    ).toContain('Outubro de 2026');
  });
});
