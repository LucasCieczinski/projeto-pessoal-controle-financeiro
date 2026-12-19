import { expect, test } from '@playwright/test';
import { expectNoA11yViolations, expectNoHorizontalOverflow } from './fixtures/a11y';
import { installApiMock } from './fixtures/api-mock';

test.describe('Jornadas financeiras completas (CRUD, filtros, drawer e a11y)', () => {
  test('Movimentações: busca, filtro de categoria, drawer por Escape e criação', async ({
    page,
  }) => {
    await installApiMock(page);
    await page.goto('/movimentacoes');

    await expect(page.getByRole('heading', { level: 1, name: /Movimentações/i })).toBeVisible();
    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'movimentacoes inicial');

    await page.getByLabel('Buscar movimentações').fill('Aluguel');
    await expect(page.getByText('Exibindo 1 de 3 registros no período')).toBeVisible();

    await page.getByRole('button', { name: 'Limpar filtros' }).click();
    await expect(page.getByText('Exibindo 3 de 3 registros no período')).toBeVisible();

    await page.getByLabel('Filtrar por categoria').selectOption('Alimentação');
    await expect(page.getByText('Supermercado do mês')).toBeVisible();
    await page.getByRole('button', { name: 'Limpar filtros' }).click();

    await page.getByRole('button', { name: /Nova movimentação/i }).click();
    const drawer = page.getByRole('dialog', { name: 'Nova movimentação' });
    await expect(drawer).toBeVisible();
    await expectNoA11yViolations(page, 'movimentacoes drawer aberto');

    await page.keyboard.press('Escape');
    await expect(drawer).toBeHidden();

    await page.getByRole('button', { name: /Nova movimentação/i }).click();
    await expect(drawer).toBeVisible();
    await drawer.getByLabel('Descrição').fill('Padaria do bairro');
    await drawer.getByLabel('Valor').fill('45,00');
    await drawer.getByLabel('Categoria').fill('Alimentação');
    await drawer.getByRole('button', { name: 'Salvar movimentação' }).click();

    await expect(drawer).toBeHidden();
    await expect(page.getByRole('heading', { name: 'Padaria do bairro' })).toBeVisible();
    await expectNoHorizontalOverflow(page);
  });

  test('Planejamento fixo: switches acessíveis e drawer de nova fonte de renda', async ({
    page,
  }) => {
    await installApiMock(page);
    await page.goto('/planejamento');

    await expect(page.getByRole('heading', { level: 1, name: /Planejamento fixo/i })).toBeVisible();
    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'planejamento inicial');

    const toggleAluguel = page.getByRole('switch', { name: 'Desativar Aluguel' });
    await expect(toggleAluguel).toHaveAttribute('aria-checked', 'true');
    await toggleAluguel.click();

    await expect(page.getByRole('switch', { name: 'Ativar Aluguel' })).toHaveAttribute(
      'aria-checked',
      'false',
    );

    await page.getByRole('button', { name: /Nova fonte de renda/i }).click();
    const drawer = page.getByRole('dialog', { name: 'Nova fonte de renda' });
    await expect(drawer).toBeVisible();
    await expectNoA11yViolations(page, 'planejamento drawer aberto');

    await page.keyboard.press('Escape');
    await expect(drawer).toBeHidden();
  });

  test('Dívidas: ARIA snapshot de filtros, pagamento de parcela e a11y', async ({ page }) => {
    await installApiMock(page);
    await page.goto('/dividas');

    await expect(
      page.getByRole('heading', { level: 1, name: /Dívidas e parcelamentos/i }),
    ).toBeVisible();

    await expect(page.getByRole('group', { name: 'Filtrar dívidas por status' }))
      .toMatchAriaSnapshot(`
      - group "Filtrar dívidas por status":
        - button /Todas/
        - button "Abertas"
        - button "Atrasadas"
        - button "Quitadas"
    `);

    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'dividas inicial');

    await page.getByRole('button', { name: 'Abertas' }).click();
    await expect(page.getByText('Financiamento Banco Itaú')).toBeVisible();

    await page.getByRole('button', { name: 'Pagar parcela de Financiamento Banco Itaú' }).click();
    await expect(page.getByText('4 de 12 parcelas pagas (33%)')).toBeVisible();
  });

  test('Cartões de crédito: carteira visual, drawer e cadastro com verificação a11y', async ({
    page,
  }) => {
    await installApiMock(page);
    await page.goto('/cartoes');

    await expect(
      page.getByRole('heading', { level: 1, name: /Cartões de crédito/i }),
    ).toBeVisible();
    await expect(page.getByText('Fecha dia 8').first()).toBeVisible();
    await expect(page.getByText('Melhor dia: 9').first()).toBeVisible();
    await expect(page.getByText('Vence dia 15').first()).toBeVisible();

    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'cartoes inicial');

    await page.getByRole('button', { name: /Novo cartão/i }).click();
    const drawer = page.getByRole('dialog', { name: 'Novo cartão de crédito' });
    await expect(drawer).toBeVisible();
    await expectNoA11yViolations(page, 'cartoes drawer aberto');

    await drawer.getByLabel('Nome do cartão').fill('Cartão XP');
    await drawer.getByLabel('Limite do cartão').fill('8.000,00');
    await drawer.getByLabel('Dia de fechamento').fill('12');
    await drawer.getByLabel('Dia de vencimento').fill('20');
    await drawer.getByRole('button', { name: 'Salvar cartão' }).click();

    await expect(drawer).toBeHidden();
    await expect(page.getByRole('heading', { name: 'Cartão XP' })).toBeVisible();
    await expect(page.getByText('R$ 8.000,00')).toBeVisible();
    await expectNoHorizontalOverflow(page);
  });

  test('Metas: filtros, aporte no cofrinho e verificação a11y', async ({ page }) => {
    await installApiMock(page);
    await page.goto('/metas');

    await expect(page.getByRole('heading', { level: 1, name: /Metas financeiras/i })).toBeVisible();
    await expect(page.getByText('Reserva de Emergência')).toBeVisible();
    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'metas inicial');

    await page.getByRole('button', { name: 'Aportar em Reserva de Emergência' }).click();
    const opModal = page.getByRole('dialog', { name: 'Aportar no cofrinho' });
    await expect(opModal).toBeVisible();
    await expectNoA11yViolations(page, 'metas modal aporte');

    await opModal.getByLabel('Valor do aporte').fill('500,00');
    await opModal.getByRole('button', { name: 'Confirmar aporte' }).click();

    await expect(opModal).toBeHidden();
    await expect(
      page.getByText('Aporte de R$ 500,00 registrado em "Reserva de Emergência".'),
    ).toBeVisible();
    await expect(page.getByText('R$ 3.000,00', { exact: true })).toBeVisible();
    await expectNoHorizontalOverflow(page);
  });

  test('Lista de desejos: filtros, marcar como comprado, drawer e verificação a11y', async ({
    page,
  }) => {
    await installApiMock(page);
    await page.goto('/desejos');

    await expect(page.getByRole('heading', { level: 1, name: /Lista de desejos/i })).toBeVisible();
    await expect(page.getByText('Cadeira Ergonômica')).toBeVisible();
    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'desejos inicial');

    await page.getByRole('button', { name: 'Alta', exact: true }).click();
    await expect(page.getByText('Cadeira Ergonômica')).toBeVisible();

    await page.getByRole('button', { name: 'Marcar Cadeira Ergonômica como comprado' }).click();
    await expect(page.getByText('"Cadeira Ergonômica" marcado como comprado!')).toBeVisible();

    await page.getByRole('button', { name: /Novo desejo/i }).click();
    const drawer = page.getByRole('dialog', { name: 'Novo desejo' });
    await expect(drawer).toBeVisible();
    await expectNoA11yViolations(page, 'desejos drawer aberto');

    await drawer.getByLabel('O que você deseja comprar?').fill('Monitor 4K');
    await drawer.getByLabel('Valor estimado').fill('2.400,00');
    await drawer.getByRole('button', { name: 'Salvar desejo' }).click();

    await expect(drawer).toBeHidden();
    await page.getByRole('button', { name: 'Todas', exact: true }).click();
    await expect(page.getByRole('heading', { name: 'Monitor 4K' })).toBeVisible();
    await expectNoHorizontalOverflow(page);
  });

  test('Simulador de compra: origem de /desejos, simulação livre, atalho salvar como desejo e a11y', async ({
    page,
  }) => {
    await installApiMock(page);
    await page.goto('/desejos');

    await page.getByRole('link', { name: 'Simular compra de Cadeira Ergonômica' }).click();
    await expect(page).toHaveURL(/\/simulador\?desejoId=wish-1$/);

    await expect(
      page.getByRole('heading', { level: 1, name: /Simulador de compra/i }),
    ).toBeVisible();
    await expect(page.getByText('Compra viável no orçamento')).toBeVisible();
    await expectNoHorizontalOverflow(page);
    await expectNoA11yViolations(page, 'simulador via desejo');

    // Simulação livre de valor alto -> AGUARDAR -> botão "Salvar como desejo"
    await page.getByLabel('Puxar da Lista de Desejos (opcional)').selectOption('');
    await page.getByLabel('O que você pretende comprar?').fill('MacBook Pro');
    await page.getByLabel('Valor total (R$)').fill('12.000,00');
    await page.getByRole('button', { name: 'Simular compra' }).click();

    await expect(page.getByText('Recomendado aguardar')).toBeVisible();
    await expectNoA11yViolations(page, 'simulador aguardar');

    await page.getByRole('button', { name: 'Salvar como desejo' }).click();
    await expect(page.getByText('"MacBook Pro" adicionado à sua Lista de Desejos.')).toBeVisible();
    await expectNoHorizontalOverflow(page);
  });
});
