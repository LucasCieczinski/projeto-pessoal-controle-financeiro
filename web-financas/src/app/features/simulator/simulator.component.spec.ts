import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { CreditCard } from '../../core/credit-cards/credit-card.models';
import { CreditCardService } from '../../core/credit-cards/credit-card.service';
import {
  PurchaseSimulationResponse,
  RecommendationOverviewResponse,
} from '../../core/recommendations/recommendation.models';
import { RecommendationService } from '../../core/recommendations/recommendation.service';
import { WishlistService } from '../../core/wishlist/wishlist.service';
import { SimulatorComponent } from './simulator.component';

describe('SimulatorComponent', () => {
  const sampleOverview: RecommendationOverviewResponse = {
    dataReferencia: '2026-12-15',
    panoramaAtual: {
      saldoAcumulado: 5000,
      totalReservadoMetas: 1500,
      caixaLivre: 3500,
      reservaMinimaRecomendada: 1800,
      rendaMensalBase: 5500,
      origemRenda: 'RENDAS_ATIVAS',
      gastosFixosMensais: 1800,
      parcelasDividasMensais: 300,
      aporteMensalMetas: 400,
      margemMensalLivre: 3400,
      margemMensalAposMetas: 3000,
      comprometimentoAtualPct: 38.18,
      possuiDividaAtrasada: false,
      dividasAtrasadasCount: 0,
      limiteTotalCartoes: 4500,
    },
    alertas: [],
    desejosAvaliados: [
      {
        desejoId: 'wish-1',
        nome: 'Cadeira Ergonômica',
        valorEstimado: 1500,
        prioridade: 'ALTA',
        vereditoSugerido: 'COMPRAR_A_VISTA',
        scoreSaudeCompra: 92,
        melhorFormaPagamento: 'A_VISTA',
        mesesParaEconomizar: 0,
        resumo: 'Cabe no caixa livre preservando a reserva mínima.',
      },
    ],
  };

  const sampleCards: CreditCard[] = [
    {
      id: 'card-1',
      nomeCartao: 'Cartão Principal',
      limite: 4500,
      diaFechamento: 10,
      diaVencimento: 20,
    },
  ];

  function createSimulationResponse(
    overrides: Partial<PurchaseSimulationResponse> = {},
  ): PurchaseSimulationResponse {
    return {
      descricao: 'Cadeira Ergonômica',
      valor: 1500,
      formaPagamento: 'A_VISTA',
      parcelas: 1,
      valorParcela: 1500,
      considerarSaldoMetas: false,
      veredito: 'COMPRAR_A_VISTA',
      scoreSaudeCompra: 92,
      titulo: 'Compra saudável à vista',
      resumo: 'Cabe no caixa livre preservando a reserva mínima.',
      mesesParaEconomizar: 0,
      motivos: [
        {
          severidade: 'POSITIVO',
          codigo: 'CAIXA_LIVRE_SUFICIENTE',
          mensagem: 'Caixa cobre o valor com folga.',
        },
      ],
      impactoFinanceiro: {
        caixaLivreAntes: 3500,
        caixaLivreDepoisAvista: 2000,
        margemMensalAntes: 3400,
        margemMensalDepois: 3400,
        comprometimentoAtualPct: 38.18,
        comprometimentoProjetadoPct: 38.18,
      },
      cenariosAlternativos: [
        {
          rotulo: 'À vista hoje',
          formaPagamento: 'A_VISTA',
          parcelas: 1,
          valorParcela: 1500,
          veredito: 'COMPRAR_A_VISTA',
          observacao: 'Preserva reserva.',
        },
      ],
      melhorCartao: {
        cartaoId: 'card-1',
        nomeCartao: 'Cartão Principal',
        limiteNominal: 4500,
        melhorDiaCompra: 11,
        diasAteVencimentoEstimado: 36,
        observacao: 'Considera limite nominal cadastrado.',
      },
      panoramaAtual: sampleOverview.panoramaAtual,
      ...overrides,
    };
  }

  function configure(options?: {
    desejoIdQuery?: string | null;
    overview?: RecommendationOverviewResponse;
    overviewError?: HttpErrorResponse;
    simulateFn?: ReturnType<typeof vi.fn>;
    createWishFn?: ReturnType<typeof vi.fn>;
  }) {
    const simulateMock =
      options?.simulateFn ?? vi.fn().mockReturnValue(of(createSimulationResponse()));
    const createWishMock =
      options?.createWishFn ??
      vi.fn().mockReturnValue(
        of({
          id: 'wish-new',
          nome: 'Notebook Pro',
          valorEstimado: 8500,
          prioridade: 'MEDIA',
          status: 'DESEJADO',
          observacao: null,
          dataCriacao: '2026-12-15T10:00:00Z',
        }),
      );

    return {
      simulateMock,
      createWishMock,
      setup: async () => {
        await TestBed.configureTestingModule({
          imports: [SimulatorComponent],
          providers: [
            provideRouter([]),
            {
              provide: ActivatedRoute,
              useValue: {
                snapshot: {
                  queryParamMap: convertToParamMap(
                    options?.desejoIdQuery ? { desejoId: options.desejoIdQuery } : {},
                  ),
                },
              },
            },
            {
              provide: RecommendationService,
              useValue: {
                getOverview: () =>
                  options?.overviewError
                    ? throwError(() => options.overviewError)
                    : of(options?.overview ?? sampleOverview),
                simulate: simulateMock,
              },
            },
            {
              provide: CreditCardService,
              useValue: {
                listCreditCards: () => of(sampleCards),
              },
            },
            {
              provide: WishlistService,
              useValue: {
                createItem: createWishMock,
              },
            },
          ],
        }).compileComponents();
      },
    };
  }

  it('carrega panorama e dispara simulação automática quando recebe ?desejoId na URL', async () => {
    const ctx = configure({ desejoIdQuery: 'wish-1' });
    await ctx.setup();

    const fixture = TestBed.createComponent(SimulatorComponent);
    fixture.detectChanges();

    expect(ctx.simulateMock).toHaveBeenCalledWith({
      desejoId: 'wish-1',
      descricao: 'Cadeira Ergonômica',
      valor: 1500,
      formaPagamento: 'A_VISTA',
      parcelas: 1,
      cartaoId: null,
      considerarSaldoMetas: false,
    });
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Compra saudável à vista');
    expect(text).toContain('Cartão Principal');
    expect(text).not.toContain('Salvar como desejo');
  });

  it('valida NumberValueAccessor via evento DOM input em parcelas e exibe atalho Salvar como desejo apenas em simulação livre', async () => {
    const waitResponse = createSimulationResponse({
      descricao: 'Notebook Pro',
      valor: 8500,
      formaPagamento: 'PARCELADO',
      parcelas: 10,
      valorParcela: 850,
      veredito: 'AGUARDAR',
      scoreSaudeCompra: 45,
      titulo: 'Recomendado aguardar',
      mesesParaEconomizar: 3,
      melhorCartao: null,
    });
    const simulateMock = vi.fn().mockReturnValue(of(waitResponse));
    const ctx = configure({ simulateFn: simulateMock });
    await ctx.setup();

    const fixture = TestBed.createComponent(SimulatorComponent);
    fixture.detectChanges();

    const component = fixture.componentInstance;
    component.simulationForm.patchValue({
      descricao: 'Notebook Pro',
      valor: '8.500,00',
    });
    component.onPaymentMethodChange('PARCELADO');
    fixture.detectChanges();

    // Testa regressão do NumberValueAccessor no DOM disparando evento input
    const installmentsInput = (fixture.nativeElement as HTMLElement).querySelector(
      '#sim-installments',
    ) as HTMLInputElement;
    installmentsInput.value = '10';
    installmentsInput.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    component.simulate();
    fixture.detectChanges();

    expect(simulateMock).toHaveBeenCalledWith({
      desejoId: null,
      descricao: 'Notebook Pro',
      valor: 8500,
      formaPagamento: 'PARCELADO',
      parcelas: 10,
      cartaoId: null,
      considerarSaldoMetas: false,
    });

    const saveButton = (fixture.nativeElement as HTMLElement).querySelector(
      '.wishlist-shortcut',
    ) as HTMLButtonElement | null;
    expect(saveButton).toBeTruthy();

    saveButton!.click();
    fixture.detectChanges();

    expect(ctx.createWishMock).toHaveBeenCalledWith(
      expect.objectContaining({
        nome: 'Notebook Pro',
        valorEstimado: 8500,
        prioridade: 'MEDIA',
        status: 'DESEJADO',
      }),
    );
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      '"Notebook Pro" adicionado à sua Lista de Desejos.',
    );
    expect(component.canSaveAsWishlist).toBe(false);
  });

  it('exibe erro de carregamento e redireciona para /login em 401', async () => {
    const serverError = new HttpErrorResponse({ status: 500, statusText: 'Error' });
    const ctxError = configure({ overviewError: serverError });
    await ctxError.setup();

    const fixture = TestBed.createComponent(SimulatorComponent);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'Não foi possível carregar o simulador',
    );

    TestBed.resetTestingModule();
    const unauthorized = new HttpErrorResponse({ status: 401, statusText: 'Unauthorized' });
    const ctx401 = configure({ overviewError: unauthorized });
    await ctx401.setup();

    const router = TestBed.inject(Router);
    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture401 = TestBed.createComponent(SimulatorComponent);
    fixture401.detectChanges();

    expect(navigateSpy).toHaveBeenCalledWith(['/login']);
  });
});
