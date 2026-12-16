package peres.lucas.apifinanceira.domain.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resultado completo e explicável de uma simulação de compra.
 */
public record PurchaseSimulationResult(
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
        List<RecommendationReason> motivos,
        FinancialImpact impactoFinanceiro,
        List<PurchaseScenario> cenariosAlternativos,
        CardSuggestion melhorCartao,
        FinancialSnapshot panoramaAtual
) {
}
