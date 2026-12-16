import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom, of } from 'rxjs';
import { vi } from 'vitest';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import {
  PurchaseSimulationRequest,
  PurchaseSimulationResponse,
  RecommendationOverviewResponse,
} from './recommendation.models';
import { RecommendationService } from './recommendation.service';

describe('RecommendationService', () => {
  let service: RecommendationService;
  let httpMock: HttpTestingController;
  let ensureCsrfMock: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    ensureCsrfMock = vi.fn().mockReturnValue(of(void 0));

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { ensureCsrf: ensureCsrfMock } },
      ],
    });

    service = TestBed.inject(RecommendationService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('busca o panorama consolidado em GET /api/v1/recomendacoes/panorama', async () => {
    const payload: RecommendationOverviewResponse = {
      dataReferencia: '2026-12-15',
      panoramaAtual: {
        saldoAcumulado: 5000,
        totalReservadoMetas: 1000,
        caixaLivre: 4000,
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
        limiteTotalCartoes: 6000,
      },
      alertas: [],
      desejosAvaliados: [],
    };

    const promise = firstValueFrom(service.getOverview());
    const req = httpMock.expectOne(`${environment.apiUrl}/recomendacoes/panorama`);
    expect(req.request.method).toBe('GET');
    req.flush(payload);

    await expect(promise).resolves.toEqual(payload);
  });

  it('garante CSRF antes de enviar POST /api/v1/recomendacoes/simular', async () => {
    const requestBody: PurchaseSimulationRequest = {
      descricao: 'Monitor 27',
      valor: 1500,
      formaPagamento: 'PARCELADO',
      parcelas: 6,
      considerarSaldoMetas: false,
    };

    const responseBody: PurchaseSimulationResponse = {
      descricao: 'Monitor 27',
      valor: 1500,
      formaPagamento: 'PARCELADO',
      parcelas: 6,
      valorParcela: 250,
      considerarSaldoMetas: false,
      veredito: 'COMPRAR_PARCELADO',
      scoreSaudeCompra: 92,
      titulo: 'Compra viável no parcelamento',
      resumo: 'Em 6x de R$ 250,00 cabe com folga no orçamento.',
      mesesParaEconomizar: 0,
      motivos: [],
      impactoFinanceiro: {
        caixaLivreAntes: 4000,
        caixaLivreDepoisAvista: 2500,
        margemMensalAntes: 3400,
        margemMensalDepois: 3150,
        comprometimentoAtualPct: 38.18,
        comprometimentoProjetadoPct: 42.73,
      },
      cenariosAlternativos: [],
      melhorCartao: null,
      panoramaAtual: {
        saldoAcumulado: 5000,
        totalReservadoMetas: 1000,
        caixaLivre: 4000,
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
        limiteTotalCartoes: 6000,
      },
    };

    const promise = firstValueFrom(service.simulate(requestBody));
    const req = httpMock.expectOne(`${environment.apiUrl}/recomendacoes/simular`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(requestBody);
    expect(ensureCsrfMock).toHaveBeenCalledTimes(1);
    req.flush(responseBody);

    await expect(promise).resolves.toEqual(responseBody);
  });
});
