import { expect, test } from '@playwright/test';
import { expectNoA11yViolations, expectNoHorizontalOverflow, seedTheme } from './fixtures/a11y';
import { installApiMock } from './fixtures/api-mock';

test.describe('Rotas públicas e autenticação', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`renderiza landing acessível e sem overflow no tema ${theme}`, async ({ page }) => {
      await seedTheme(page, theme);
      await installApiMock(page, { authenticated: false });

      await page.goto('/');

      await expect(page.getByRole('heading', { level: 1, name: /Dinheiro é/i })).toBeVisible();
      await expect(page.getByRole('banner')).toMatchAriaSnapshot(`
        - banner:
          - link "À Tona, página inicial"
          - link "Entrar"
          - link /Criar conta/
      `);

      await expectNoHorizontalOverflow(page);
      await expectNoA11yViolations(page, `landing (${theme})`);
    });
  }

  test('valida login por teclado, permite mostrar senha e autentica até /inicio', async ({
    page,
  }) => {
    await installApiMock(page, { authenticated: false });
    await page.goto('/login');

    const submitButton = page.getByRole('button', { name: 'Entrar' });
    await submitButton.focus();
    await page.keyboard.press('Enter');

    await expect(page.getByText('Informe seu e-mail.')).toBeVisible();
    await expect(page.getByText('Informe sua senha.')).toBeVisible();
    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'login com erros de validação');

    const passwordInput = page.getByLabel('Senha', { exact: true });
    await passwordInput.fill('MinhaSenha123');
    const togglePassword = page.getByRole('button', { name: /mostrar senha|ocultar senha/i });
    await togglePassword.click();
    await expect(togglePassword).toHaveAttribute('aria-pressed', 'true');
    await expect(passwordInput).toHaveAttribute('type', 'text');

    await page.getByLabel('E-mail').fill('lucas@atona.app');
    await submitButton.click();

    await expect(page).toHaveURL(/\/inicio$/);
    await expect(page.getByRole('heading', { level: 1, name: /Olá, Lucas/i })).toBeVisible();
  });

  test('valida cadastro acessível e sem violações de contraste em erros', async ({ page }) => {
    await installApiMock(page, { authenticated: false });
    await page.goto('/cadastro');

    const submitButton = page.getByRole('button', { name: 'Criar conta' });
    await submitButton.focus();
    await page.keyboard.press('Enter');

    await expect(page.getByText(/pelo menos 2 caracteres/i)).toBeVisible();
    await expect(page.getByText('Informe seu e-mail.')).toBeVisible();
    await expect(page.getByText('Crie uma senha.')).toBeVisible();
    await expect(page.getByText('Confirme sua senha.')).toBeVisible();

    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'cadastro com erros de validação');
  });
});
