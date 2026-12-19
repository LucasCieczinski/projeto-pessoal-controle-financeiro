package peres.lucas.apifinanceira.application.dto;

import peres.lucas.apifinanceira.domain.model.PaymentMethod;
import peres.lucas.apifinanceira.domain.model.RecommendationVerdict;
import peres.lucas.apifinanceira.domain.model.WishlistPriority;

import java.math.BigDecimal;
import java.util.UUID;

public record WishlistReadinessDto(
        UUID desejoId,
        String nome,
        BigDecimal valorEstimado,
        WishlistPriority prioridade,
        RecommendationVerdict vereditoSugerido,
        int scoreSaudeCompra,
        PaymentMethod melhorFormaPagamento,
        Integer mesesParaEconomizar,
        String resumo
) {
}
