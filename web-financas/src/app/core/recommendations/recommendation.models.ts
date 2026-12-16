import { WishlistPriority } from '../wishlist/wishlist.models';

export type IncomeSourceType = 'RENDAS_ATIVAS' | 'HISTORICO_MOVIMENTACOES' | 'SEM_DADOS';

export type PaymentMethod = 'A_VISTA' | 'PARCELADO' | 'CARTAO_CREDITO';

export type RecommendationVerdict =
  'COMPRAR_A_VISTA' | 'COMPRAR_PARCELADO' | 'COMPRAR_COM_CAUTELA' | 'AGUARDAR';

export type ReasonSeverity = 'POSITIVO' | 'ATENCAO' | 'BLOQUEIO';

export interface FinancialPanorama {
  saldoAcumulado: number;
  totalReservadoMetas: number;
  caixaLivre: number;
  reservaMinimaRecomendada: number;
  rendaMensalBase: number;
  origemRenda: IncomeSourceType;
  gastosFixosMensais: number;
  parcelasDividasMensais: number;
  aporteMensalMetas: number;
  margemMensalLivre: number;
  margemMensalAposMetas: number;
  comprometimentoAtualPct: number;
  possuiDividaAtrasada: boolean;
  dividasAtrasadasCount: number;
  limiteTotalCartoes: number;
}

export interface RecommendationReason {
  severidade: ReasonSeverity;
  codigo: string;
  mensagem: string;
}

export interface FinancialImpact {
  caixaLivreAntes: number;
  caixaLivreDepoisAvista: number;
  margemMensalAntes: number;
  margemMensalDepois: number;
  comprometimentoAtualPct: number;
  comprometimentoProjetadoPct: number;
}

export interface PurchaseScenario {
  rotulo: string;
  formaPagamento: PaymentMethod;
  parcelas: number;
  valorParcela: number;
  veredito: RecommendationVerdict;
  observacao: string;
}

export interface CardSuggestion {
  cartaoId: string;
  nomeCartao: string;
  limiteNominal: number;
  melhorDiaCompra: number;
  diasAteVencimentoEstimado: number;
  observacao: string;
}

export interface WishlistReadiness {
  desejoId: string;
  nome: string;
  valorEstimado: number;
  prioridade: WishlistPriority;
  vereditoSugerido: RecommendationVerdict;
  scoreSaudeCompra: number;
  melhorFormaPagamento: PaymentMethod;
  mesesParaEconomizar: number | null;
  resumo: string;
}

export interface RecommendationOverviewResponse {
  dataReferencia: string;
  panoramaAtual: FinancialPanorama;
  alertas: RecommendationReason[];
  desejosAvaliados: WishlistReadiness[];
}

export interface PurchaseSimulationRequest {
  desejoId?: string | null;
  descricao?: string | null;
  valor?: number | null;
  formaPagamento: PaymentMethod;
  parcelas: number;
  cartaoId?: string | null;
  considerarSaldoMetas: boolean;
}

export interface PurchaseSimulationResponse {
  descricao: string;
  valor: number;
  formaPagamento: PaymentMethod;
  parcelas: number;
  valorParcela: number;
  considerarSaldoMetas: boolean;
  veredito: RecommendationVerdict;
  scoreSaudeCompra: number;
  titulo: string;
  resumo: string;
  mesesParaEconomizar: number | null;
  motivos: RecommendationReason[];
  impactoFinanceiro: FinancialImpact;
  cenariosAlternativos: PurchaseScenario[];
  melhorCartao: CardSuggestion | null;
  panoramaAtual: FinancialPanorama;
}
