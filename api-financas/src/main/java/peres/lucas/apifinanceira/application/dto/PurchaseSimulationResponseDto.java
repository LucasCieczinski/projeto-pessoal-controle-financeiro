package peres.lucas.apifinanceira.application.dto;

import peres.lucas.apifinanceira.domain.model.PaymentMethod;
import peres.lucas.apifinanceira.domain.model.RecommendationVerdict;

import java.math.BigDecimal;
import java.util.List;

public record PurchaseSimulationResponseDto(
        String descricao,
        BigDecimal valor,
        PaymentMethod formaPagamento,
        int parcelas,
        BigDecimal valorParcela,
        boolean considerarSaldoMetas,
        RecommendationVerdict veredito,
        int scoreSaudeCompra,
        String titulo,
        String resumo,
        Integer mesesParaEconomizar,
        List<RecommendationReasonDto> motivos,
        FinancialImpactDto impactoFinanceiro,
        List<PurchaseScenarioDto> cenariosAlternativos,
        CardSuggestionDto melhorCartao,
        FinancialPanoramaDto panoramaAtual
) {
}
