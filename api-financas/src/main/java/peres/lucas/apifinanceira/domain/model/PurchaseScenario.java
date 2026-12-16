package peres.lucas.apifinanceira.domain.model;

import java.math.BigDecimal;

/**
 * Cenário alternativo comparativo para apoiar a decisão do usuário.
 */
public record PurchaseScenario(
        String rotulo,
        PaymentMethod formaPagamento,
        int parcelas,
        BigDecimal valorParcela,
        RecommendationVerdict veredito,
        String observacao
) {
}
