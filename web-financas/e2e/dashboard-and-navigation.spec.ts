import { expect, test } from '@playwright/test';
import { expectNoA11yViolations, expectNoHorizontalOverflow, seedTheme } from './fixtures/a11y';
import { installApiMock } from './fixtures/api-mock';

test.describe('Dashboard (/inicio) e navegação responsiva', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`exibe Visão Geral 360° limpa e acessível no tema ${theme}`, async ({ page }) => {
      await seedTheme(page, theme);
      await installApiMock(page);

      await page.goto('/inicio');

      await expect(page.getByRole('heading', { level: 1, name: /Olá, Lucas/i })).toBeVisible();
      await expect(page.getByRole('heading', { name: 'Disponível no seu controle' })).toBeVisible();
      await expect(page.getByRole('heading', { name: 'Evolução mensal' })).toBeVisible();
      await expect(page.getByRole('heading', { name: 'Planejamento fixo mensal' })).toBeVisible();
      await expect(page.getByRole('heading', { name: 'Dívidas e cartões' })).toBeVisible();

      await expectNoHorizontalOverflow(page);
      await expectNoA11yViolations(page, `inicio (${theme})`);
    });
  }

  test('alterna tema Light/Dark via controle acessível mantendo WCAG AA', async ({ page }) => {
    await seedTheme(page, 'light');
    await installApiMock(page);

    await page.goto('/inicio');
    await expect(page.locator('html')).not.toHaveAttribute('data-theme', 'dark');

    const visibleToggle = page.locator('app-theme-toggle button:visible').first();
    await visibleToggle.click();

    await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
    await expectNoA11yViolations(page, 'inicio após alternar para dark');
  });

  test('cobre estados determinísticos de loading skeleton, empty e error com recuperação', async ({
    page,
  }) => {
    const mock = await installApiMock(page, { holdSummary: true });
    await page.goto('/inicio');

    const loadingStatus = page
      .getByRole('region', { name: 'Resumo financeiro por mês' })
      .getByRole('status');
    await expect(loadingStatus).toContainText('Organizando seu resumo...');
    mock.releaseSummary();

    await expect(page.getByRole('heading', { name: 'Disponível no seu controle' })).toBeVisible();

    await installApiMock(page, { emptySummary: true });
    await page.goto('/inicio');
    await expect(
      page.getByRole('heading', { name: /O primeiro registro muda a perspectiva/i }),
    ).toBeVisible();
    await expectNoA11yViolations(page, 'inicio empty state');

    await installApiMock(page, { failSummaryCount: 1 });
    await page.goto('/inicio');
    await expect(page.getByRole('heading', { name: 'Seu resumo não carregou' })).toBeVisible();
    await page.getByRole('button', { name: 'Tentar novamente' }).click();
    await expect(page.getByRole('heading', { name: 'Disponível no seu controle' })).toBeVisible();
  });

  test('expande sidebar desktop e preserva ARIA snapshot de navegação', async ({
    page,
    viewport,
  }) => {
    test.skip(!viewport || viewport.width < 901, 'Teste específico de sidebar desktop');
    await installApiMock(page);

    await page.goto('/inicio');

    const nav = page.getByRole('navigation', { name: 'Área pessoal' });
    await expect(nav).toMatchAriaSnapshot(`
      - navigation "Área pessoal":
        - link "Resumo"
        - link "Movimentações"
        - link "Planejamento"
        - link "Dívidas"
        - link "Cartões"
        - link "Metas"
        - link "Desejos"
        - link "Simulador"
    `);

    const expandButton = page.getByRole('button', { name: 'Expandir navegação' });
    await expandButton.click();
    await expect(page.getByRole('button', { name: 'Recolher navegação' })).toHaveAttribute(
      'aria-expanded',
      'true',
    );
    await expectNoHorizontalOverflow(page);
  });

  test('abre menu Mais no mobile, valida a11y, fecha com Escape e navega para /dividas', async ({
    page,
    viewport,
  }) => {
    test.skip(!viewport || viewport.width > 620, 'Teste específico de navegação mobile');
    await installApiMock(page);

    await page.goto('/inicio');
    await expect(page.getByRole('heading', { level: 1, name: /Olá, Lucas/i })).toBeVisible();

    const moreButton = page.getByRole('button', { name: 'Mais' });
    await moreButton.click();

    const sheet = page.getByRole('dialog', { name: 'Mais opções e conta' });
    await expect(sheet).toBeVisible();
    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'mobile bottom-sheet Mais');

    await page.keyboard.press('Escape');
    await expect(sheet).toBeHidden();
    await expect(moreButton).toBeFocused();

    await moreButton.click();
    await sheet.getByRole('link', { name: 'Dívidas e parcelamentos' }).click();
    await expect(page).toHaveURL(/\/dividas$/);
  });
});
