package peres.lucas.apifinanceira.application.dto;

import peres.lucas.apifinanceira.domain.model.PaymentMethod;
import peres.lucas.apifinanceira.domain.model.RecommendationVerdict;

import java.math.BigDecimal;

public record PurchaseScenarioDto(
        String rotulo,
        PaymentMethod formaPagamento,
        int parcelas,
        BigDecimal valorParcela,
        RecommendationVerdict veredito,
        String observacao
) {
}
