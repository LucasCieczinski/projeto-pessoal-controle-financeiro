import { Page, Route } from '@playwright/test';
import { CreditCard, CreditCardRequest } from '../../src/app/core/credit-cards/credit-card.models';
import { Debt, DebtRequest } from '../../src/app/core/debts/debt.models';
import {
  Goal,
  GoalAmountOperationRequest,
  GoalRequest,
} from '../../src/app/core/goals/goal.models';
import {
  CreateMovementRequest,
  Movement,
  MovementHistoryResponse,
  MovementSummary,
} from '../../src/app/core/movements/movement.models';
import {
  Income,
  IncomeRequest,
  RecurringExpense,
  RecurringExpenseRequest,
} from '../../src/app/core/planning/planning.models';
import { WishlistItem, WishlistItemRequest } from '../../src/app/core/wishlist/wishlist.models';
import {
  FinancialPanorama,
  PurchaseSimulationRequest,
  PurchaseSimulationResponse,
  RecommendationOverviewResponse,
  RecommendationVerdict,
  WishlistReadiness,
} from '../../src/app/core/recommendations/recommendation.models';

export interface ApiMockOptions {
  authenticated?: boolean;
  emptySummary?: boolean;
  emptyMovements?: boolean;
  failSummaryCount?: number;
  holdSummary?: boolean;
}

export interface ApiMockController {
  releaseSummary: () => void;
  setFailSummaryCount: (count: number) => void;
}

function currentMonthIso(): string {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  return `${year}-${month}`;
}

function isoDateInCurrentMonth(day: number): string {
  return `${currentMonthIso()}-${String(day).padStart(2, '0')}`;
}

function createInitialMovements(): Movement[] {
  return [
    {
      id: 'mov-1',
      descricao: 'Salário mensal',
      valor: 6500,
      tipo: 'ENTRADA',
      categoria: 'Renda',
      dataMovimentacao: isoDateInCurrentMonth(5),
      dataCadastro: `${isoDateInCurrentMonth(5)}T09:00:00Z`,
    },
    {
      id: 'mov-2',
      descricao: 'Supermercado do mês',
      valor: 840.5,
      tipo: 'SAIDA',
      categoria: 'Alimentação',
      dataMovimentacao: isoDateInCurrentMonth(6),
      dataCadastro: `${isoDateInCurrentMonth(6)}T18:30:00Z`,
    },
    {
      id: 'mov-3',
      descricao: 'Aluguel apartamento',
      valor: 1950,
      tipo: 'SAIDA',
      categoria: 'Moradia',
      dataMovimentacao: isoDateInCurrentMonth(6),
      dataCadastro: `${isoDateInCurrentMonth(6)}T10:15:00Z`,
    },
  ];
}

function createInitialIncomes(): Income[] {
  return [
    { id: 'inc-1', fonte: 'Salário CLT', valorBase: 6500, ativo: true },
    { id: 'inc-2', fonte: 'Consultoria extra', valorBase: 1200, ativo: false },
  ];
}

function createInitialRecurringExpenses(): RecurringExpense[] {
  return [
    { id: 'exp-1', descricao: 'Aluguel', valor: 1950, diaVencimento: 5, ativo: true },
    { id: 'exp-2', descricao: 'Internet fibra', valor: 119.9, diaVencimento: 15, ativo: true },
  ];
}

function createInitialDebts(): Debt[] {
  return [
    {
      id: 'debt-1',
      credor: 'Financiamento Banco Itaú',
      valorTotal: 4800,
      totalParcelas: 12,
      parcelasPagas: 3,
      status: 'ABERTA',
    },
    {
      id: 'debt-2',
      credor: 'Empréstimo Coop',
      valorTotal: 1200,
      totalParcelas: 4,
      parcelasPagas: 4,
      status: 'QUITADA',
    },
  ];
}

function createInitialCards(): CreditCard[] {
  return [
    {
      id: 'card-1',
      nomeCartao: 'Cartão Nubank',
      limite: 4500,
      diaFechamento: 8,
      diaVencimento: 15,
    },
    {
      id: 'card-2',
      nomeCartao: 'Cartão Inter',
      limite: 2500,
      diaFechamento: 20,
      diaVencimento: 28,
    },
  ];
}

function createInitialGoals(): Goal[] {
  return [
    {
      id: 'goal-1',
      nome: 'Reserva de Emergência',
      valorAlvo: 10000,
      valorAtual: 2500,
      prazo: '2027-12-31',
      status: 'EM_ANDAMENTO',
      dataCriacao: '2026-12-01T10:00:00Z',
    },
    {
      id: 'goal-2',
      nome: 'Notebook Novo',
      valorAlvo: 5000,
      valorAtual: 5000,
      prazo: null,
      status: 'CONCLUIDA',
      dataCriacao: '2026-11-10T10:00:00Z',
    },
  ];
}

function createInitialWishlist(): WishlistItem[] {
  return [
    {
      id: 'wish-1',
      nome: 'Cadeira Ergonômica',
      valorEstimado: 1800,
      prioridade: 'ALTA',
      status: 'DESEJADO',
      observacao: 'Esperar promoção',
      dataCriacao: '2026-12-01T10:00:00Z',
    },
    {
      id: 'wish-2',
      nome: 'Teclado Mecânico',
      valorEstimado: 550,
      prioridade: 'MEDIA',
      status: 'COMPRADO',
      observacao: null,
      dataCriacao: '2026-11-15T10:00:00Z',
    },
  ];
}

function json(route: Route, body: unknown, status = 200): Promise<void> {
  return route.fulfill({
    status,
    contentType: 'application/json; charset=utf-8',
    body: JSON.stringify(body),
  });
}

export async function installApiMock(
  page: Page,
  options: ApiMockOptions = {},
): Promise<ApiMockController> {
  let authenticated = options.authenticated ?? true;
  let failSummaryCount = options.failSummaryCount ?? 0;
  let holdSummary = options.holdSummary ?? false;
  let releaseSummaryFn: (() => void) | null = null;
  let summaryPromise = holdSummary
    ? new Promise<void>((resolve) => {
        releaseSummaryFn = resolve;
      })
    : Promise.resolve();

  const movements = options.emptyMovements ? [] : createInitialMovements();
  const incomes = createInitialIncomes();
  const recurringExpenses = createInitialRecurringExpenses();
  const debts = createInitialDebts();
  const creditCards = createInitialCards();
  const goals = createInitialGoals();
  const wishlist = createInitialWishlist();

  let seq = 100;
  const nextId = (prefix: string) => `${prefix}-${++seq}`;

  await page.route('**/api/v1/**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const path = url.pathname.replace(/^\/api\/v1/, '');
    const method = request.method();

    if (path === '/auth/csrf' && method === 'GET') {
      return route.fulfill({ status: 204 });
    }

    if (path === '/auth/login' && method === 'POST') {
      authenticated = true;
      return route.fulfill({ status: 204 });
    }

    if (path === '/auth/logout' && method === 'POST') {
      authenticated = false;
      return route.fulfill({ status: 204 });
    }

    if (path === '/auth/refresh' && method === 'POST') {
      return authenticated
        ? route.fulfill({ status: 204 })
        : json(route, { mensagem: 'Não autenticado' }, 401);
    }

    if (path === '/users' && method === 'POST') {
      const body = request.postDataJSON() as { nome: string; email: string };
      return json(
        route,
        {
          id: 'user-1',
          nome: body.nome,
          email: body.email,
          dataCriacao: '2026-12-01T10:00:00Z',
        },
        201,
      );
    }

    if (path === '/users/me' && method === 'GET') {
      if (!authenticated) {
        return json(route, { mensagem: 'Sessão expirada.' }, 401);
      }
      return json(route, {
        id: 'user-1',
        nome: 'Lucas Peres',
        email: 'lucas@atona.app',
        dataCriacao: '2026-12-01T10:00:00Z',
      });
    }

    if (!authenticated) {
      return json(route, { mensagem: 'Não autorizado.' }, 401);
    }

    if (path === '/movimentacoes/resumo' && method === 'GET') {
      if (holdSummary) {
        await summaryPromise;
        holdSummary = false;
      }
      if (failSummaryCount > 0) {
        failSummaryCount -= 1;
        return json(route, { mensagem: 'Falha temporária no servidor.' }, 500);
      }

      const mes = url.searchParams.get('mes') ?? currentMonthIso();
      if (options.emptySummary) {
        const empty: MovementSummary = {
          mes,
          entradas: 0,
          saidas: 0,
          resultado: 0,
          saldoAnterior: 0,
          saldoAcumulado: 0,
          quantidade: 0,
          totalRegistros: 0,
          ultimasMovimentacoes: [],
        };
        return json(route, empty);
      }

      const entradasCents = movements
        .filter((item) => item.tipo === 'ENTRADA')
        .reduce((sum, item) => sum + Math.round(item.valor * 100), 0);
      const saidasCents = movements
        .filter((item) => item.tipo === 'SAIDA')
        .reduce((sum, item) => sum + Math.round(item.valor * 100), 0);
      const resultadoCents = entradasCents - saidasCents;
      const saldoAnteriorCents = 120050;

      const summary: MovementSummary = {
        mes,
        entradas: entradasCents / 100,
        saidas: saidasCents / 100,
        resultado: resultadoCents / 100,
        saldoAnterior: saldoAnteriorCents / 100,
        saldoAcumulado: (saldoAnteriorCents + resultadoCents) / 100,
        quantidade: movements.length,
        totalRegistros: movements.length,
        ultimasMovimentacoes: movements.slice(0, 5),
      };
      return json(route, summary);
    }

    if (path === '/movimentacoes/historico' && method === 'GET') {
      const ref = url.searchParams.get('mes') ?? currentMonthIso();
      const months = Number(url.searchParams.get('meses') ?? '12');
      const [yearStr, monthStr] = ref.split('-');
      const baseDate = new Date(Number(yearStr), Number(monthStr) - 1, 1);
      const itens = Array.from({ length: months }, (_, idx) => {
        const d = new Date(baseDate.getFullYear(), baseDate.getMonth() - (months - 1 - idx), 1);
        const isLast = idx === months - 1;
        const entradas = isLast ? 6500 : 5200 + idx * 100;
        const saidas = isLast ? 2790.5 : 3100 + idx * 50;
        return {
          ano: d.getFullYear(),
          mes: d.getMonth() + 1,
          entradas,
          saidas,
          resultado: Math.round((entradas - saidas) * 100) / 100,
        };
      });
      const history: MovementHistoryResponse = { referencia: ref, meses: months, itens };
      return json(route, history);
    }

    if (path === '/movimentacoes' && method === 'GET') {
      return json(route, movements);
    }
    if (path === '/movimentacoes' && method === 'POST') {
      const body = request.postDataJSON() as CreateMovementRequest;
      const created: Movement = {
        id: nextId('mov'),
        ...body,
        dataCadastro: new Date().toISOString(),
      };
      movements.unshift(created);
      return json(route, created, 201);
    }
    if (path.startsWith('/movimentacoes/') && method === 'PUT') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as CreateMovementRequest;
      const idx = movements.findIndex((m) => m.id === id);
      if (idx >= 0) {
        movements[idx] = { ...movements[idx], ...body };
        return json(route, movements[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/movimentacoes/') && method === 'DELETE') {
      const id = path.split('/')[2];
      const idx = movements.findIndex((m) => m.id === id);
      if (idx >= 0) movements.splice(idx, 1);
      return route.fulfill({ status: 204 });
    }

    if (path === '/rendas' && method === 'GET') {
      return json(route, incomes);
    }
    if (path === '/rendas' && method === 'POST') {
      const body = request.postDataJSON() as IncomeRequest;
      const created: Income = { id: nextId('inc'), ...body };
      incomes.unshift(created);
      return json(route, created, 201);
    }
    if (path.startsWith('/rendas/') && method === 'PUT') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as IncomeRequest;
      const idx = incomes.findIndex((i) => i.id === id);
      if (idx >= 0) {
        incomes[idx] = { id, ...body };
        return json(route, incomes[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/rendas/') && method === 'DELETE') {
      const id = path.split('/')[2];
      const idx = incomes.findIndex((i) => i.id === id);
      if (idx >= 0) incomes.splice(idx, 1);
      return route.fulfill({ status: 204 });
    }

    if (path === '/gastos-recorrentes' && method === 'GET') {
      return json(route, recurringExpenses);
    }
    if (path === '/gastos-recorrentes' && method === 'POST') {
      const body = request.postDataJSON() as RecurringExpenseRequest;
      const created: RecurringExpense = { id: nextId('exp'), ...body };
      recurringExpenses.unshift(created);
      return json(route, created, 201);
    }
    if (path.startsWith('/gastos-recorrentes/') && method === 'PUT') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as RecurringExpenseRequest;
      const idx = recurringExpenses.findIndex((e) => e.id === id);
      if (idx >= 0) {
        recurringExpenses[idx] = { id, ...body };
        return json(route, recurringExpenses[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/gastos-recorrentes/') && method === 'DELETE') {
      const id = path.split('/')[2];
      const idx = recurringExpenses.findIndex((e) => e.id === id);
      if (idx >= 0) recurringExpenses.splice(idx, 1);
      return route.fulfill({ status: 204 });
    }

    if (path === '/dividas' && method === 'GET') {
      return json(route, debts);
    }
    if (path === '/dividas' && method === 'POST') {
      const body = request.postDataJSON() as DebtRequest;
      const created: Debt = { id: nextId('debt'), ...body };
      debts.unshift(created);
      return json(route, created, 201);
    }
    if (path.endsWith('/pagar-parcela') && method === 'PATCH') {
      const id = path.split('/')[2];
      const idx = debts.findIndex((d) => d.id === id);
      if (idx >= 0) {
        const current = debts[idx];
        const nextPaid =
          current.totalParcelas !== null
            ? Math.min(current.totalParcelas, current.parcelasPagas + 1)
            : 1;
        const settled = current.totalParcelas === null || nextPaid >= current.totalParcelas;
        debts[idx] = {
          ...current,
          parcelasPagas: nextPaid,
          status: settled ? 'QUITADA' : current.status,
        };
        return json(route, debts[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/dividas/') && method === 'PUT') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as DebtRequest;
      const idx = debts.findIndex((d) => d.id === id);
      if (idx >= 0) {
        debts[idx] = { id, ...body };
        return json(route, debts[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/dividas/') && method === 'DELETE') {
      const id = path.split('/')[2];
      const idx = debts.findIndex((d) => d.id === id);
      if (idx >= 0) debts.splice(idx, 1);
      return route.fulfill({ status: 204 });
    }

    if (path === '/cartoes' && method === 'GET') {
      return json(route, creditCards);
    }
    if (path === '/cartoes' && method === 'POST') {
      const body = request.postDataJSON() as CreditCardRequest;
      const created: CreditCard = { id: nextId('card'), ...body };
      creditCards.unshift(created);
      return json(route, created, 201);
    }
    if (path.startsWith('/cartoes/') && method === 'PUT') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as CreditCardRequest;
      const idx = creditCards.findIndex((c) => c.id === id);
      if (idx >= 0) {
        creditCards[idx] = { id, ...body };
        return json(route, creditCards[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/cartoes/') && method === 'DELETE') {
      const id = path.split('/')[2];
      const idx = creditCards.findIndex((c) => c.id === id);
      if (idx >= 0) creditCards.splice(idx, 1);
      return route.fulfill({ status: 204 });
    }

    if (path === '/metas' && method === 'GET') {
      return json(route, goals);
    }
    if (path === '/metas' && method === 'POST') {
      const body = request.postDataJSON() as GoalRequest;
      const created: Goal = {
        id: nextId('goal'),
        ...body,
        status:
          body.status !== 'CANCELADA' && body.valorAtual >= body.valorAlvo
            ? 'CONCLUIDA'
            : body.status,
        dataCriacao: new Date().toISOString(),
      };
      goals.unshift(created);
      return json(route, created, 201);
    }
    if (path.endsWith('/aportar') && method === 'PATCH') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as GoalAmountOperationRequest;
      const idx = goals.findIndex((g) => g.id === id);
      if (idx >= 0) {
        const nextAmount = Math.round((goals[idx].valorAtual + body.valor) * 100) / 100;
        goals[idx] = {
          ...goals[idx],
          valorAtual: nextAmount,
          status: nextAmount >= goals[idx].valorAlvo ? 'CONCLUIDA' : goals[idx].status,
        };
        return json(route, goals[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.endsWith('/resgatar') && method === 'PATCH') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as GoalAmountOperationRequest;
      const idx = goals.findIndex((g) => g.id === id);
      if (idx >= 0) {
        const nextAmount = Math.round((goals[idx].valorAtual - body.valor) * 100) / 100;
        goals[idx] = {
          ...goals[idx],
          valorAtual: nextAmount,
          status: nextAmount < goals[idx].valorAlvo ? 'EM_ANDAMENTO' : goals[idx].status,
        };
        return json(route, goals[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/metas/') && method === 'PUT') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as GoalRequest;
      const idx = goals.findIndex((g) => g.id === id);
      if (idx >= 0) {
        goals[idx] = {
          ...goals[idx],
          ...body,
          status:
            body.status !== 'CANCELADA' && body.valorAtual >= body.valorAlvo
              ? 'CONCLUIDA'
              : body.status,
        };
        return json(route, goals[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/metas/') && method === 'DELETE') {
      const id = path.split('/')[2];
      const idx = goals.findIndex((g) => g.id === id);
      if (idx >= 0) goals.splice(idx, 1);
      return route.fulfill({ status: 204 });
    }

    if (path === '/desejos' && method === 'GET') {
      return json(route, wishlist);
    }
    if (path === '/desejos' && method === 'POST') {
      const body = request.postDataJSON() as WishlistItemRequest;
      const created: WishlistItem = {
        id: nextId('wish'),
        ...body,
        dataCriacao: new Date().toISOString(),
      };
      wishlist.unshift(created);
      return json(route, created, 201);
    }
    if (path.endsWith('/comprar') && method === 'PATCH') {
      const id = path.split('/')[2];
      const idx = wishlist.findIndex((w) => w.id === id);
      if (idx >= 0) {
        wishlist[idx] = { ...wishlist[idx], status: 'COMPRADO' };
        return json(route, wishlist[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/desejos/') && method === 'PUT') {
      const id = path.split('/')[2];
      const body = request.postDataJSON() as WishlistItemRequest;
      const idx = wishlist.findIndex((w) => w.id === id);
      if (idx >= 0) {
        wishlist[idx] = { ...wishlist[idx], ...body };
        return json(route, wishlist[idx]);
      }
      return json(route, { mensagem: 'Não encontrado' }, 404);
    }
    if (path.startsWith('/desejos/') && method === 'DELETE') {
      const id = path.split('/')[2];
      const idx = wishlist.findIndex((w) => w.id === id);
      if (idx >= 0) wishlist.splice(idx, 1);
      return route.fulfill({ status: 204 });
    }

    const buildPanorama = (): FinancialPanorama => {
      const renda = incomes.filter((i) => i.ativo).reduce((sum, i) => sum + i.valorBase, 0);
      const fixos = recurringExpenses.filter((e) => e.ativo).reduce((sum, e) => sum + e.valor, 0);
      const parcelasDividas = debts
        .filter((d) => d.status !== 'QUITADA')
        .reduce(
          (sum, d) => sum + (d.totalParcelas ? d.valorTotal / d.totalParcelas : d.valorTotal),
          0,
        );
      const reservadoMetas = goals
        .filter((g) => g.status === 'EM_ANDAMENTO')
        .reduce((sum, g) => sum + g.valorAtual, 0);
      const saldoAcumulado = 5000;
      const caixaLivre = Math.max(0, saldoAcumulado - reservadoMetas);
      const margemLivre = renda - (fixos + parcelasDividas);
      const comprometimento =
        renda > 0 ? Number((((fixos + parcelasDividas) / renda) * 100).toFixed(2)) : 0;

      return {
        saldoAcumulado,
        totalReservadoMetas: reservadoMetas,
        caixaLivre,
        reservaMinimaRecomendada: fixos,
        rendaMensalBase: renda,
        origemRenda: renda > 0 ? 'RENDAS_ATIVAS' : 'SEM_DADOS',
        gastosFixosMensais: fixos,
        parcelasDividasMensais: Number(parcelasDividas.toFixed(2)),
        aporteMensalMetas: 625,
        margemMensalLivre: Number(margemLivre.toFixed(2)),
        margemMensalAposMetas: Number((margemLivre - 625).toFixed(2)),
        comprometimentoAtualPct: comprometimento,
        possuiDividaAtrasada: debts.some((d) => d.status === 'ATRASADA'),
        dividasAtrasadasCount: debts.filter((d) => d.status === 'ATRASADA').length,
        limiteTotalCartoes: creditCards.reduce((sum, c) => sum + c.limite, 0),
      };
    };

    if (path === '/recomendacoes/panorama' && method === 'GET') {
      const panoramaAtual = buildPanorama();
      const desejosAvaliados: WishlistReadiness[] = wishlist
        .filter((w) => w.status === 'DESEJADO')
        .map((w) => ({
          desejoId: w.id,
          nome: w.nome,
          valorEstimado: w.valorEstimado,
          prioridade: w.prioridade,
          vereditoSugerido: w.valorEstimado <= 2000 ? 'COMPRAR_PARCELADO' : 'AGUARDAR',
          scoreSaudeCompra: w.valorEstimado <= 2000 ? 84 : 45,
          melhorFormaPagamento: w.valorEstimado <= 2000 ? 'PARCELADO' : 'A_VISTA',
          mesesParaEconomizar: w.valorEstimado <= 2000 ? 1 : 3,
          resumo:
            w.valorEstimado <= 2000
              ? 'Viável no parcelamento mantendo sua margem mensal.'
              : 'Valor alto para o momento; vale planejar reserva.',
        }));
      const overview: RecommendationOverviewResponse = {
        dataReferencia: `${currentMonthIso()}-15`,
        panoramaAtual,
        alertas: [],
        desejosAvaliados,
      };
      return json(route, overview);
    }

    if (path === '/recomendacoes/simular' && method === 'POST') {
      const body = request.postDataJSON() as PurchaseSimulationRequest;
      const wish = body.desejoId ? wishlist.find((w) => w.id === body.desejoId) : undefined;
      const descricao = body.descricao?.trim() || wish?.nome || 'Compra simulada';
      const valor = body.valor ?? wish?.valorEstimado ?? 1000;
      const parcelas = body.formaPagamento === 'A_VISTA' ? 1 : Math.max(1, body.parcelas || 1);
      const valorParcela = Number((valor / parcelas).toFixed(2));
      const panoramaAtual = buildPanorama();

      const wait = valor >= 8000;
      const veredito: RecommendationVerdict = wait
        ? 'AGUARDAR'
        : body.formaPagamento === 'A_VISTA' &&
            panoramaAtual.caixaLivre - valor >= panoramaAtual.reservaMinimaRecomendada
          ? 'COMPRAR_A_VISTA'
          : 'COMPRAR_PARCELADO';

      const simulation: PurchaseSimulationResponse = {
        descricao,
        valor,
        formaPagamento: body.formaPagamento,
        parcelas,
        valorParcela,
        considerarSaldoMetas: body.considerarSaldoMetas,
        veredito,
        scoreSaudeCompra: wait ? 42 : 86,
        titulo: wait ? 'Recomendado aguardar' : 'Compra viável no orçamento',
        resumo: wait
          ? 'O valor pressiona seu orçamento atual; vale salvar como desejo e planejar.'
          : `Compra de ${descricao} cabe no planejamento atual.`,
        mesesParaEconomizar: wait ? 3 : 0,
        motivos: [
          {
            severidade: wait ? 'BLOQUEIO' : 'POSITIVO',
            codigo: wait ? 'CAIXA_E_MARGEM' : 'MARGEM_SAUDAVEL',
            mensagem: wait
              ? 'Valor elevado em relação ao caixa livre e margem mensal.'
              : 'Margem mensal livre comporta a operação dentro do limite de 70%.',
          },
        ],
        impactoFinanceiro: {
          caixaLivreAntes: panoramaAtual.caixaLivre,
          caixaLivreDepoisAvista: Number((panoramaAtual.caixaLivre - valor).toFixed(2)),
          margemMensalAntes: panoramaAtual.margemMensalLivre,
          margemMensalDepois: Number(
            (
              panoramaAtual.margemMensalLivre -
              (body.formaPagamento === 'A_VISTA' ? 0 : valorParcela)
            ).toFixed(2),
          ),
          comprometimentoAtualPct: panoramaAtual.comprometimentoAtualPct,
          comprometimentoProjetadoPct: wait ? 88.5 : 48.2,
        },
        cenariosAlternativos: [
          {
            rotulo: 'À vista hoje',
            formaPagamento: 'A_VISTA',
            parcelas: 1,
            valorParcela: valor,
            veredito: panoramaAtual.caixaLivre >= valor ? 'COMPRAR_A_VISTA' : 'AGUARDAR',
            observacao: 'Comparativo direto usando o caixa livre atual.',
          },
          {
            rotulo: `Parcelado em ${parcelas}x`,
            formaPagamento: 'PARCELADO',
            parcelas,
            valorParcela,
            veredito: wait ? 'AGUARDAR' : 'COMPRAR_PARCELADO',
            observacao: 'Impacto mensal sobre a renda base.',
          },
          {
            rotulo: 'Poupar para pagar à vista',
            formaPagamento: 'A_VISTA',
            parcelas: 1,
            valorParcela: valor,
            veredito: 'COMPRAR_A_VISTA',
            observacao: 'Reserva preservada ao acumular a sobra mensal.',
          },
        ],
        melhorCartao:
          creditCards.length > 0 && valor <= creditCards[0].limite
            ? {
                cartaoId: creditCards[0].id,
                nomeCartao: creditCards[0].nomeCartao,
                limiteNominal: creditCards[0].limite,
                melhorDiaCompra: creditCards[0].diaFechamento + 1,
                diasAteVencimentoEstimado: 36,
                observacao: 'Considera o limite nominal cadastrado no À Tona.',
              }
            : null,
        panoramaAtual,
      };
      return json(route, simulation);
    }

    return json(route, { mensagem: `Endpoint mock não mapeado: ${method} ${path}` }, 404);
  });

  return {
    releaseSummary: () => {
      holdSummary = false;
      releaseSummaryFn?.();
    },
    setFailSummaryCount: (count: number) => {
      failSummaryCount = count;
    },
  };
}
